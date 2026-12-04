package com.jeevault.app.data.local

import android.content.Context
import androidx.room.*
import com.jeevault.app.data.model.QuestionRecord
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

private val roomJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    coerceInputValues = true
}

@Entity(
    tableName = "questions",
    indices = [
        Index(value = ["uid"]),
        Index(value = ["subject"]),
        Index(value = ["chapter"]),
        Index(value = ["paperName"])
    ]
)
data class QuestionEntity(
    @PrimaryKey val id: Long,
    val uid: String,
    val questionNumber: String,
    val section: String,
    val paperOrder: Int,
    val subject: String,
    val chapter: String,
    val paperName: String,
    val page: Int,
    val imageDataUrl: String,
    val aspectRatio: Double,
    val ocrText: String,
    val firstLineSnippet: String,
    val lastLineSnippet: String,
    val hint: String,
    val answerKey: String,
    val whiteboardDataJson: String?,
    val timeSpent: Long,
    val reattemptTime: Long,
    val noteTag: String,
    val mistakeNote: String,
    val eliminatedOptionsJson: String,
    val solved: Boolean,
    val starred: Boolean,
    val isStitched: Boolean,
    val continuesToNextPage: Boolean,
    val createdAt: Long,
    val questionType: String?
)

fun QuestionEntity.toDomain(): QuestionRecord = QuestionRecord(
    id = id,
    uid = uid,
    questionNumber = questionNumber,
    section = section,
    paperOrder = paperOrder,
    subject = subject,
    chapter = chapter,
    paperName = paperName,
    page = page,
    imageDataUrl = imageDataUrl,
    aspectRatio = aspectRatio,
    ocrText = ocrText,
    firstLineSnippet = firstLineSnippet,
    lastLineSnippet = lastLineSnippet,
    hint = hint,
    answerKey = answerKey,
    whiteboardData = whiteboardDataJson?.let {
        runCatching { roomJson.decodeFromString<JsonElement>(it) }.getOrNull()
    },
    timeSpent = timeSpent,
    reattemptTime = reattemptTime,
    noteTag = noteTag,
    mistakeNote = mistakeNote,
    eliminatedOptions = runCatching { roomJson.decodeFromString<List<String>>(eliminatedOptionsJson) }
        .getOrDefault(emptyList()),
    solved = solved,
    starred = starred,
    isStitched = isStitched,
    continuesToNextPage = continuesToNextPage,
    createdAt = createdAt,
    questionType = questionType
)

fun QuestionRecord.toEntity(): QuestionEntity = QuestionEntity(
    id = id,
    uid = uid,
    questionNumber = questionNumber,
    section = section,
    paperOrder = paperOrder,
    subject = subject,
    chapter = chapter,
    paperName = paperName,
    page = page,
    imageDataUrl = imageDataUrl,
    aspectRatio = aspectRatio,
    ocrText = ocrText,
    firstLineSnippet = firstLineSnippet,
    lastLineSnippet = lastLineSnippet,
    hint = hint,
    answerKey = answerKey,
    whiteboardDataJson = whiteboardData?.let { roomJson.encodeToString(it) },
    timeSpent = timeSpent,
    reattemptTime = reattemptTime,
    noteTag = noteTag,
    mistakeNote = mistakeNote,
    eliminatedOptionsJson = roomJson.encodeToString(eliminatedOptions),
    solved = solved,
    starred = starred,
    isStitched = isStitched,
    continuesToNextPage = continuesToNextPage,
    createdAt = createdAt,
    questionType = questionType
)

@Dao
interface QuestionDao {
    @Query("SELECT * FROM questions")
    suspend fun getAllOnce(): List<QuestionEntity>

    @Query("SELECT * FROM questions")
    fun observeAll(): Flow<List<QuestionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<QuestionEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: QuestionEntity)

    @Query("DELETE FROM questions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM questions")
    suspend fun deleteAll()

    @Transaction
    suspend fun replaceAll(items: List<QuestionEntity>) {
        deleteAll()
        if (items.isNotEmpty()) {
            upsertAll(items)
        }
    }
}

@Database(entities = [QuestionEntity::class], version = 3, exportSchema = false)
abstract class VaultDatabase : RoomDatabase() {
    abstract fun questionDao(): QuestionDao

    companion object {
        @Volatile
        private var INSTANCE: VaultDatabase? = null

        fun getInstance(context: Context): VaultDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VaultDatabase::class.java,
                    "jee_question_vault_v3.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
