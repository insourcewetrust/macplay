package app.declic

import app.declic.data.DayUsage
import app.declic.data.Exclusions
import app.declic.data.History
import app.declic.data.Store
import app.declic.logic.DayFacts
import app.declic.logic.ProgramEngine
import app.declic.logic.Stats
import app.declic.model.AppState
import app.declic.model.DayRecord
import app.declic.model.Profile
import app.declic.model.Settings
import app.declic.model.Today
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les chiffres affichés : ouvertures, passage de minuit, temps regagné. */
class FiguresTest {
    private val d0 = day(2026, 12, 7)
    private val nothing = DayUsage(0, emptyMap(), emptyMap(), LongArray(24), false)

    @Test
    fun `renoncer n'est pas ouvrir`() {
        val s = AppState(settings = Settings(excluded = listOf(GPS)))
        val r = DayRecord(d0, 60, opens = mapOf(TIKTOK to 9, GPS to 4, "a" to 7), guardOpens = mapOf("a" to 5), renounced = mapOf(TIKTOK to 9))
        assertEquals(0, Stats.opens(s, r, TIKTOK))
        assertEquals(5, Stats.opens(s, r, "a"))
        assertEquals(4, Stats.opens(s, r, GPS)) // exclue : le gardien ne la suit pas
        assertEquals(9, Stats.opens(s, r.copy(guardOpens = emptyMap()), TIKTOK)) // pas de gardien ce jour-là
    }

    @Test
    fun `a minuit les compteurs de la veille sont archives`() {
        val t = Today(d0, opens = mapOf("a" to 12), webMs = mapOf("VIDEO" to 1_800_000L), pausesBy = mapOf("a" to 5), renouncedBy = mapOf("a" to 2))
        val old = DayRecord(d0, 50, apps = mapOf("a" to 50), guardOpens = mapOf("a" to 9), partial = true, budget = 100)
        val s = Store.archive(AppState(today = t, history = listOf(old)), d0 + 1)
        val r = s.history.single()
        assertEquals(12, r.guardOpens["a"])
        assertEquals(30, r.web["VIDEO"])
        assertEquals(5, r.pauses["a"])
        assertEquals(2, r.renounced["a"])
        assertEquals(50, r.totalMinutes)
        assertEquals(Today(d0 + 1), s.today)
    }

    @Test
    fun `sans enregistrement de la veille, minuit en cree un incomplet`() {
        val s = Store.archive(AppState(today = Today(d0, opens = mapOf("a" to 3))), d0 + 1)
        assertTrue(s.history.single().partial)
        assertTrue(Store.archive(AppState(today = Today(d0)), d0 + 1).history.isEmpty())
    }

    @Test
    fun `une journee sans mesure n'est pas une reussite a zero minute`() {
        val stub = DayRecord(d0, 0, guardOpens = mapOf("a" to 3), partial = true)
        assertNull(History.finish(d0, nothing, stub) { emptyMap() })
        val rec = History.finish(d0, nothing, stub) { mapOf("a" to HOUR) }!!
        assertEquals(60, rec.totalMinutes)
        assertFalse(rec.partial)
        assertEquals(3, History.merge(stub, rec).guardOpens["a"])
        assertFalse(History.finish(d0, nothing, stub.copy(totalMinutes = 40)) { emptyMap() }!!.partial)
    }

    private fun chatty(): AppState {
        val hist = (1..14).map { DayRecord(d0 - it, 140, apps = mapOf(WHATSAPP to 40, "a" to 100)) } +
            (0..9).map { DayRecord(d0 + it, 140, apps = mapOf(WHATSAPP to 40, "a" to 100), budget = 130) }
        return AppState(profile = Profile(targetMinutes = 90), program = program(d0, step = 1, base = 140), history = hist.sortedBy { it.epochDay })
    }

    @Test
    fun `exclure WhatsApp apres coup ne fait pas regagner de temps`() {
        val s = chatty()
        val after = Exclusions.recount(s.copy(settings = s.settings.copy(excluded = listOf(WHATSAPP))))
        assertEquals(100, after.program!!.baselineMinutes)
        assertEquals(90, after.program!!.targetMinutes)
        assertEquals(ProgramEngine.reclaimedMinutes(s), ProgramEngine.reclaimedMinutes(after))
        assertTrue(ProgramEngine.budget(after.program!!) <= 100)
        assertTrue(after.history.filter { it.epochDay >= d0 }.all { it.budget!! <= 100 })
        // Refaire le calcul ne change plus rien, et recompter WhatsApp revient au point de départ.
        assertEquals(after, Exclusions.recount(after))
        val back = Exclusions.recount(after.copy(settings = s.settings))
        assertEquals(140, back.program!!.baselineMinutes)
    }

    @Test
    fun `sans exclusion le point de depart ne bouge pas`() {
        val s = chatty()
        assertEquals(s, Exclusions.recount(s))
    }

    @Test
    fun `point de depart observe apres l'engagement`() {
        val hist = (0..2).map { DayRecord(d0 + it, 120 + it, apps = mapOf(WHATSAPP to 20, "a" to 100 + it)) }
        val s = AppState(profile = Profile(targetMinutes = 60), program = program(d0).copy(calibrated = false), history = hist)
        val (cal, msg) = ProgramEngine.calibrate(s, d0 + 3)
        assertTrue(msg != null)
        assertEquals(121, cal.program!!.baselineMinutes)
        val later = cal.copy(
            history = cal.history + (3..12).map { DayRecord(d0 + it, 50, apps = mapOf("a" to 50)) },
            settings = Settings(excluded = listOf(WHATSAPP))
        )
        assertEquals(101, Exclusions.recount(later).program!!.baselineMinutes)
    }

    @Test
    fun `une journee passee se relit avec ses chiffres a elle`() {
        val r = DayRecord(
            d0, 60, apps = mapOf(TIKTOK to 40, "a" to 20, GPS to 30), opens = mapOf(TIKTOK to 9, GPS to 2), guardOpens = mapOf(TIKTOK to 6),
            budget = 50, limits = mapOf(TIKTOK to 25), pauses = mapOf(TIKTOK to 8), renounced = mapOf(TIKTOK to 2)
        )
        val s = AppState(history = listOf(r), settings = Settings(excluded = listOf(GPS)))
        val f = DayFacts.of(s, nothing, d0, d0 + 3)!!
        assertEquals(60, f.total)
        assertEquals(mapOf(TIKTOK to 40, "a" to 20), f.apps)
        assertEquals(30, f.excludedMin)
        assertEquals(6, f.opens[TIKTOK])
        assertEquals(50, f.budget)
        assertEquals(25, f.limits[TIKTOK])
        assertEquals(2, f.renounced)
        assertNull(DayFacts.of(s, nothing, d0 + 1, d0 + 3))
    }
}
