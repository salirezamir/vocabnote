package com.example.data.local

import org.tukaani.xz.XZInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.io.PushbackInputStream
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

enum class DatabaseArchiveFormat(val displayName: String, val isCompressed: Boolean) {
    RAW_SQLITE("SQLite 3", false),
    XZ("XZ", true),
    GZIP("GZIP", true),
    ZIP("ZIP", true),
    UNKNOWN("Unknown", false)
}

data class DecompressionProgress(
    val format: DatabaseArchiveFormat,
    val inputBytesRead: Long,
    val expectedInputBytes: Long,
    val outputBytesWritten: Long
)

data class DecompressionResult(
    val format: DatabaseArchiveFormat,
    val inputBytesRead: Long,
    val outputBytesWritten: Long
)

/**
 * Pure-JVM, streaming archive auto-detector and decompressor for Longman SQLite files.
 * Detects XZ, GZIP, ZIP, and raw SQLite 3 strictly by magic header bytes (never by filename),
 * so compressed files named `ldoce.sqlite` decompress transparently in 64 KiB chunks.
 */
object DatabaseArchiveDecompressor {

    val SQLITE_MAGIC_HEADER: ByteArray = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
    private val XZ_MAGIC_HEADER: ByteArray = byteArrayOf(
        0xFD.toByte(), 0x37, 0x7A, 0x58, 0x5A, 0x00
    )
    private val GZIP_MAGIC_HEADER: ByteArray = byteArrayOf(
        0x1F, 0x8B.toByte()
    )
    private val ZIP_MAGIC_HEADER: ByteArray = byteArrayOf(
        0x50, 0x4B, 0x03, 0x04
    )

    private const val HEADER_PROBE_SIZE = 16
    private const val BUFFER_SIZE = 64 * 1024

    fun detectFormat(header: ByteArray, length: Int = header.size): DatabaseArchiveFormat {
        if (length >= SQLITE_MAGIC_HEADER.size && matchesPrefix(header, SQLITE_MAGIC_HEADER)) {
            return DatabaseArchiveFormat.RAW_SQLITE
        }
        if (length >= XZ_MAGIC_HEADER.size && matchesPrefix(header, XZ_MAGIC_HEADER)) {
            return DatabaseArchiveFormat.XZ
        }
        if (length >= GZIP_MAGIC_HEADER.size && matchesPrefix(header, GZIP_MAGIC_HEADER)) {
            return DatabaseArchiveFormat.GZIP
        }
        if (length >= ZIP_MAGIC_HEADER.size && matchesPrefix(header, ZIP_MAGIC_HEADER)) {
            return DatabaseArchiveFormat.ZIP
        }
        return DatabaseArchiveFormat.UNKNOWN
    }

    fun isValidSqliteHeader(header: ByteArray, length: Int = header.size): Boolean =
        length >= SQLITE_MAGIC_HEADER.size && matchesPrefix(header, SQLITE_MAGIC_HEADER)

