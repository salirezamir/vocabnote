package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.AnkiStudyScheduler
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "local_notebooks")
data class LocalNotebookEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(
    tableName = "local_entries",
    foreignKeys = [
        ForeignKey(
            entity = LocalNotebookEntity::class,
            parentColumns = ["id"],
            childColumns = ["notebookId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["notebookId"])]
)
data class LocalVocabEntryEntity(
    @PrimaryKey val id: String,
    val notebookId: String,
    val word: String,
    val pronunciation: String,
    val audioUrl: String,
    val wordFamilyJson: String,
    val meaning: String,
    val synonymsJson: String,
    val antonymsJson: String,
    val collocationsJson: String,
    val example: String,
    val masteryStatus: String,
    val srsIntervalDays: Double = 0.0,
    val srsEaseFactor: Double = AnkiStudyScheduler.DEFAULT_EASE_FACTOR,
    val srsRepetitions: Int = 0,
    val srsLapses: Int = 0,
    val srsDueAtMillis: Long = 0L,
    val srsLastReviewedAtMillis: Long = 0L,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Dao
interface LocalNotebookDao {
    @Query("SELECT * FROM local_notebooks ORDER BY createdAtMillis ASC")
    fun observeNotebooks(): Flow<List<LocalNotebookEntity>>

    @Query("SELECT * FROM local_notebooks ORDER BY createdAtMillis ASC")
    suspend fun getAllNotebooksOnce(): List<LocalNotebookEntity>

    @Query("SELECT COUNT(*) FROM local_notebooks")
    suspend fun countNotebooks(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNotebook(notebook: LocalNotebookEntity)

    @Query("UPDATE local_notebooks SET name = :name, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun renameNotebook(id: String, name: String, updatedAtMillis: Long)

    @Query("DELETE FROM local_notebooks WHERE id = :id")
    suspend fun deleteNotebookById(id: String)

    @Query("DELETE FROM local_notebooks")
    suspend fun deleteAllNotebooks()
}

@Dao
interface LocalVocabEntryDao {
    @Query("SELECT * FROM local_entries ORDER BY createdAtMillis DESC")
    fun observeEntries(): Flow<List<LocalVocabEntryEntity>>

    @Query("SELECT * FROM local_entries ORDER BY createdAtMillis DESC")
    suspend fun getAllEntriesOnce(): List<LocalVocabEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entry: LocalVocabEntryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntries(entries: List<LocalVocabEntryEntity>)

    @Query(
        """
        UPDATE local_entries
        SET word = :word,
            pronunciation = :pronunciation,
            audioUrl = :audioUrl,
            wordFamilyJson = :wordFamilyJson,
            meaning = :meaning,
            synonymsJson = :synonymsJson,
            antonymsJson = :antonymsJson,
            collocationsJson = :collocationsJson,
            example = :example,
            masteryStatus = :masteryStatus,
            updatedAtMillis = :updatedAtMillis
        WHERE id = :id
        """
    )
    suspend fun updateEntryFields(
        id: String,
        word: String,
        pronunciation: String,
        audioUrl: String,
        wordFamilyJson: String,
        meaning: String,
        synonymsJson: String,
        antonymsJson: String,
        collocationsJson: String,
        example: String,
        masteryStatus: String,
        updatedAtMillis: Long
    )

    @Query("UPDATE local_entries SET masteryStatus = :status, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun updateMastery(id: String, status: String, updatedAtMillis: Long)

    @Query(
        """
        UPDATE local_entries
        SET masteryStatus = :status,
            srsIntervalDays = :srsIntervalDays,
            srsEaseFactor = :srsEaseFactor,
            srsRepetitions = :srsRepetitions,
            srsLapses = :srsLapses,
            srsDueAtMillis = :srsDueAtMillis,
            srsLastReviewedAtMillis = :srsLastReviewedAtMillis,
            updatedAtMillis = :updatedAtMillis
        WHERE id = :id
        """
    )
    suspend fun updateStudyReview(
        id: String,
        status: String,
        srsIntervalDays: Double,
        srsEaseFactor: Double,
        srsRepetitions: Int,
        srsLapses: Int,
        srsDueAtMillis: Long,
        srsLastReviewedAtMillis: Long,
        updatedAtMillis: Long
    )

    @Query("DELETE FROM local_entries WHERE id = :id")
    suspend fun deleteEntryById(id: String)

    @Query("DELETE FROM local_entries WHERE notebookId = :notebookId")
    suspend fun deleteEntriesInNotebook(notebookId: String): Int

    @Query("DELETE FROM local_entries")
    suspend fun deleteAllEntries()
}

@Database(
    entities = [LocalNotebookEntity::class, LocalVocabEntryEntity::class],
    version = 2,
    exportSchema = false
)
abstract class VocabLocalDatabase : RoomDatabase() {
    abstract fun notebookDao(): LocalNotebookDao
    abstract fun entryDao(): LocalVocabEntryDao

    companion object {
        @Volatile
        private var INSTANCE: VocabLocalDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE local_entries ADD COLUMN srsIntervalDays REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE local_entries ADD COLUMN srsEaseFactor REAL NOT NULL DEFAULT 2.5")
                db.execSQL("ALTER TABLE local_entries ADD COLUMN srsRepetitions INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE local_entries ADD COLUMN srsLapses INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE local_entries ADD COLUMN srsDueAtMillis INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE local_entries ADD COLUMN srsLastReviewedAtMillis INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun getInstance(context: Context): VocabLocalDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VocabLocalDatabase::class.java,
                    "vocab_notebook_offline.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
