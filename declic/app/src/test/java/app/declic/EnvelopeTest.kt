package app.declic

import app.declic.data.Day
import app.declic.data.History
import app.declic.logic.Policy
import app.declic.logic.ProgramEngine
import app.declic.model.AppLimit
import app.declic.model.AppState
import app.declic.model.DayRecord
import app.declic.model.Settings
import app.declic.model.StepLog
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les enveloppes de la semaine et du mois : elles ne doivent jamais piéger quelqu'un qui respecte ses limites. */
class EnvelopeTest {

    private class Blocked(val day: Long, val what: String)

    /**
     * Rejoue [days] jours de programme. [wants] donne les minutes voulues un jour donné, selon la limite du jour.
     * L'usage s'arrête à la plus petite des limites, comme sur le téléphone.
     */
    private fun replay(l: AppLimit, start: Long, days: Int, recorded: Boolean, wants: (Long, Int) -> Int): Pair<List<Blocked>, List<Int>> {
        var hist = listOf<DayRecord>()
        val blocked = mutableListOf<Blocked>()
        val used = mutableListOf<Int>()
        for (d in start until start + days) {
            val step = ((d - start) / 7).toInt().coerceAtMost(5)
            val p = program(start, step).copy(logs = (0 until step).map { StepLog(it, start + it * 7, start + it * 7 + 7, 0, 7, 7, true) })
            val s = AppState(program = p, limits = listOf(l), history = hist, settings = Settings(committedAt = Day.start(start) + 1_000))
            val daily = l.currentDaily(ProgramEngine.factor(p))!!
            val want = wants(d, daily).coerceAtMost(daily) * 60_000L
            val w = Policy.weekEnvelope(s, l, d, 0)?.let { it.limitMs - it.usedMs } ?: Long.MAX_VALUE
            val m = Policy.monthEnvelope(s, l, d, 0)?.let { it.limitMs - it.usedMs } ?: Long.MAX_VALUE
            val got = minOf(want, w, m).coerceAtLeast(0)
            if (got < want) blocked += Blocked(d, "${Day.long(d)} : voulu ${want / 60_000}, autorisé ${got / 60_000}, semaine $w, mois $m")
            used += (got / 60_000).toInt()
            hist = hist + DayRecord(
                d, 60, apps = mapOf(l.pkg to (got / 60_000).toInt()), budget = ProgramEngine.budget(p),
                limits = if (recorded) Policy.dailyLimits(s) else null
            )
        }
        return blocked to used
    }

    @Test
    fun `limite du jour respectee et un jour leger par semaine, jamais bloque`() {
        val rnd = Random(7)
        for (offset in 0 until 40) for (recorded in listOf(true, false)) {
            val start = day(2026, 11, 20) + offset
            val restDay = HashMap<Long, Int>() // un jour léger au hasard dans chaque semaine
            val (blocked, _) = replay(tiktok(), start, 90, recorded) { d, daily ->
                if (Day.dayOfWeek(d) == restDay.getOrPut(Day.weekStart(d)) { rnd.nextInt(1, 8) }) 0 else daily
            }
            assertTrue("début ${Day.long(start)} : " + blocked.joinToString { it.what }, blocked.isEmpty())
        }
    }

    @Test
    fun `sans jour leger, c'est la semaine qui le reclame`() {
        val monday = day(2026, 11, 30)
        val (blocked, used) = replay(tiktok(20, 20), monday, 28, true) { _, daily -> daily }
        assertEquals(4, blocked.size)
        assertTrue(blocked.all { Day.dayOfWeek(it.day) == 7 })
        assertEquals(24 * 20, used.sum())
    }

    @Test
    fun `la semaine de l'engagement n'impose pas de jour leger`() {
        val (blocked, _) = replay(tiktok(), day(2026, 11, 26), 4, true) { _, daily -> daily }
        assertTrue(blocked.isEmpty())
    }

    @Test
    fun `les depassements sous pass finissent par compter dans le mois`() {
        val l = tiktok(20, 20)
        val today = day(2026, 12, 28)
        // Trois semaines à 160 min au lieu de 120.
        val hist = (day(2026, 12, 1) until today).map { DayRecord(it, 60, apps = mapOf(l.pkg to 27), limits = mapOf(l.pkg to 20)) }
        val e = Policy.monthEnvelope(AppState(limits = listOf(l), history = hist), l, today, 0)!!
        assertTrue(e.usedMs >= e.limitMs)
    }

    @Test
    fun `ce qui precede la limite ne pese pas sur l'enveloppe`() {
        val l = tiktok(20, 20)
        val wed = day(2026, 12, 9)
        // Lundi et mardi, pas encore de limite et 3 h de TikTok. Mercredi, 50 min avant de poser une limite de 20.
        val hist = listOf(
            DayRecord(wed - 2, 200, apps = mapOf(l.pkg to 180), limits = emptyMap()),
            DayRecord(wed - 1, 200, apps = mapOf(l.pkg to 180), limits = emptyMap()),
            DayRecord(wed, 50, apps = mapOf(l.pkg to 50), limits = mapOf(l.pkg to 20))
        )
        val e = Policy.weekEnvelope(AppState(limits = listOf(l), history = hist), l, wed + 1, 0)!!
        assertEquals(20 * 60_000L, e.usedMs)
        assertEquals(5 * 20 * 60_000L, e.limitMs) // mercredi à dimanche
        assertTrue(e.prorated)
    }

    @Test
    fun `durcir en cours de journee garde la limite la plus large, changer de palier non`() {
        val a = DayRecord(1, 60, budget = 100, limits = mapOf("a" to 60))
        assertEquals(60, History.merge(a, DayRecord(1, 60, budget = 100, limits = mapOf("a" to 20))).limits!!["a"])
        assertEquals(20, History.merge(a, DayRecord(1, 60, budget = 90, limits = mapOf("a" to 20))).limits!!["a"])
    }

    @Test
    fun `une enveloppe seule reste possible`() {
        val monthly = tiktok(20, 20, weekly = null)
        val e = Policy.monthEnvelope(AppState(limits = listOf(monthly)), monthly, day(2026, 11, 5), 0)!!
        assertEquals(25 * 20 * 60_000L, e.limitMs)
        assertEquals(null, Policy.weekEnvelope(AppState(limits = listOf(monthly)), monthly, day(2026, 11, 5), 0))
    }
}