    /**
     * Streams [rawInput] into [destFile], automatically decompressing XZ, GZIP, or ZIP archives
     * and validating that the extracted output is a genuine SQLite 3 database.
     */
    fun extractSqliteToFile(
        rawInput: InputStream,
        destFile: File,
        expectedInputBytes: Long = -1L,
        checkCancellation: () -> Unit = {},
        onProgress: (DecompressionProgress) -> Unit = {}
    ): DecompressionResult {
        val countingInput = CountingInputStream(rawInput)
        val pushback = PushbackInputStream(countingInput, HEADER_PROBE_SIZE)

        val header = ByteArray(HEADER_PROBE_SIZE)
        val headerRead = readFullyUpTo(pushback, header)
        if (headerRead <= 0) {
            throw IllegalArgumentException("The selected file is empty.")
        }
        pushback.unread(header, 0, headerRead)

        val format = detectFormat(header, headerRead)
        if (format == DatabaseArchiveFormat.UNKNOWN) {
            throw IllegalArgumentException(
                "Unsupported file format. Please select an uncompressed SQLite 3 database or an XZ, GZIP, or ZIP compressed Longman database."
            )
        }

        val outputBytes = when (format) {
            DatabaseArchiveFormat.RAW_SQLITE -> {
                copyAndValidateSqliteStream(
                    source = pushback,
                    destFile = destFile,
                    format = format,
                    countingInput = countingInput,
                    expectedInputBytes = expectedInputBytes,
                    checkCancellation = checkCancellation,
                    onProgress = onProgress
                )
            }
            DatabaseArchiveFormat.XZ -> {
                XZInputStream(pushback).use { xzIn ->
                    copyAndValidateSqliteStream(
                        source = xzIn,
                        destFile = destFile,
                        format = format,
                        countingInput = countingInput,
                        expectedInputBytes = expectedInputBytes,
                        checkCancellation = checkCancellation,
                        onProgress = onProgress
                    )
                }
            }
            DatabaseArchiveFormat.GZIP -> {
                GZIPInputStream(pushback, BUFFER_SIZE).use { gzIn ->
                    copyAndValidateSqliteStream(
                        source = gzIn,
                        destFile = destFile,
                        format = format,
                        countingInput = countingInput,
                        expectedInputBytes = expectedInputBytes,
                        checkCancellation = checkCancellation,
                        onProgress = onProgress
                    )
                }
            }
            DatabaseArchiveFormat.ZIP -> {
                extractFromZipArchive(
                    zipSource = pushback,
                    destFile = destFile,
                    countingInput = countingInput,
                    expectedInputBytes = expectedInputBytes,
                    checkCancellation = checkCancellation,
                    onProgress = onProgress
                )
            }
            DatabaseArchiveFormat.UNKNOWN -> error("Unreachable")
        }

        return DecompressionResult(
            format = format,
            inputBytesRead = countingInput.bytesRead,
            outputBytesWritten = outputBytes
        )
    }

    private fun extractFromZipArchive(
        zipSource: InputStream,
        destFile: File,
        countingInput: CountingInputStream,
        expectedInputBytes: Long,
        checkCancellation: () -> Unit,
        onProgress: (DecompressionProgress) -> Unit
    ): Long {
        ZipInputStream(zipSource).use { zis ->
            while (true) {
                checkCancellation()
                val entry = zis.nextEntry ?: break
                val entryName = entry.name.orEmpty()
                if (entry.isDirectory || entryName.startsWith("__MACOSX/") || entryName.substringAfterLast('/').startsWith("._")) {
                    zis.closeEntry()
                    continue
                }

                // Peek the entry's header bytes without closing the outer ZipInputStream
                val nonClosingEntryStream = object : FilterInputStream(zis) {
                    override fun close() {
                        // Managed by ZipInputStream.closeEntry()
                    }
                }
                val entryPushback = PushbackInputStream(nonClosingEntryStream, HEADER_PROBE_SIZE)
                val entryHeader = ByteArray(HEADER_PROBE_SIZE)
                val entryHeaderRead = readFullyUpTo(entryPushback, entryHeader)
                if (entryHeaderRead <= 0) {
                    zis.closeEntry()
                    continue
                }
                entryPushback.unread(entryHeader, 0, entryHeaderRead)

                val innerFormat = detectFormat(entryHeader, entryHeaderRead)
                when (innerFormat) {
                    DatabaseArchiveFormat.RAW_SQLITE -> {
                        val written = copyAndValidateSqliteStream(
                            source = entryPushback,
                            destFile = destFile,
                            format = DatabaseArchiveFormat.ZIP,
                            countingInput = countingInput,
                            expectedInputBytes = expectedInputBytes,
                            checkCancellation = checkCancellation,
                            onProgress = onProgress
                        )
                        zis.closeEntry()
                        return written
                    }
                    DatabaseArchiveFormat.XZ -> {
                        val written = XZInputStream(entryPushback).use { xzIn ->
                            copyAndValidateSqliteStream(
                                source = xzIn,
                                destFile = destFile,
                                format = DatabaseArchiveFormat.ZIP,
                                countingInput = countingInput,
                                expectedInputBytes = expectedInputBytes,
                                checkCancellation = checkCancellation,
                                onProgress = onProgress
                            )
                        }
                        zis.closeEntry()
                        return written
                    }
                    DatabaseArchiveFormat.GZIP -> {
                        val written = GZIPInputStream(entryPushback, BUFFER_SIZE).use { gzIn ->
                            copyAndValidateSqliteStream(
                                source = gzIn,
                                destFile = destFile,
                                format = DatabaseArchiveFormat.ZIP,
                                countingInput = countingInput,
                                expectedInputBytes = expectedInputBytes,
                                checkCancellation = checkCancellation,
                                onProgress = onProgress
                            )
                        }
                        zis.closeEntry()
                        return written
                    }
                    else -> {
                        zis.closeEntry()
                    }
                }
            }
        }
        throw IllegalArgumentException(
            "The selected ZIP archive does not contain a valid SQLite 3 database."
        )
    }

