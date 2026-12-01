package app.declic.model

import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

@Serializable
enum class Goal(val label: String, val emoji: String, val blurb: String) {
    SOMMEIL("Mieux dormir", "🌙", "Moins d'écran le soir, des nuits plus longues."),
    CONCENTRATION("Être plus concentré", "🎯", "Travailler ou étudier sans être happé."),
    PROCHES("Être présent pour mes proches", "🫶", "Lever les yeux de l'écran quand ça compte."),
    SERENITE("Réduire le stress", "🌿", "Moins de scroll anxiogène, plus de calme."),
    PASSION("Retrouver du temps pour moi", "🎨", "Sport, lecture, projets : récupérer des heures."),
    ADDICTION("Décrocher d'une addiction", "⛓️", "Jeux, réseaux, porno, paris : couper net.")
}

@Serializable
enum class Moment(val label: String, val emoji: String) {
    REVEIL("Dès le réveil", "☀️"),
    TRAVAIL("Au travail ou en cours", "💼"),
    REPAS("Pendant les repas", "🍽️"),
    TRANSPORTS("Dans les transports", "🚇"),
    SOIREE("Le soir sur le canapé", "🛋️"),
    LIT("Au lit avant de dormir", "🛏️")
}

@Serializable
enum class Trigger(val label: String, val emoji: String) {
    REFLEXE("Par réflexe, sans y penser", "🤖"),
    ENNUI("Par ennui", "🥱"),
    NOTIFS("À cause des notifications", "🔔"),
    FUITE("Pour fuir le stress ou une tâche", "🏃"),
    BESOIN("Surtout quand j'en ai vraiment besoin", "✅")
}

@Serializable
enum class Pace(
    val label: String,
    val emoji: String,
    val desc: String,
    val weeklyRate: Double,
    val increaseDelayHours: Int
) {
    DOUX("Doux", "🐢", "Environ -8 % par semaine. Lent mais très durable.", 0.08, 24),
    EQUILIBRE("Équilibré", "⚖️", "Environ -12 % par semaine. Le bon compromis.", 0.12, 72),
    INTENSE("Intense", "🔥", "Environ -20 % par semaine. Sevrage rapide.", 0.20, 168)
}

@Serializable
enum class AppCategory(val label: String, val emoji: String, val risk: Double) {
    SOCIAL("Réseaux sociaux", "💬", 1.0),
    VIDEO("Vidéo et streaming", "📺", 0.9),
    JEUX("Jeux", "🎮", 0.9),
    ADULTE("Contenu adulte", "🔞", 1.3),
    PARIS("Paris et casino", "🎰", 1.3),
    RENCONTRES("Rencontres", "💘", 0.8),
    SHOPPING("Shopping", "🛍️", 0.7),
    ACTUS("Actualités", "📰", 0.6),
    NAVIGATEUR("Navigateurs", "🌐", 0.5),
    MESSAGERIE("Messagerie", "✉️", 0.35),
    MUSIQUE("Musique et audio", "🎧", 0.15),
    NAVIGATION("GPS et transports", "🧭", 0.0),
    PRODUCTIVITE("Utilitaires et travail", "🛠️", 0.1),
    AUTRE("Autres", "📱", 0.3)
}

@Serializable
enum class WebCategory(val label: String, val emoji: String, val appCategory: AppCategory) {
    JEUX_VIDEO("Jeux vidéo", "🎮", AppCategory.JEUX),
    RESEAUX_SOCIAUX("Réseaux sociaux", "💬", AppCategory.SOCIAL),
    VIDEO("Vidéo et streaming", "📺", AppCategory.VIDEO),
    ADULTE("Contenu adulte", "🔞", AppCategory.ADULTE),
    PARIS("Paris et casino", "🎰", AppCategory.PARIS),
    SHOPPING("Shopping", "🛍️", AppCategory.SHOPPING),
    ACTUS("Actualités", "📰", AppCategory.ACTUS),
    RENCONTRES("Rencontres", "💘", AppCategory.RENCONTRES)
}

