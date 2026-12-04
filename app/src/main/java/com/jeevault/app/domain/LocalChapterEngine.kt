package com.jeevault.app.domain

import com.jeevault.app.data.model.LearningChapterStats
import com.jeevault.app.data.model.LearningEvent
import com.jeevault.app.data.model.LearningMemoryPayload
import com.jeevault.app.data.model.SyllabusTaxonomy
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.min

/**
 * Port of local-chapter-engine.js v5.3.0 CRDT Self-Learning Memory
 * ensuring full merge compatibility with `jee_chapter_learning_memory.json` on GitHub Gist.
 */
object LocalChapterEngine {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
    }

    private val LEGACY_ALIAS_MAP = mapOf(
        "Physics::Kinematics" to "Rectilinear Motion",
        "Physics::Laws of Motion & Friction" to "Newton's Laws of Motion",
        "Physics::Work, Energy & Power" to "Work, Power and Energy",
        "Physics::Center of Mass & Collisions" to "COM, Momentum and Collision",
        "Physics::Rotational Mechanics" to "Rigid Body Mechanics",
        "Physics::Fluids & Properties of Matter" to "Fluid Mechanics",
        "Physics::Thermodynamics & KTG" to "Thermodynamics",
        "Physics::Oscillations & Waves" to "Simple Harmonic Motion",
        "Chemistry::Mole Concept & Stoichiometry" to "Some Basic Concepts of Chemistry (Mole Concept)",
        "Chemistry::Chemical & Ionic Equilibrium" to "Chemical Equilibrium",
        "Chemistry::Thermodynamics & Thermochemistry" to "Thermodynamics",
        "Chemistry::p, d & f-Block Elements" to "p-Block Elements",
        "Chemistry::General Organic Chemistry (GOC)" to "GOC-I",
        "Chemistry::Hydrocarbons & Haloalkanes" to "Hydrocarbons",
        "Mathematics::Sequences & Series" to "Sequence and Series",
        "Mathematics::Permutations & Combinations" to "Permutations and Combinations",
        "Mathematics::Limits, Continuity & Differentiability" to "Limits PU",
        "Mathematics::Probability & Trigonometry" to "Probability PU"
    )

    private val STOP_WORDS = setOf(
        "the","and","for","that","with","from","this","which","then","find","value","what","when","where","into","over",
        "each","both","between","given","shown","figure","following","correct","option","statement","true","false",
        "calculate","determine","equal","respectively","assume","consider","about","under","their","there","these",
        "have","been","will","does","such","only","more","less","than","same","two","one","three","four","five",
        "compound","compounds","solution","reaction","particle","system","block","mass","body","ratio","number"
    )

    private val SHORT_SCI_TOKENS = setOf(
        "ph","kp","kc","ka","kb","kw","gi","oi","dl","rs","ez","e1","e2","mu","ke","pe","nm","hz","db","ev","ac","dc","rc","lc","lr"
    )

    fun canonicalizeChapter(subject: String, chapter: String): String =
        LEGACY_ALIAS_MAP["$subject::$chapter"] ?: chapter

    private fun extractFeatures(rawText: String): List<String> {
        val cased = rawText.replace(Regex("[\\r\\n\\t]+"), " ").trim()
        val lower = cased.lowercase()
        val rawWords = Regex("[a-z][a-z0-9]{1,}")
            .findAll(lower)
            .map { it.value }
            .filter { w -> !STOP_WORDS.contains(w) && (w.length >= 3 || SHORT_SCI_TOKENS.contains(w)) }
            .toList()

        val feats = linkedSetOf<String>()
        for (i in rawWords.indices) {
            feats.add(rawWords[i])
            if (i + 1 < rawWords.size) {
                feats.add("${rawWords[i]}_${rawWords[i + 1]}")
            }
        }
        val symRegex = Regex("\\b(?:[A-Z][a-z]?\\d+[A-Za-z0-9]*|SN[12]|E1cb|Ksp|pKa|pKb|pH|VSEPR|IUPAC|SHM|CFSE)\\b")
        symRegex.findAll(cased).forEach { feats.add("SYM:${it.value}") }
        return feats.take(75)
    }

    private fun fnv1a32(str: String): String {
        var h = 0x811c9dc5.toInt()
        for (ch in str) {
            h = h xor ch.code
            h *= 0x01000193
        }
        return (h.toLong() and 0xFFFFFFFFL).toString(36)
    }

    fun parseMemory(rawJson: String?): LearningMemoryPayload {
        if (rawJson.isNullOrBlank()) return LearningMemoryPayload()
        return runCatching { json.decodeFromString<LearningMemoryPayload>(rawJson) }
            .getOrDefault(LearningMemoryPayload())
    }

    fun serializeMemory(mem: LearningMemoryPayload): String = json.encodeToString(mem)

    fun learnCorrection(
        currentMemoryJson: String?,
        rawText: String,
        subject: String,
        chapter: String,
        wrongSubject: String? = null,
        wrongChapter: String? = null
    ): LearningMemoryPayload? {
        val validChapters = SyllabusTaxonomy.SUBJECT_CHAPTERS[subject] ?: return null
        val canonChap = canonicalizeChapter(subject, chapter)
        if (!validChapters.contains(canonChap)) return null

        val feats = extractFeatures(rawText)
        if (feats.isEmpty()) return null

        val store = parseMemory(currentMemoryJson)
        val events = store.events.toMutableMap()
        val sig = "${rawText.lowercase().take(220)}|${feats.take(12).joinToString(",")}"
        val eventId = "ev_${fnv1a32(sig)}"
        val now = System.currentTimeMillis()

        val canonWrong = if (!wrongSubject.isNullOrBlank() && !wrongChapter.isNullOrBlank()) {
            canonicalizeChapter(wrongSubject, wrongChapter)
        } else null
        val validWrong = canonWrong != null &&
            (wrongSubject != subject || canonWrong != canonChap) &&
            (SyllabusTaxonomy.SUBJECT_CHAPTERS[wrongSubject]?.contains(canonWrong) == true)

        events[eventId] = LearningEvent(
            ts = now,
            s = subject,
            c = canonChap,
            ws = if (validWrong) wrongSubject else null,
            wc = if (validWrong) canonWrong else null,
            f = feats
        )
        return rebuildCounts(store.copy(updatedAt = maxOf(store.updatedAt, now), events = events))
    }

    data class MergeResult(
        val merged: LearningMemoryPayload,
        val totalCorrections: Int,
        val localHadNewer: Boolean,
        val remoteHadNewer: Boolean
    )

    fun mergeLearningMemory(localRawJson: String?, remote: LearningMemoryPayload?): MergeResult {
        val local = parseMemory(localRawJson)
        if (remote == null) {
            return MergeResult(local, local.totalDocs, local.totalDocs > 0, false)
        }
        val mergedEvents = local.events.toMutableMap()
        var remoteNewer = false
        var localNewer = false

        for ((id, rEv) in remote.events) {
            val lEv = mergedEvents[id]
            if (lEv == null || rEv.ts > lEv.ts) {
                mergedEvents[id] = rEv
                remoteNewer = true
            }
        }
        for ((id, lEv) in local.events) {
            val rEv = remote.events[id]
            if (rEv == null || lEv.ts > rEv.ts) {
                localNewer = true
            }
        }

        val rebuilt = rebuildCounts(
            LearningMemoryPayload(
                updatedAt = maxOf(local.updatedAt, remote.updatedAt),
                updatedAtISO = java.time.Instant.ofEpochMilli(maxOf(local.updatedAt, remote.updatedAt)).toString(),
                events = mergedEvents,
                legacyBase = remote.legacyBase ?: local.legacyBase
            )
        )
        return MergeResult(rebuilt, rebuilt.totalDocs, localNewer, remoteNewer)
    }

    private fun rebuildCounts(store: LearningMemoryPayload): LearningMemoryPayload {
        val trimmedEvents = if (store.events.size > 1800) {
            store.events.entries
                .sortedByDescending { it.value.ts }
                .take(1800)
                .associate { it.key to it.value }
        } else store.events

        val chapTokens = mutableMapOf<String, MutableMap<String, Int>>()
        val chapNegTokens = mutableMapOf<String, MutableMap<String, Int>>()
        val chapDocs = mutableMapOf<String, Int>()
        val docFreq = mutableMapOf<String, Int>()
        var totalDocs = 0

        for (ev in trimmedEvents.values) {
            val validList = SyllabusTaxonomy.SUBJECT_CHAPTERS[ev.s] ?: continue
            val canonChap = canonicalizeChapter(ev.s, ev.c)
            if (!validList.contains(canonChap) || ev.f.isEmpty()) continue
            val key = "${ev.s}::$canonChap"
            totalDocs++
            chapDocs[key] = (chapDocs[key] ?: 0) + 1
            val tMap = chapTokens.getOrPut(key) { mutableMapOf() }
            for (f in ev.f) {
                tMap[f] = (tMap[f] ?: 0) + 1
                docFreq[f] = (docFreq[f] ?: 0) + 1
            }
            if (!ev.ws.isNullOrBlank() && !ev.wc.isNullOrBlank()) {
                val canonWrong = canonicalizeChapter(ev.ws, ev.wc)
                val wrongKey = "${ev.ws}::$canonWrong"
                if (wrongKey != key && SyllabusTaxonomy.SUBJECT_CHAPTERS[ev.ws]?.contains(canonWrong) == true) {
                    val nMap = chapNegTokens.getOrPut(wrongKey) { mutableMapOf() }
                    for (f in ev.f) nMap[f] = (nMap[f] ?: 0) + 1
                }
            }
        }

        val chapters = (chapTokens.keys + chapNegTokens.keys).associateWith { k ->
            LearningChapterStats(
                docs = chapDocs[k] ?: 0,
                tokens = chapTokens[k] ?: emptyMap(),
                negTokens = chapNegTokens[k] ?: emptyMap()
            )
        }
        return store.copy(
            totalDocs = totalDocs,
            chapters = chapters,
            tokenDocFreq = docFreq,
            events = trimmedEvents
        )
    }
}