    private fun copyAndValidateSqliteStream(
        source: InputStream,
        destFile: File,
        format: DatabaseArchiveFormat,
        countingInput: CountingInputStream,
        expectedInputBytes: Long,
        checkCancellation: () -> Unit,
        onProgress: (DecompressionProgress) -> Unit
    ): Long {
        val outputHeader = ByteArray(SQLITE_MAGIC_HEADER.size)
        var outputHeaderFilled = 0
        var totalWritten = 0L
        var lastReportedOutputMb = -1L
        var lastReportedInputPct = -1

        FileOutputStream(destFile).use { out ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                checkCancellation()
                val read = source.read(buffer)
                if (read <= 0) break

                if (outputHeaderFilled < outputHeader.size) {
                    val needed = (outputHeader.size - outputHeaderFilled).coerceAtMost(read)
                    System.arraycopy(buffer, 0, outputHeader, outputHeaderFilled, needed)
                    outputHeaderFilled += needed
                    if (outputHeaderFilled == outputHeader.size && !isValidSqliteHeader(outputHeader)) {
                        throw IllegalArgumentException(
                            "The decompressed ${format.displayName} file is not a valid SQLite 3 database."
                        )
                    }
                }

                out.write(buffer, 0, read)
                totalWritten += read

                val inputBytes = countingInput.bytesRead
                val inputPct = if (expectedInputBytes > 0L) {
                    ((inputBytes.toDouble() / expectedInputBytes.toDouble()) * 100.0)
                        .toInt()
                        .coerceIn(0, 100)
                } else {
                    -1
                }
                val outputMbBucket = totalWritten / (2L * 1024L * 1024L) // report at least every 2 MiB

                if ((inputPct >= 0 && inputPct != lastReportedInputPct) || outputMbBucket != lastReportedOutputMb) {
                    lastReportedInputPct = inputPct
                    lastReportedOutputMb = outputMbBucket
                    onProgress(
                        DecompressionProgress(
                            format = format,
                            inputBytesRead = inputBytes,
                            expectedInputBytes = expectedInputBytes,
                            outputBytesWritten = totalWritten
                        )
                    )
                }
            }
            out.flush()
        }

        if (!isValidSqliteHeader(outputHeader, outputHeaderFilled)) {
            if (destFile.exists()) destFile.delete()
            throw IllegalArgumentException(
                "The selected file did not contain a valid SQLite 3 database."
            )
        }

        onProgress(
            DecompressionProgress(
                format = format,
                inputBytesRead = countingInput.bytesRead,
                expectedInputBytes = expectedInputBytes,
                outputBytesWritten = totalWritten
            )
        )
        return totalWritten
    }

    private fun readFullyUpTo(input: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val read = input.read(buffer, total, buffer.size - total)
            if (read <= 0) break
            total += read
        }
        return total
    }

    private fun matchesPrefix(data: ByteArray, prefix: ByteArray): Boolean {
        if (data.size < prefix.size) return false
        for (i in prefix.indices) {
            if (data[i] != prefix[i]) return false
        }
        return true
    }

    private class CountingInputStream(input: InputStream) : FilterInputStream(input) {
        @Volatile
        var bytesRead: Long = 0L
            private set

        override fun read(): Int {
            val b = super.read()
            if (b != -1) bytesRead++
            return b
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val count = super.read(b, off, len)
            if (count > 0) bytesRead += count
            return count
        }
    }
}