@Serializable
data class Profile(
    val firstName: String = "",
    val goals: List<Goal> = emptyList(),
    val estimatedMinutes: Int = 180,
    val targetMinutes: Int = 120,
    val moments: List<Moment> = emptyList(),
    val sinks: List<AppCategory> = emptyList(),
    val triggers: List<Trigger> = emptyList(),
    val pace: Pace = Pace.EQUILIBRE,
    val bedtime: Int = 23 * 60,
    val wake: Int = 7 * 60
)

/** Arrondi aux 5 minutes, minimum 5. */
fun round5(v: Double): Int = max(5, (v / 5.0).roundToInt() * 5)

/**
 * Interpolation géométrique entre la valeur de départ et l'objectif final.
 * f = 0 : départ, f = 1 : objectif. Une décroissance géométrique donne
 * des marches qui paraissent toutes "de la même taille" à l'utilisateur.
 */
fun interpMinutes(start: Int?, final: Int?, f: Double): Int? {
    if (final == null) return null
    if (final <= 0) return 0
    if (start == null || start <= final) return final
    val v = start * (final.toDouble() / start).pow(f.coerceIn(0.0, 1.0))
    return max(final, round5(v))
}

fun interpCount(start: Int?, final: Int?, f: Double): Int? {
    if (final == null) return null
    if (final <= 0) return 0
    if (start == null || start <= final) return final
    val v = start * (final.toDouble() / start).pow(f.coerceIn(0.0, 1.0))
    return max(final, v.roundToInt())
}

@Serializable
data class AppLimit(
    val pkg: String,
    val label: String,
    val category: AppCategory,
    val baselineMinutes: Int = 0,
    val baselineOpens: Int = 0,
    /** Limite quotidienne au début du programme (minutes). */
    val startDaily: Int? = null,
    /** Limite quotidienne visée en fin de programme. 0 = app bloquée. null = pas de limite de temps. */
    val finalDaily: Int? = null,
    val startOpens: Int? = null,
    val finalOpens: Int? = null,
    /** Limite hebdo = limite quotidienne x ce nombre de jours (ex : 6 = un jour "léger" imposé). */
    val weeklyDays: Double? = null,
    /** Limite mensuelle = limite quotidienne x ce nombre de jours. */
    val monthlyDays: Double? = null,
    val intentionPause: Boolean = false,
    val reason: String = ""
) {
    fun currentDaily(f: Double): Int? = interpMinutes(startDaily, finalDaily, f)
    fun currentOpens(f: Double): Int? = interpCount(startOpens, finalOpens, f)
    fun currentWeekly(f: Double): Int? {
        val d = currentDaily(f) ?: return null
        val w = weeklyDays ?: return null
        return (d * w).roundToInt()
    }
    fun currentMonthly(f: Double): Int? {
        val d = currentDaily(f) ?: return null
        val m = monthlyDays ?: return null
        return (d * m).roundToInt()
    }
}

@Serializable
data class WebLimit(
    val category: WebCategory,
    val startDaily: Int? = null,
    /** 0 = catégorie bloquée en permanence. */
    val finalDaily: Int = 0,
    val enabled: Boolean = true,
    val reason: String = ""
) {
    fun current(f: Double): Int = interpMinutes(startDaily, finalDaily, f) ?: 0
}

@Serializable
data class Schedule(
    val id: String,
    val name: String,
    val emoji: String,
    /** Minute de la journée. */
    val start: Int,
    val end: Int,
    /** 1 = lundi ... 7 = dimanche. */
    val days: List<Int> = (1..7).toList(),
    val enabled: Boolean = true
)

@Serializable
data class StepLog(
    val stepIndex: Int,
    val startEpochDay: Long,
    val endEpochDay: Long,
    val budget: Int,
    val successDays: Int,
    val totalDays: Int,
    val advanced: Boolean
)

