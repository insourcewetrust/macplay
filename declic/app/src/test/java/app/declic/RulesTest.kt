package app.declic

import app.declic.data.Day
import app.declic.data.Store
import app.declic.logic.EditResult
import app.declic.logic.Policy
import app.declic.logic.ProgramEngine
import app.declic.logic.Verdict
import app.declic.model.AppCategory
import app.declic.model.AppState
import app.declic.model.PendingChange
import app.declic.model.Schedule
import app.declic.model.Settings
import app.declic.model.WebCategory
import app.declic.model.WebLimit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RulesTest {
    private val now = System.currentTimeMillis()

    @Before
    fun setup() = fakeCategories()

    // ---------------- Mode Béton

    private fun strict(days: Int = 7) = AppState(settings = Settings(onboardingDone = true, strictUntil = now + days * DAY))

    @Test
    fun `en Mode Beton, rien ne peut etre exclu ni rendu essentiel`() {
        for (pkg in listOf(CHROME, WHATSAPP, GPS, TIKTOK)) {
            load(strict())
            assertTrue(pkg, Policy.submitExclude(pkg, pkg) is EditResult.Refused)
            assertTrue(pkg, Policy.submitAddEssential(pkg, pkg) is EditResult.Refused)
            assertTrue(Store.value.settings.excluded.isEmpty() && Store.value.settings.essentials.isEmpty())
        }
    }

    @Test
    fun `hors Mode Beton, messagerie et GPS sont immediats, navigateur et reseau social attendent`() {
        for ((pkg, immediate) in listOf(WHATSAPP to true, GPS to true, CHROME to false, TIKTOK to false)) {
            load(AppState())
            assertEquals(pkg, immediate, Policy.submitExclude(pkg, pkg) is EditResult.Applied)
            assertEquals(pkg, immediate, pkg in Store.value.settings.excluded)
            load(AppState())
            assertEquals(pkg, immediate, Policy.submitAddEssential(pkg, pkg) is EditResult.Applied)
        }
    }

    @Test
    fun `liberer une messagerie limitee retire aussi sa limite`() {
        load(AppState(limits = listOf(tiktok().copy(pkg = WHATSAPP))))
        Policy.submitExclude(WHATSAPP, "WhatsApp")
        assertTrue(Store.value.limits.isEmpty())
    }

    @Test
    fun `une demande faite avant le Mode Beton attend sa fin`() {
        val asked = PendingChange("1", now - DAY, now + DAY, "Retirer", removePkg = TIKTOK)
        val chat = PendingChange("2", now - DAY, now + DAY, "Exclure", addExcluded = WHATSAPP)
        val s = strict(7).copy(limits = listOf(tiktok()), pending = listOf(asked, chat))
        val during = Policy.applyDue(s, now + 4 * DAY)
        assertEquals(1, during.limits.size)
        assertEquals(2, during.pending.size)
        assertEquals(s.settings.strictUntil, Policy.effectiveAt(s, asked))
        val after = Policy.applyDue(s, now + 8 * DAY)
        assertTrue(after.limits.isEmpty() && after.pending.isEmpty())
        assertEquals(listOf(WHATSAPP), after.settings.excluded)
    }

    @Test
    fun `durcir reste possible en Mode Beton`() {
        load(strict().copy(limits = listOf(tiktok(25, 10))))
        assertTrue(Policy.submitAppLimit(tiktok(25, 5)) is EditResult.Applied)
        assertTrue(Policy.submitAppLimit(tiktok(25, 60)) is EditResult.Refused)
    }

    // ---------------- Arrêt du programme

    @Test
    fun `arreter le programme garde les limites la ou elles en sont`() {
        val p = program(Day.today())
        val app = tiktok(30, 15).copy(startOpens = 20, finalOpens = 5)
        val web = WebLimit(WebCategory.VIDEO, startDaily = 60, finalDaily = 10)
        val f = ProgramEngine.factor(p)
        val s = AppState(program = p, limits = listOf(app), web = listOf(web), pending = listOf(PendingChange("1", 0, now - 1, "Arrêt", stopProgram = true)))
        val after = Policy.applyDue(s, now)
        assertNull(after.program)
        val f2 = ProgramEngine.factor(after.program)
        assertEquals(app.currentDaily(f), after.limits[0].currentDaily(f2))
        assertEquals(app.currentOpens(f), after.limits[0].currentOpens(f2))
        assertEquals(web.current(f), after.web[0].current(f2))
        assertTrue(after.limits[0].currentDaily(f2)!! > 15)
    }

    // ---------------- Filtre web et apps gérées

    @Test
    fun `le filtre laisse passer les apps gerees, jamais les navigateurs`() {
        val s = AppState(
            limits = listOf(tiktok(), tiktok().copy(pkg = CHROME)),
            settings = Settings(excluded = listOf("music", CHROME), essentials = listOf(GPS)),
            passPkg = "ebay", passUntil = now + HOUR
        )
        val browser = { p: String -> p == CHROME }
        assertEquals(setOf(TIKTOK, "music", GPS, "ebay"), Policy.appsOutsideFilter(s, browser, now))
        assertFalse("ebay" in Policy.appsOutsideFilter(s, browser, now + 2 * HOUR))
    }

    // ---------------- Limites et plages

    private fun eval(s: AppState, ms: Long, opens: Int = 1, at: Long = now) =
        Policy.evaluateApp(s, TIKTOK, AppCategory.SOCIAL, ms, ms, opens, false, at)

    @Test
    fun `temps et ouvertures bloquent pile a la limite`() {
        val s = AppState(limits = listOf(tiktok(20, 20, null, null).copy(finalOpens = 5)))
        assertTrue(eval(s, 19 * 60_000L) is Verdict.Limited)
        assertTrue(eval(s, 20 * 60_000L) is Verdict.Block)
        assertTrue(eval(s, 0, opens = 5) is Verdict.Limited)
        assertTrue(eval(s, 0, opens = 6) is Verdict.Block)
    }

    @Test
    fun `un pass rouvre l'app pour sa duree seulement`() {
        val s = AppState(limits = listOf(tiktok(0, 0)), passPkg = TIKTOK, passUntil = now + HOUR)
        assertTrue(eval(s, HOUR) is Verdict.Limited)
        assertTrue(eval(s, HOUR, at = now + 2 * HOUR) is Verdict.Block)
    }

    @Test
    fun `deux plages qui se suivent annoncent la vraie fin`() {
        val night = Schedule("a", "Coucher", "", 23 * 60, 8 * 60)
        val wake = Schedule("b", "Réveil serein", "", 8 * 60, 8 * 60 + 45)
        val s = AppState(schedules = listOf(night, wake))
        val monday = Day.start(day(2026, 12, 7))
        for (at in listOf(monday + 23 * HOUR + HOUR / 2, monday + 2 * HOUR)) {
            assertEquals(8 * 60 + 45, Policy.activeSchedule(s, at)!!.end)
        }
        assertEquals("Réveil serein", Policy.activeSchedule(s, monday + 8 * HOUR + 60_000)!!.name)
        assertNull(Policy.activeSchedule(s, monday + 9 * HOUR))
    }

    // ---------------- Horaires : durcir est immédiat, assouplir attend

    @Test
    fun `un horaire plus long s'applique de suite, plus court ou decale il attend`() {
        val old = Schedule("n", "Coucher", "🌙", 22 * 60 + 30, 7 * 60)
        assertTrue("début avancé", Policy.isStricter(old.copy(start = 21 * 60), old))
        assertTrue("fin reculée", Policy.isStricter(old.copy(end = 8 * 60), old))
        assertTrue("renommé", Policy.isStricter(old.copy(name = "Nuit"), old))
        assertFalse("début retardé", Policy.isStricter(old.copy(start = 23 * 60), old))
        assertFalse("décalé", Policy.isStricter(old.copy(start = 21 * 60, end = 5 * 60), old))
        assertFalse("un jour de moins", Policy.isStricter(old.copy(days = listOf(1, 2, 3, 4, 5, 6)), old))
        assertFalse("désactivé", Policy.isStricter(old.copy(enabled = false), old))
        assertTrue("déjà désactivé", Policy.isStricter(old.copy(start = 23 * 60), old.copy(enabled = false)))
        assertTrue("nouveau", Policy.isStricter(old, null))
    }
}
