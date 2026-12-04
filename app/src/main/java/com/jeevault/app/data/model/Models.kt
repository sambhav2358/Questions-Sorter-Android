package com.jeevault.app.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlin.random.Random

const val DEFAULT_GIST_ID = "9259f71c65f635b809f348a7216b6e53"
const val MAX_DAILY_REQ_IST = 19
const val MAX_RPM_REQ = 4

enum class StatusFilter(val label: String) {
    ALL("All"),
    UNSOLVED("Unsolved"),
    SOLVED("Solved"),
    STARRED("Starred")
}

enum class SortMode(val shortLabel: String, val fullLabel: String) {
    Q_NUM("Q.#", "Question Number"),
    TIME_DESC("Time", "Time Spent (High → Low)"),
    NEWEST("New", "Newest Added")
}

enum class SettingsPage(val title: String) {
    HOME("Settings"),
    KEYS("API Keys & Cloud Credentials"),
    THEME("Appearance & Material You Theme"),
    BACKUP("Cloud Sync, Export & Vault Tools"),
    SCANNER("Gemini 3.8 Flash Solver & Scanner")
}

val QUESTION_TAGS = listOf(
    "" to "None (Clear Tag)",
    "Concept" to "Concept",
    "Formula" to "Formula",
    "Calc" to "Calculation",
    "Trap" to "Trap",
    "Redo" to "Redo"
)

val GEMINI_MODELS = listOf(
    "gemini-3.8-flash" to "gemini-3.8-flash (Default • High Precision)",
    "gemini-3.8-flash-lite" to "gemini-3.8-flash-lite (Fast & Lightweight)"
)

@Serializable
data class QuestionRecord(
    val id: Long = generateUniqueId(),
    val uid: String = generateQuestionUid(),
    val questionNumber: String = "1",
    val section: String = "",
    val paperOrder: Int = 0,
    val subject: String = "Physics",
    val chapter: String = "Basic Mathematics",
    val paperName: String = "Default Paper",
    val page: Int = 1,
    val imageDataUrl: String = "",
    val aspectRatio: Double = 0.42,
    val ocrText: String = "",
    val firstLineSnippet: String = "",
    val lastLineSnippet: String = "",
    val hint: String = "",
    val answerKey: String = "",
    val whiteboardData: JsonElement? = null,
    val timeSpent: Long = 0L,
    val reattemptTime: Long = 0L,
    val noteTag: String = "",
    val mistakeNote: String = "",
    val eliminatedOptions: List<String> = emptyList(),
    val solved: Boolean = false,
    val starred: Boolean = false,
    val isStitched: Boolean = false,
    val continuesToNextPage: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val questionType: String? = null
) {
    val shortSubject: String
        get() = if (subject == "Mathematics") "Maths" else subject

    val hasHint: Boolean
        get() = hint.trim().length > 2

    val hasAnswerKey: Boolean
        get() = answerKey.isNotBlank() && !answerKey.equals("Not solved yet", ignoreCase = true)

    val hasNote: Boolean
        get() = mistakeNote.isNotBlank()

    val hasSavedRoughWork: Boolean
        get() = whiteboardData != null
}

@Serializable
data class RateLimitState(
    val dateIST: String = "",
    val dailyCount: Int = 0,
    val recentTimestamps: List<Long> = emptyList()
)

@Serializable
data class PaperManifestEntry(
    val paperName: String,
    val fileName: String,
    val count: Int
)

@Serializable
data class VaultManifest(
    val app: String = "JEE Sorter Cloud Vault",
    val updatedAt: String = "",
    val totalQuestions: Int = 0,
    val rateLimit: RateLimitState? = null,
    val papers: List<PaperManifestEntry> = emptyList()
)

@Serializable
data class VaultExportBundle(
    val app: String = "Material 3 Question Vault",
    val exportedAt: String = "",
    val count: Int = 0,
    val chapterLearningMemory: JsonElement? = null,
    val questions: List<QuestionRecord> = emptyList()
)

@Serializable
data class LearningEvent(
    val ts: Long = 0L,
    val s: String = "",
    val c: String = "",
    val ws: String? = null,
    val wc: String? = null,
    val f: List<String> = emptyList()
)

@Serializable
data class LearningChapterStats(
    val docs: Int = 0,
    val tokens: Map<String, Int> = emptyMap(),
    val negTokens: Map<String, Int> = emptyMap()
)