@Serializable
data class Program(
    val startEpochDay: Long,
    val baselineMinutes: Int,
    val targetMinutes: Int,
    val totalSteps: Int,
    val stepIndex: Int = 0,
    val stepStartEpochDay: Long,
    val calibrated: Boolean = true,
    val logs: List<StepLog> = emptyList(),
    val finished: Boolean = false
)

@Serializable
data class PendingChange(
    val id: String,
    val createdAt: Long,
    val applyAt: Long,
    val title: String,
    val appLimit: AppLimit? = null,
    val removePkg: String? = null,
    val webLimit: WebLimit? = null,
    val schedule: Schedule? = null,
    val removeScheduleId: String? = null,
    val totalBudgetEnforced: Boolean? = null,
    val stopProgram: Boolean = false,
    val addEssential: String? = null,
    val vpnOff: Boolean = false,
    val addExcluded: String? = null
)

@Serializable
data class DayRecord(
    val epochDay: Long,
    val totalMinutes: Int,
    val apps: Map<String, Int> = emptyMap(),
    val opens: Map<String, Int> = emptyMap(),
    /** Minutes par heure (24 valeurs) si disponible. */
    val hourly: List<Int> = emptyList(),
    /** Minutes web par catégorie (nom de WebCategory). */
    val web: Map<String, Int> = emptyMap(),
    val budget: Int? = null,
    /** Ouvertures comptées par le gardien (renoncements exclus) : plus justes que celles d'Android. */
    val guardOpens: Map<String, Int> = emptyMap(),
    val pauses: Map<String, Int> = emptyMap(),
    val renounced: Map<String, Int> = emptyMap(),
    val partial: Boolean = false,
    val precise: Boolean = true
)

@Serializable
data class CheckIn(
    val epochDay: Long,
    val mood: Int,
    val craving: Int,
    val note: String = ""
)

@Serializable
data class Settings(
    val onboardingDone: Boolean = false,
    val committedAt: Long = 0,
    /** Mode Béton actif tant que now < strictUntil. */
    val strictUntil: Long = 0,
    val essentials: List<String> = emptyList(),
    /** Apps utilitaires : jamais bloquées ET non comptées dans le temps d'écran (GPS, musique...). */
    val excluded: List<String> = emptyList(),
    val vpnWanted: Boolean = false,
    val totalBudgetEnforced: Boolean = true,
    val morningHour: Int = 8,
    val eveningHour: Int = 21,
    val lastMorningDay: Long = -1,
    val lastEveningDay: Long = -1
)

@Serializable
data class Today(
    val epochDay: Long = -1,
    val opens: Map<String, Int> = emptyMap(),
    val webMs: Map<String, Long> = emptyMap(),
    val hostsMs: Map<String, Long> = emptyMap(),
    val blocks: Int = 0,
    val renounced: Int = 0,
    val hiddenNotifs: Int = 0,
    /** Pauses d'intention affichées / renoncements, par app. */
    val pausesBy: Map<String, Int> = emptyMap(),
    val renouncedBy: Map<String, Int> = emptyMap()
)

@Serializable
data class AppState(
    val profile: Profile = Profile(),
    val limits: List<AppLimit> = emptyList(),
    val web: List<WebLimit> = emptyList(),
    val schedules: List<Schedule> = emptyList(),
    val program: Program? = null,
    val pending: List<PendingChange> = emptyList(),
    val history: List<DayRecord> = emptyList(),
    val checkins: List<CheckIn> = emptyList(),
    val badges: Map<String, Long> = emptyMap(),
    val settings: Settings = Settings(),
    val today: Today = Today(),
    val focusUntil: Long = 0,
    val totalRenounced: Int = 0,
    val totalPauses: Int = 0,
    /** Pass d'urgence utilisés, et pass en cours. */
    val passes: List<PassUse> = emptyList(),
    val passPkg: String? = null,
    val passUntil: Long = 0,
    val totalBlocks: Int = 0
)

@Serializable
data class PassUse(
    val at: Long,
    val epochDay: Long,
    val pkg: String,
    val label: String,
    val minutes: Int,
    val reason: String
)
