package app.declic

import app.declic.data.DomainCatalog
import app.declic.logic.AddressBar
import app.declic.logic.AddressBar.Bar
import app.declic.logic.AddressBar.Cut
import app.declic.logic.AddressBar.Move
import app.declic.logic.EscapeWindow
import app.declic.logic.VisitTracker
import app.declic.model.WebCategory.RESEAUX_SOCIAUX
import app.declic.model.WebCategory.VIDEO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Les faux écrans de blocage déjà rencontrés, chacun rejoué ici pour qu'aucun ne revienne. */
class BrowserTest {
    private fun bar(text: String?, editing: Boolean = false) = Bar(DomainCatalog.hostFromUrlBar(text), editing, true)
    private val hidden = Bar(null, false, false)

    @Test
    fun `article France 3 avec un traceur Facebook`() {
        assertEquals(Cut.IGNORE, AddressBar.onCut(bar("france3-regions.franceinfo.fr"), null, RESEAUX_SOCIAUX, 0))
        assertEquals(Cut.IGNORE, AddressBar.onCut(hidden, "france3-regions.franceinfo.fr", RESEAUX_SOCIAUX, 0))
    }

    @Test
    fun `barre cachee et aucun site connu, jamais d'ecran`() {
        assertEquals(Cut.RETRY, AddressBar.onCut(hidden, null, VIDEO, 0))
        assertEquals(Cut.IGNORE, AddressBar.onCut(hidden, null, VIDEO, 1))
    }

    @Test
    fun `facebook vraiment ouvert`() {
        assertEquals(Cut.SHOW, AddressBar.onCut(bar("https://m.facebook.com/home"), null, RESEAUX_SOCIAUX, 0))
        assertEquals(Cut.SHOW, AddressBar.onCut(hidden, "facebook.com", RESEAUX_SOCIAUX, 0))
    }

    @Test
    fun `taper x point com n'est pas encore y aller`() {
        val typing = bar("x.com", editing = true)
        assertEquals(Move.KEEP, AddressBar.move(typing))
        assertEquals(Cut.RETRY, AddressBar.onCut(typing, null, RESEAUX_SOCIAUX, 0))
        assertEquals(Cut.IGNORE, AddressBar.onCut(typing, null, RESEAUX_SOCIAUX, 5))
    }

    @Test
    fun `nouvel onglet, le site precedent est quitte`() {
        for (text in listOf("Rechercher ou saisir une URL", "", null, "chaussures")) {
            assertEquals(Move.LEFT, AddressBar.move(bar(text)))
            assertEquals(Cut.IGNORE, AddressBar.onCut(bar(text), "youtube.com", VIDEO, 1))
        }
    }

    @Test
    fun `barre cachee pendant le defilement, on reste sur le site`() {
        assertEquals(Move.KEEP, AddressBar.move(hidden))
        assertEquals(Move.SITE, AddressBar.move(bar("lemonde.fr/article")))
    }

    @Test
    fun `navigateur rouvert sur une page bloquee, on peut en sortir`() {
        assertEquals(null, DomainCatalog.categoryOf("google.com")) // la page neutre n'est jamais bloquée
        val e = EscapeWindow()
        assertTrue(e.shouldBlock(true, 1_000))
        e.open(2_000)
        assertFalse(e.shouldBlock(true, 3_000)) // l'ancienne page est encore là une seconde
        assertFalse(e.shouldBlock(false, 4_000)) // arrivé sur la page neutre
        assertTrue(e.shouldBlock(true, 5_000)) // revenir au site bloqué est coupé tout de suite
        e.open(6_000)
        assertTrue(e.shouldBlock(true, 14_500)) // rester sur la page ne marche pas non plus
    }

    @Test
    fun `aller-retour rapide, meme visite`() {
        val v = VisitTracker()
        assertFalse(v.isSameVisit("yt", 1_000))
        v.left("yt", 1_000)
        assertTrue(v.isSameVisit("yt", 20_000))
        assertFalse(v.isSameVisit("yt", 32_000))
    }

    @Test
    fun `passer par l'accueil, nouvelle ouverture`() {
        val v = VisitTracker()
        v.left("yt", 1_000); v.home(1_000)
        assertFalse(v.isSameVisit("yt", 3_000))
        v.left("yt", 5_000)
        assertTrue(v.isSameVisit("yt", 6_000))
        // Partage vers une autre app, puis accueil, puis retour.
        v.left("mail", 7_000); v.home(7_000)
        assertFalse(v.isSameVisit("yt", 8_000))
    }
}
