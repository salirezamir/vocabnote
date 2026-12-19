package com.example

import com.example.data.local.DatabaseArchiveDecompressor
import com.example.data.local.DatabaseArchiveFormat
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DatabaseArchiveDecompressorTest {

    private fun buildFakeSqlitePayload(sizeBytes: Int = 8192): ByteArray {
        val bytes = ByteArray(sizeBytes)
        val header = DatabaseArchiveDecompressor.SQLITE_MAGIC_HEADER
        System.arraycopy(header, 0, bytes, 0, header.size)
        for (i in header.size until sizeBytes) {
            bytes[i] = ((i * 31) and 0xFF).toByte()
        }
        return bytes
    }

    @Test
    fun `auto-detects and decompresses XZ-compressed sqlite stream`() {
        val original = buildFakeSqlitePayload(16_384)
        val compressed = ByteArrayOutputStream().use { baos ->
            XZOutputStream(baos, LZMA2Options(LZMA2Options.PRESET_MIN)).use { xzOut ->
                xzOut.write(original)
            }
            baos.toByteArray()
        }

        assertEquals(DatabaseArchiveFormat.XZ, DatabaseArchiveDecompressor.detectFormat(compressed))

        val outFile = File.createTempFile("ldoce_xz_test", ".sqlite")
        try {
            var progressCalled = false
            val result = DatabaseArchiveDecompressor.extractSqliteToFile(
                rawInput = ByteArrayInputStream(compressed),
                destFile = outFile,
                expectedInputBytes = compressed.size.toLong(),
                onProgress = { progressCalled = true }
            )

            assertEquals(DatabaseArchiveFormat.XZ, result.format)
            assertEquals(original.size.toLong(), result.outputBytesWritten)
            assertTrue(progressCalled)
            assertArrayEquals(original, outFile.readBytes())
        } finally {
            outFile.delete()
        }
    }

    @Test
    fun `auto-detects and decompresses GZIP-compressed sqlite stream`() {
        val original = buildFakeSqlitePayload(12_000)
        val compressed = ByteArrayOutputStream().use { baos ->
            GZIPOutputStream(baos).use { gzOut -> gzOut.write(original) }
            baos.toByteArray()
        }

        assertEquals(DatabaseArchiveFormat.GZIP, DatabaseArchiveDecompressor.detectFormat(compressed))

        val outFile = File.createTempFile("ldoce_gz_test", ".sqlite")
        try {
            val result = DatabaseArchiveDecompressor.extractSqliteToFile(
                rawInput = ByteArrayInputStream(compressed),
                destFile = outFile,
                expectedInputBytes = compressed.size.toLong()
            )
            assertEquals(DatabaseArchiveFormat.GZIP, result.format)
            assertArrayEquals(original, outFile.readBytes())
        } finally {
            outFile.delete()
        }
    }

    @Test
    fun `auto-detects and extracts sqlite inside ZIP skipping macOS metadata entries`() {
        val original = buildFakeSqlitePayload(10_240)
        val zipBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("__MACOSX/._ldoce.sqlite"))
                zos.write("appledouble metadata".toByteArray())
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("README.txt"))
                zos.write("notes".toByteArray())
                zos.closeEntry()

                zos.putNextEntry(ZipEntry("ldoce_decompressed.sqlite"))
                zos.write(original)
                zos.closeEntry()
            }
            baos.toByteArray()
        }

        assertEquals(DatabaseArchiveFormat.ZIP, DatabaseArchiveDecompressor.detectFormat(zipBytes))

        val outFile = File.createTempFile("ldoce_zip_test", ".sqlite")
        try {
            val result = DatabaseArchiveDecompressor.extractSqliteToFile(
                rawInput = ByteArrayInputStream(zipBytes),
                destFile = outFile,
                expectedInputBytes = zipBytes.size.toLong()
            )
            assertEquals(DatabaseArchiveFormat.ZIP, result.format)
            assertArrayEquals(original, outFile.readBytes())
        } finally {
            outFile.delete()
        }
    }

    @Test
    fun `extracts XZ-compressed ldoce sqlite nested inside a ZIP archive`() {
        val original = buildFakeSqlitePayload(9_000)
        val xzInner = ByteArrayOutputStream().use { baos ->
            XZOutputStream(baos, LZMA2Options(LZMA2Options.PRESET_MIN)).use { it.write(original) }
            baos.toByteArray()
        }
        val zipBytes = ByteArrayOutputStream().use { baos ->
            ZipOutputStream(baos).use { zos ->
                zos.putNextEntry(ZipEntry("ldoce.sqlite"))
                zos.write(xzInner)
                zos.closeEntry()
            }
            baos.toByteArray()
        }

        val outFile = File.createTempFile("ldoce_zip_xz_test", ".sqlite")
        try {
            val result = DatabaseArchiveDecompressor.extractSqliteToFile(
                rawInput = ByteArrayInputStream(zipBytes),
                destFile = outFile
            )
            assertEquals(DatabaseArchiveFormat.ZIP, result.format)
            assertArrayEquals(original, outFile.readBytes())
        } finally {
            outFile.delete()
        }
    }

    @Test
    fun `copies raw uncompressed sqlite directly and rejects non-sqlite files`() {
        val original = buildFakeSqlitePayload(4_096)
        assertEquals(DatabaseArchiveFormat.RAW_SQLITE, DatabaseArchiveDecompressor.detectFormat(original))

        val outFile = File.createTempFile("ldoce_raw_test", ".sqlite")
        try {
            val result = DatabaseArchiveDecompressor.extractSqliteToFile(
                rawInput = ByteArrayInputStream(original),
                destFile = outFile
            )
            assertEquals(DatabaseArchiveFormat.RAW_SQLITE, result.format)
            assertArrayEquals(original, outFile.readBytes())
        } finally {
            outFile.delete()
        }

        // Non-SQLite text file rejected
        val invalidFile = File.createTempFile("ldoce_invalid_test", ".sqlite")
        try {
            try {
                DatabaseArchiveDecompressor.extractSqliteToFile(
                    rawInput = ByteArrayInputStream("not a sqlite file at all".toByteArray()),
                    destFile = invalidFile
                )
                fail("Expected IllegalArgumentException for unsupported file")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message.orEmpty().contains("Unsupported"))
            }
        } finally {
            invalidFile.delete()
        }

        // XZ archive wrapping non-SQLite text rejected
        val xzText = ByteArrayOutputStream().use { baos ->
            XZOutputStream(baos, LZMA2Options(LZMA2Options.PRESET_MIN)).use {
                it.write("plain text inside xz archive".toByteArray())
            }
            baos.toByteArray()
        }
        val invalidXzFile = File.createTempFile("ldoce_invalid_xz_test", ".sqlite")
        try {
            try {
                DatabaseArchiveDecompressor.extractSqliteToFile(
                    rawInput = ByteArrayInputStream(xzText),
                    destFile = invalidXzFile
                )
                fail("Expected IllegalArgumentException for non-SQLite inside XZ")
            } catch (expected: IllegalArgumentException) {
                assertTrue(expected.message.orEmpty().contains("not a valid SQLite 3"))
            }
        } finally {
            invalidXzFile.delete()
        }
    }
}