@Serializable
data class LearningMemoryPayload(
    val app: String = "JEE Local Chapter Engine Memory",
    val version: String = "5.3.0",
    val updatedAt: Long = 0L,
    val updatedAtISO: String? = null,
    val totalDocs: Int = 0,
    val chapters: Map<String, LearningChapterStats> = emptyMap(),
    val tokenDocFreq: Map<String, Int> = emptyMap(),
    val events: Map<String, LearningEvent> = emptyMap(),
    val legacyBase: JsonElement? = null
)

data class PaperSummary(
    val paperName: String,
    val total: Int,
    val solved: Int,
    val mappedAnswers: Int
)

data class CloudConflictContext(
    val remoteUpdatedAt: String,
    val remoteCount: Int,
    val localLastPullAt: String,
    val localCount: Int,
    val remoteQuestions: List<QuestionRecord>
)

private var localIdSeq = 1
fun generateUniqueId(): Long = System.currentTimeMillis() * 1000L + ((localIdSeq++) % 1000)

fun generateQuestionUid(): String {
    val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
    return buildString(10) {
        repeat(10) { append(chars[Random.nextInt(chars.length)]) }
    }
}

fun sanitizePaperFilename(paperName: String?): String {
    val clean = (paperName ?: "Default_Paper")
        .replace(Regex("[^a-zA-Z0-9_-]"), "_")
        .take(45)
        .ifEmpty { "Default" }
    return "jee_vault_paper_${clean}.json"
}

fun formatTimeSeconds(sec: Long): String {
    val total = sec.coerceAtLeast(0L)
    val m = total / 60L
    val s = total % 60L
    return "%02d:%02d".format(m, s)
}

object SyllabusTaxonomy {
    val SUBJECT_CHAPTERS: Map<String, List<String>> = mapOf(
        "Physics" to listOf(
            "Basic Mathematics",
            "Units and Measurements, Errors and Experiments",
            "Vectors",
            "Rectilinear Motion",
            "Projectile Motion",
            "Relative Motion",
            "Circular Kinematics",
            "Newton's Laws of Motion",
            "Work, Power and Energy",
            "COM, Momentum and Collision",
            "Rigid Body Mechanics",
            "Mechanical properties of Solids (Elasticity)",
            "Thermometry",
            "Thermal Expansion",
            "Calorimetry",
            "Heat Transfer",
            "Kinetic Theory of Gases",
            "Thermodynamics",
            "Fluid Mechanics",
            "Simple Harmonic Motion",
            "Transverse waves (String Waves)",
            "Longitudinal Waves (Sound Waves)",
            "Gravitation",
            "Electrostatics & Capacitors",
            "Current Electricity",
            "Moving Charges & Magnetism",
            "EMI & Alternating Current",
            "Ray & Wave Optics",
            "Modern Physics & Semiconductors"
        ),
        "Chemistry" to listOf(
            "Some Basic Concepts of Chemistry (Mole Concept)",
            "Atomic Structure",
            "Periodic Classification",
            "Chemical Bonding",
            "Gaseous States",
            "Thermodynamics",
            "Chemical Equilibrium",
            "Ionic Equilibrium",
            "Redox Reactions",
            "Equivalent Concept and Volumetric Analysis",
            "IUPAC Nomenclature",
            "GOC-I",
            "GOC-II",
            "Stereochemistry",
            "Hydrocarbons",
            "Hydrogen",
            "s-Block Elements",
            "Environmental Chemistry",
            "p-Block Elements",
            "Electrochemistry & Kinetics",
            "Solutions & Colligative Properties",
            "Coordination Compounds",
            "Carbonyl Compounds, Alcohols & Acids",
            "Amines & Biomolecules"
        ),
        "Mathematics" to listOf(
            "Basic Maths",
            "Sets",
            "Relations",
            "Introduction to Functions (PU)",
            "Linear Inequalities PU",
            "Fundamentals-1 & 2",
            "Quadratic Equations and Expressions",
            "Quadratic Equations & Complex Numbers",
            "Sequence and Series",
            "Binomial Theorem for any index",
            "Permutations and Combinations",
            "Trigonometric Ratios and Identities",
            "Trigonometric Equations and Inequalities",
            "Properties of Triangles",
            "Introduction to Co-ordinate Geometry",
            "Straight Lines",
            "Pair of Lines",
            "Circles",
            "Parabola",
            "Ellipse",
            "Hyperbola",
            "Introduction to 3D Geometry PU",
            "Statistics",
            "Limits PU",
            "Methods of Differentiation",
            "Functions",
            "Probability PU",
            "Matrices & Determinants",
            "Application of Derivatives (AOD)",
            "Indefinite & Definite Integration",
            "Differential Equations & Area",
            "Vectors & 3D Geometry"
        )
    )
}
