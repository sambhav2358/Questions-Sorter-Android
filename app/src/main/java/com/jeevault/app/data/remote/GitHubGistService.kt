package com.jeevault.app.data.remote

import com.jeevault.app.data.model.*
import com.jeevault.app.domain.LocalChapterEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlin.math.roundToLong

@Serializable
data class GistFilePayload(
    val filename: String? = null,
    val content: String? = null,
    val truncated: Boolean = false,
    val raw_url: String? = null
)

@Serializable
data class GistResponse(
    val id: String = "",
    val updated_at: String = "",
    val files: Map<String, GistFilePayload> = emptyMap()
)

data class CloudPullResult(
    val questions: List<QuestionRecord>,
    val manifest: VaultManifest?,
    val mergedLearningMemory: LearningMemoryPayload,
    val learningCorrectionsCount: Int,
    val skippedDueToSameTimestamp: Boolean = false
)

sealed class CloudPushResult {
    data class Success(val updatedAtIso: String, val syncedCount: Int) : CloudPushResult()
    data class Conflict(val context: CloudConflictContext) : CloudPushResult()
    data class Failure(val message: String) : CloudPushResult()
}

class GitHubGistService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
        isLenient = true
    }

    private val jsonPretty = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private fun JsonObject.str(key: String, default: String = ""): String {
        val el = this[key] ?: return default
        if (el is JsonNull) return default
        return (el as? JsonPrimitive)?.content ?: default
    }

    private fun JsonObject.longVal(key: String, default: Long = 0L): Long {
        val el = this[key] as? JsonPrimitive ?: return default
        if (el is JsonNull) return default
        return el.longOrNull ?: el.doubleOrNull?.roundToLong() ?: el.content.toDoubleOrNull()?.roundToLong() ?: default
    }

    private fun JsonObject.intVal(key: String, default: Int = 0): Int {
        val el = this[key] as? JsonPrimitive ?: return default
        if (el is JsonNull) return default
        return el.intOrNull ?: el.doubleOrNull?.roundToInt() ?: el.content.toDoubleOrNull()?.roundToInt() ?: default
    }

    private fun JsonObject.doubleVal(key: String, default: Double = 0.42): Double {
        val el = this[key] as? JsonPrimitive ?: return default
        if (el is JsonNull) return default
        return el.doubleOrNull ?: el.content.toDoubleOrNull() ?: default
    }

    private fun JsonObject.boolVal(key: String, default: Boolean = false): Boolean {
        val el = this[key] as? JsonPrimitive ?: return default
        if (el is JsonNull) return default
        return el.booleanOrNull ?: el.content.equals("true", ignoreCase = true)
    }

    private fun JsonObject.strList(key: String): List<String> {
        val arr = this[key] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.filter { it.isNotBlank() }
    }

    /**
     * Tolerant JSON parser for `jee_vault_paper_*.json` files written by the web app.
     * Never drops a paper due to JS numeric/string/null quirks.
     */
    fun parseQuestionListLenient(rawJson: String): List<QuestionRecord> {
        val root = runCatching { json.parseToJsonElement(rawJson) }.getOrNull() as? JsonArray ?: return emptyList()
        return root.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val rawId = obj.longVal("id", 0L)
            val rawUid = obj.str("uid", "").trim()
            val wb = obj["whiteboardData"]?.takeUnless { it is JsonNull }
            QuestionRecord(
                id = if (rawId != 0L) rawId else generateUniqueId(),
                uid = rawUid.ifBlank { generateQuestionUid() },
                questionNumber = obj.str("questionNumber", "1").ifBlank { "1" },
                section = obj.str("section", ""),
                paperOrder = obj.intVal("paperOrder", 0),
                subject = obj.str("subject", "Physics").ifBlank { "Physics" },
                chapter = obj.str("chapter", "General").ifBlank { "General" },
                paperName = obj.str("paperName", "Default Paper").ifBlank { "Default Paper" },
                page = obj.intVal("page", 1).coerceAtLeast(1),
                imageDataUrl = obj.str("imageDataUrl", ""),
                aspectRatio = obj.doubleVal("aspectRatio", 0.42).let { if (it > 0.05) it else 0.42 },
                ocrText = obj.str("ocrText", ""),
                firstLineSnippet = obj.str("firstLineSnippet", ""),
                lastLineSnippet = obj.str("lastLineSnippet", ""),
                hint = obj.str("hint", ""),
                answerKey = obj.str("answerKey", ""),
                whiteboardData = wb,
                timeSpent = obj.longVal("timeSpent", 0L).coerceAtLeast(0L),
                reattemptTime = obj.longVal("reattemptTime", 0L).coerceAtLeast(0L),
                noteTag = obj.str("noteTag", ""),
                mistakeNote = obj.str("mistakeNote", ""),
                eliminatedOptions = obj.strList("eliminatedOptions"),
                solved = obj.boolVal("solved", false),
                starred = obj.boolVal("starred", false),
                isStitched = obj.boolVal("isStitched", false),
                continuesToNextPage = obj.boolVal("continuesToNextPage", false),
                createdAt = obj.longVal("createdAt", System.currentTimeMillis()),
                questionType = obj.str("questionType", "").ifBlank { null }
            )
        }
    }

    private suspend fun fetchGist(token: String?): GistResponse = withContext(Dispatchers.IO) {
        val url = "https://api.github.com/gists/$DEFAULT_GIST_ID?t=${System.currentTimeMillis()}"
        val builder = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "JEE-Questions-Vault-Android/8.1")
            .header("Cache-Control", "no-cache")
        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "Bearer ${token.trim()}")
        }
        client.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) {
                val hint = when {
                    resp.code == 403 && token.isNullOrBlank() -> "GitHub API rate limit (HTTP 403) — add your GitHub PAT in Settings → API Keys"
                    resp.code == 401 -> "Invalid GitHub PAT (HTTP 401) — check your token in Settings → API Keys"
                    resp.code == 404 -> "Gist not found (HTTP 404)"
                    else -> "HTTP ${resp.code}: ${resp.message}"
                }
                throw IllegalStateException(hint)
            }
            val body = resp.body?.string() ?: throw IllegalStateException("Empty Gist response")
            json.decodeFromString<GistResponse>(body)
        }
    }

    private suspend fun resolveFileContent(fileObj: GistFilePayload): String? = withContext(Dispatchers.IO) {
        if (!fileObj.truncated && fileObj.content != null) return@withContext fileObj.content
        val rawUrl = fileObj.raw_url ?: return@withContext fileObj.content
        repeat(2) { attempt ->
            runCatching {
                val req = Request.Builder()
                    .url(rawUrl)
                    .header("User-Agent", "JEE-Questions-Vault-Android/8.1")
                    .header("Cache-Control", "no-cache")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) return@withContext resp.body?.string()
                }
            }
            if (attempt == 0) kotlinx.coroutines.delay(450L)
        }
        fileObj.content
    }

    suspend fun pullFromCloud(
        token: String?,
        localLastUpdatedAt: String,
        localLearningJson: String?,
        silentBackgroundIfUnchanged: Boolean,
        hasLocalQuestions: Boolean
    ): CloudPullResult {
        val gist = fetchGist(token)
        val manifestFile = gist.files["jee_vault_manifest.json"]
        val manifest = manifestFile?.let { f ->
            resolveFileContent(f)?.let { raw ->
                runCatching { json.decodeFromString<VaultManifest>(raw) }.getOrNull()
            }
        }

        val remoteMem = gist.files["jee_chapter_learning_memory.json"]?.let { f ->
            resolveFileContent(f)?.let { raw ->
                runCatching { json.decodeFromString<LearningMemoryPayload>(raw) }.getOrNull()
            }
        }
        val memMerge = LocalChapterEngine.mergeLearningMemory(localLearningJson, remoteMem)

        if (silentBackgroundIfUnchanged &&
            hasLocalQuestions &&
            !manifest?.updatedAt.isNullOrBlank() &&
            manifest?.updatedAt == localLastUpdatedAt
        ) {
            return CloudPullResult(
                questions = emptyList(),
                manifest = manifest,
                mergedLearningMemory = memMerge.merged,
                learningCorrectionsCount = memMerge.totalCorrections,
                skippedDueToSameTimestamp = true
            )
        }

        val paperFiles = gist.files.entries.filter { it.key.startsWith("jee_vault_paper_") }
        val paperLists = coroutineScope {
            paperFiles.map { (_, fileObj) ->
                async(Dispatchers.IO) {
                    val content = resolveFileContent(fileObj) ?: return@async emptyList<QuestionRecord>()
                    parseQuestionListLenient(content)
                }
            }.awaitAll()
        }

        // Guarantee unique IDs & UIDs across all pulled papers
        val seenIds = mutableSetOf<Long>()
        val seenUids = mutableSetOf<String>()
        val restored = mutableListOf<QuestionRecord>()
        for (list in paperLists) {
            for (q in list) {
                val safeId = if (seenIds.add(q.id)) q.id else generateUniqueId().also { seenIds.add(it) }
                val safeUid = if (q.uid.isNotBlank() && seenUids.add(q.uid)) q.uid else generateQuestionUid().also { seenUids.add(it) }
                restored.add(q.copy(id = safeId, uid = safeUid))
            }
        }

        return CloudPullResult(
            questions = restored,
            manifest = manifest,
            mergedLearningMemory = memMerge.merged,
            learningCorrectionsCount = memMerge.totalCorrections,
            skippedDueToSameTimestamp = false
        )
    }

    suspend fun pushToCloud(
        token: String,
        questions: List<QuestionRecord>,
        rateLimit: RateLimitState,
        localLastUpdatedAt: String,
        localLearningJson: String?,
        forceOverwrite: Boolean = false
    ): CloudPushResult = withContext(Dispatchers.IO) {
        if (token.isBlank()) return@withContext CloudPushResult.Failure("Missing GitHub PAT")
        try {
            val existingGist = fetchGist(token)

            val remoteManifestStr = existingGist.files["jee_vault_manifest.json"]?.let { resolveFileContent(it) }
            val remoteManifest = remoteManifestStr?.let {
                runCatching { json.decodeFromString<VaultManifest>(it) }.getOrNull()
            }

            if (!forceOverwrite && remoteManifest != null && remoteManifest.updatedAt.isNotBlank() && localLastUpdatedAt.isNotBlank()) {
                val remoteMs = runCatching { Instant.parse(remoteManifest.updatedAt).toEpochMilli() }.getOrDefault(0L)
                val localKnownMs = runCatching { Instant.parse(localLastUpdatedAt).toEpochMilli() }.getOrDefault(0L)
                if (remoteMs > 0L && localKnownMs > 0L && remoteMs > localKnownMs + 2000L) {
                    val remoteQs = mutableListOf<QuestionRecord>()
                    for ((fName, fileObj) in existingGist.files) {
                        if (!fName.startsWith("jee_vault_paper_")) continue
                        val raw = resolveFileContent(fileObj) ?: continue
                        remoteQs.addAll(parseQuestionListLenient(raw))
                    }
                    return@withContext CloudPushResult.Conflict(
                        CloudConflictContext(
                            remoteUpdatedAt = remoteManifest.updatedAt,
                            remoteCount = remoteManifest.totalQuestions,
                            localLastPullAt = localLastUpdatedAt,
                            localCount = questions.size,
                            remoteQuestions = remoteQs
                        )
                    )
                }
            }

            val remoteMem = existingGist.files["jee_chapter_learning_memory.json"]?.let { f ->
                resolveFileContent(f)?.let { raw ->
                    runCatching { json.decodeFromString<LearningMemoryPayload>(raw) }.getOrNull()
                }
            }
            val mergedMem = LocalChapterEngine.mergeLearningMemory(localLearningJson, remoteMem).merged

            val paperGroups = questions.groupBy { it.paperName.ifBlank { "Default Paper" } }
            val nowIso = Instant.now().toString()
            val manifest = VaultManifest(
                app = "JEE Sorter Cloud Vault",
                updatedAt = nowIso,
                totalQuestions = questions.size,
                rateLimit = rateLimit,
                papers = paperGroups.map { (pName, qList) ->
                    PaperManifestEntry(
                        paperName = pName,
                        fileName = sanitizePaperFilename(pName),
                        count = qList.size
                    )
                }
            )

            val filesObj = buildJsonObject {
                putJsonObject("jee_vault_manifest.json") {
                    put("content", jsonPretty.encodeToString(manifest))
                }
                for ((pName, qList) in paperGroups) {
                    putJsonObject(sanitizePaperFilename(pName)) {
                        put("content", json.encodeToString(qList))
                    }
                }
                if (mergedMem.totalDocs > 0) {
                    putJsonObject("jee_chapter_learning_memory.json") {
                        put("content", json.encodeToString(mergedMem))
                    }
                }
                val activePaperFiles = paperGroups.keys.map { sanitizePaperFilename(it) }.toSet()
                for (oldFile in existingGist.files.keys) {
                    if (oldFile.startsWith("jee_vault_paper_") && !activePaperFiles.contains(oldFile)) {
                        put(oldFile, JsonNull)
                    }
                }
            }

            val patchBody = buildJsonObject {
                put("description", "JEE Sorter Question Vault Cloud Backup (Auto-Synced)")
                put("files", filesObj)
            }.toString()

            val req = Request.Builder()
                .url("https://api.github.com/gists/$DEFAULT_GIST_ID")
                .patch(patchBody.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .header("Authorization", "Bearer ${token.trim()}")
                .header("User-Agent", "JEE-Questions-Vault-Android/8.1")
                .header("Accept", "application/vnd.github+json")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext CloudPushResult.Failure("HTTP ${resp.code}: ${resp.message}")
                }
            }
            CloudPushResult.Success(updatedAtIso = nowIso, syncedCount = questions.size)
        } catch (e: Exception) {
            CloudPushResult.Failure(e.message ?: "Network error")
        }
    }

    suspend fun solveSingleQuestionWithGemini(
        apiKey: String,
        preferredModel: String,
        q: QuestionRecord,
        currentRateLimit: RateLimitState
    ): Result<Triple<String, String, RateLimitState>> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext Result.failure(IllegalStateException("Missing Gemini API Key"))
        val istToday = ZonedDateTime.now(ZoneId.of("Asia/Kolkata"))
            .format(DateTimeFormatter.ISO_LOCAL_DATE)
        val nowMs = System.currentTimeMillis()
        val normalizedRl = if (currentRateLimit.dateIST != istToday) {
            RateLimitState(dateIST = istToday, dailyCount = 0, recentTimestamps = emptyList())
        } else {
            currentRateLimit.copy(recentTimestamps = currentRateLimit.recentTimestamps.filter { nowMs - it < 60_000L })
        }

        if (normalizedRl.dailyCount >= MAX_DAILY_REQ_IST) {
            return@withContext Result.failure(IllegalStateException("Daily limit reached (${normalizedRl.dailyCount}/$MAX_DAILY_REQ_IST IST)."))
        }
        if (normalizedRl.recentTimestamps.size >= MAX_RPM_REQ) {
            return@withContext Result.failure(IllegalStateException("Rate limit guard (4 req/min): please wait a few seconds."))
        }

        val base64Jpeg = q.imageDataUrl.substringAfter(",", q.imageDataUrl)
        val prompt = """
            You are an expert IIT-JEE Advanced faculty solver.
            Analyze this JEE question image (${q.subject} - ${q.chapter}).
            1. Determine the exact final `answerKey` (e.g., "(B)", "(A, C)", "4", "18", or concise final expression).
            2. Write a sharp, high-yield `hint` in strictly 1 single sentence that gives the core physical/chemical/mathematical principle or setup without giving away the full step-by-step algebra.
        """.trimIndent()

        val payload = buildJsonObject {
            putJsonArray("contents") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("parts") {
                        addJsonObject { put("text", prompt) }
                        addJsonObject {
                            putJsonObject("inlineData") {
                                put("mimeType", "image/jpeg")
                                put("data", base64Jpeg)
                            }
                        }
                    }
                }
            }
            putJsonObject("generationConfig") {
                put("temperature", 0.1)
                put("responseMimeType", "application/json")
                putJsonObject("responseSchema") {
                    put("type", "OBJECT")
                    putJsonObject("properties") {
                        putJsonObject("answerKey") { put("type", "STRING") }
                        putJsonObject("hint") { put("type", "STRING") }
                    }
                    putJsonArray("required") {
                        add("answerKey"); add("hint")
                    }
                }
            }
        }.toString()

        val targetModel = resolveActiveGeminiModel(preferredModel, apiKey)
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$targetModel:generateContent?key=$apiKey"
        val req = Request.Builder()
            .url(url)
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        runCatching {
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) error("HTTP ${resp.code}: ${body.take(120)}")
                val root = json.parseToJsonElement(body).jsonObject
                val text = root["candidates"]?.jsonArray?.firstOrNull()
                    ?.jsonObject?.get("content")?.jsonObject?.get("parts")?.jsonArray?.firstOrNull()
                    ?.jsonObject?.get("text")?.jsonPrimitive?.content
                    ?: error("Empty Gemini response")
                val parsed = json.parseToJsonElement(text).jsonObject
                val ans = parsed["answerKey"]?.jsonPrimitive?.content?.trim().orEmpty()
                val hint = parsed["hint"]?.jsonPrimitive?.content?.trim().orEmpty()
                val updatedRl = normalizedRl.copy(
                    dailyCount = normalizedRl.dailyCount + 1,
                    recentTimestamps = normalizedRl.recentTimestamps + System.currentTimeMillis()
                )
                Triple(ans, hint, updatedRl)
            }
        }
    }

    private fun resolveActiveGeminiModel(preferredModel: String, apiKey: String): String {
        val isLite = preferredModel.contains("lite", ignoreCase = true)
        return runCatching {
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models?key=$apiKey")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching preferredModel
                val root = json.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject
                val available = root["models"]?.jsonArray?.mapNotNull { m ->
                    val obj = m.jsonObject
                    val methods = obj["supportedGenerationMethods"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()
                    if (methods.contains("generateContent")) {
                        obj["name"]?.jsonPrimitive?.content?.removePrefix("models/")
                    } else null
                } ?: emptyList()

                if (available.contains(preferredModel)) return@runCatching preferredModel
                val flash = available.filter { it.contains("flash", true) && !Regex("8b|tts|audio|image", RegexOption.IGNORE_CASE).containsMatchIn(it) }
                if (isLite) flash.firstOrNull { it.contains("lite", true) }?.let { return@runCatching it }
                flash.maxOrNull() ?: preferredModel
            }
        }.getOrDefault(preferredModel)
    }
}
