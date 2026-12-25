package app.declic.logic

import app.declic.data.DomainCatalog
import app.declic.model.WebCategory

/**
 * Ce qu'on déduit de la barre d'adresse d'un navigateur. Règles pures, sans Android, donc testées :
 * c'est ici que se jouaient les faux écrans de blocage.
 */
object AddressBar {

    /** Barre lue à l'écran : domaine affiché, si tu es en train de la modifier, et si elle est visible. */
    data class Bar(val host: String?, val editing: Boolean, val found: Boolean)

    enum class Move { KEEP, LEFT, SITE }

    /**
     * KEEP : rien de sûr (barre cachée par le défilement, ou frappe en cours), on reste sur le site connu.
     * LEFT : la barre est là mais ne montre plus de site (nouvel onglet, recherche) : tu l'as quitté.
     */
    fun move(bar: Bar): Move = when {
        !bar.found || bar.editing -> Move.KEEP
        bar.host != null -> Move.SITE
        else -> Move.LEFT
    }

    enum class Cut { SHOW, RETRY, IGNORE }

    /**
     * Le filtre a coupé un domaine de la catégorie [cat]. Faut-il afficher l'écran de blocage ?
     * Seulement si le site affiché est lui-même dans cette catégorie : les pubs et traceurs
     * intégrés aux pages (Facebook, TikTok, YouTube...) sont coupés en silence.
     */
    fun onCut(bar: Bar, lastHost: String?, cat: WebCategory, attempt: Int): Cut {
        // Pendant la frappe, le navigateur précharge déjà des adresses : ce n'est pas une visite.
        if (bar.editing) return if (attempt < 5) Cut.RETRY else Cut.IGNORE
        // Dernière adresse connue : utile seulement quand la barre est cachée.
        val shown = bar.host ?: if (bar.found) null else lastHost
        if (shown == null) return if (attempt == 0) Cut.RETRY else Cut.IGNORE
        return if (DomainCatalog.categoryOf(shown) == cat) Cut.SHOW else Cut.IGNORE
    }
}

/**
 * Sortie d'une page bloquée. Le navigateur se rouvre souvent pile sur cette page : sans quelques secondes
 * de tolérance, il serait recoupé avant d'avoir pu en charger une autre, et resterait inutilisable.
 */
class EscapeWindow(private val windowMs: Long = 8_000) {
    private var until = 0L

    fun open(now: Long) { until = now + windowMs }
    fun isOpen(now: Long): Boolean = now < until

    /** Faut-il bloquer le site affiché ? Arriver sur un site permis referme aussitôt la tolérance. */
    fun shouldBlock(siteBlocked: Boolean, now: Long): Boolean {
        if (!siteBlocked) { until = 0L; return false }
        return !isOpen(now)
    }
}

/**
 * Distingue une nouvelle ouverture d'un simple aller-retour. Revenir dans une app moins de 30 s après
 * l'avoir quittée, sans passer par l'accueil ni par un écran Déclic, c'est la même visite.
 */
class VisitTracker(private val windowMs: Long = 30_000) {
    private val lastLeft = HashMap<String, Long>()
    private var homeAt = 0L

    fun left(pkg: String, now: Long) { lastLeft[pkg] = now }
    fun home(now: Long) { homeAt = now }

    fun isSameVisit(pkg: String, now: Long): Boolean {
        val left = lastLeft[pkg] ?: return false
        return now - left < windowMs && homeAt < left
    }
}
