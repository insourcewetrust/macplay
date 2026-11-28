package app.declic.data

import android.content.pm.ApplicationInfo
import app.declic.model.AppCategory
import app.declic.model.WebCategory

/** Applications connues, pour catégoriser précisément les plus courantes. */
object KnownApps {
    private val map: Map<String, AppCategory> = buildMap {
        listOf(
            "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.instagram.android",
            "com.instagram.barcelona", "com.facebook.katana", "com.facebook.lite", "com.snapchat.android",
            "com.twitter.android", "com.reddit.frontpage", "com.pinterest", "com.linkedin.android",
            "com.tumblr", "com.discord", "com.bereal.ft", "xyz.blueskyweb.app", "com.vkontakte.android",
            "com.lemon8.android", "com.zhiliaoapp.musically.go", "com.ninegag.android.app"
        ).forEach { put(it, AppCategory.SOCIAL) }
        listOf(
            "com.google.android.youtube", "com.netflix.mediaclient",
            "com.disney.disneyplus", "com.amazon.avod.thirdpartyclient", "tv.twitch.android.app",
            "com.canal.android.canal", "fr.francetv.pluzz", "tv.molotov.app", "com.dailymotion.dailymotion",
            "com.crunchyroll.crunchyroid", "com.wbd.stream", "com.cbs.ca", "com.apple.atve.androidtv.appletv",
            "com.vimeo.android.videoapp", "com.google.android.youtube.tv", "app.revanced.android.youtube"
        ).forEach { put(it, AppCategory.VIDEO) }
        listOf(
            "com.supercell.clashofclans", "com.supercell.clashroyale", "com.supercell.brawlstars",
            "com.supercell.squad", "com.king.candycrushsaga", "com.king.candycrushsodasaga", "com.roblox.client",
            "com.mojang.minecraftpe", "com.activision.callofduty.shooter", "com.tencent.ig", "com.dts.freefireth",
            "com.miniclip.eightballpool", "com.innersloth.spacemafia", "com.mobile.legends",
            "com.playrix.homescapes", "com.playrix.gardenscapes", "com.ea.gp.fifamobile", "com.kiloo.subwaysurf",
            "com.chess", "com.moonactive.coinmaster", "com.scopely.monopolygo", "com.epicgames.fortnite",
            "com.riotgames.league.wildrift", "com.miHoYo.GenshinImpact", "com.HoYoverse.hkrpgoversea",
            "com.nianticlabs.pokemongo", "com.pubg.newstate", "com.garena.game.codm", "com.dreamgames.royalmatch"
        ).forEach { put(it, AppCategory.JEUX) }
        listOf(
            "com.winamax.android", "fr.winamax.android", "com.betclic.sport", "fr.betclic.sport",
            "com.unibet.android", "fr.unibet.sport", "fr.pmu.turf", "fr.pmu.sport", "fr.fdj.parionssport",
            "com.parionssport", "com.zebet.sport", "com.pokerstars.fr", "com.bwin.sports", "com.bet365.android",
            "com.stake.app", "fr.netbet.sport"
        ).forEach { put(it, AppCategory.PARIS) }
        listOf(
            "com.tinder", "com.bumble.app", "co.hinge.app", "com.ftw_and_co.happn", "com.badoo.mobile",
            "com.okcupid.okcupid", "com.meetic.android", "com.fruitz.fruitz", "com.grindrapp.android"
        ).forEach { put(it, AppCategory.RENCONTRES) }
        listOf(
            "com.amazon.mShop.android.shopping", "fr.vinted", "com.vinted", "com.ebay.mobile",
            "com.alibaba.aliexpresshd", "com.zzkko", "com.einnovation.temu", "fr.leboncoin", "com.cdiscount.android",
            "com.fnac.android", "de.zalando.mobile", "com.contextlogic.wish", "com.asos.app", "com.etsy.android",
            "com.vente.privee"
        ).forEach { put(it, AppCategory.SHOPPING) }
        listOf(
            "com.google.android.apps.magazines", "fr.lemonde.lemonde", "fr.lefigaro.lefigaro",
            "com.bfmtv.bfmtv", "com.twentyminutes.android", "fr.francetvinfo.android", "fr.liberation.liberation",
            "com.ouestfrance.android", "fr.leparisien.android", "com.cnn.mobile.android.phone", "bbc.mobile.news.ww",
            "com.nytimes.android", "fr.lequipe.android", "com.flipboard.app"
        ).forEach { put(it, AppCategory.ACTUS) }
        listOf(
            "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "com.facebook.orca",
            "org.thoughtcrime.securesms", "com.google.android.apps.messaging", "com.samsung.android.messaging",
            "com.viber.voip", "com.skype.raider", "com.microsoft.teams", "com.Slack"
        ).forEach { put(it, AppCategory.MESSAGERIE) }
        listOf(
            "com.android.chrome", "org.mozilla.firefox", "com.sec.android.app.sbrowser", "com.brave.browser",
            "com.microsoft.emmx", "com.opera.browser", "com.opera.mini.native", "com.duckduckgo.mobile.android",
            "com.vivaldi.browser", "com.kiwibrowser.browser", "org.mozilla.focus", "com.ecosia.android",
            "com.UCMobile.intl", "mark.via.gp"
        ).forEach { put(it, AppCategory.NAVIGATEUR) }
        listOf(
            "com.spotify.music", "deezer.android.app", "com.soundcloud.android", "com.amazon.mp3",
            "com.audible.application", "fm.castbox.audiobook.radio.podcast"
            , "com.google.android.apps.youtube.music", "com.apple.android.music", "com.qobuz.music",
            "com.google.android.apps.podcasts", "fr.radiofrance.app", "com.radio.fmradio", "tunein.player",
            "com.shazam.android", "com.sec.android.app.music", "com.miui.player"
        ).forEach { put(it, AppCategory.MUSIQUE) }
        listOf(
            "com.google.android.apps.maps", "com.waze", "com.citymapper.app.release", "com.here.app.maps",
            "com.sygic.aura", "com.tranzmate", "com.fabernovel.ratp", "com.vsct.vsc.mobile.horaireetresa.android",
            "com.ubercab", "com.bolt.android", "com.heetch", "com.google.android.apps.mapslite", "net.osmand",
            "com.mappy.app", "com.coyotesystems.android", "fr.cityway.android_v2", "com.trainline.app",
            "com.blablacar.android", "me.lyft.android", "org.mapsforge", "com.lime.android", "co.bird.android"
        ).forEach { put(it, AppCategory.NAVIGATION) }
    }

    fun categoryOf(pkg: String, info: ApplicationInfo?): AppCategory {
        map[pkg]?.let { return it }
        if (info != null) {
            when (info.category) {
                ApplicationInfo.CATEGORY_GAME -> return AppCategory.JEUX
                ApplicationInfo.CATEGORY_VIDEO -> return AppCategory.VIDEO
                ApplicationInfo.CATEGORY_SOCIAL -> return AppCategory.SOCIAL
                ApplicationInfo.CATEGORY_NEWS -> return AppCategory.ACTUS
                ApplicationInfo.CATEGORY_AUDIO -> return AppCategory.MUSIQUE
                ApplicationInfo.CATEGORY_MAPS -> return AppCategory.NAVIGATION
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> return AppCategory.PRODUCTIVITE
            }
            @Suppress("DEPRECATION")
            if (info.flags and ApplicationInfo.FLAG_IS_GAME != 0) return AppCategory.JEUX
        }
        return AppCategory.AUTRE
    }
}

/** Groupes de sites web par catégorie. La correspondance se fait par suffixe de domaine. */
object DomainCatalog {
    val domains: Map<WebCategory, List<String>> = mapOf(
        WebCategory.JEUX_VIDEO to listOf(
            "steampowered.com", "steamcommunity.com", "twitch.tv", "jeuxvideo.com", "ign.com", "gamekult.com",
            "poki.com", "crazygames.com", "miniclip.com", "roblox.com", "epicgames.com", "kongregate.com",
            "y8.com", "itch.io", "armorgames.com", "friv.com", "coolmathgames.com", "gamespot.com", "polygon.com",
            "kotaku.com", "millenium.org", "gameblog.fr", "jeux.fr", "jeu.fr", "agar.io", "slither.io",
            "krunker.io", "chess.com", "lichess.org", "battle.net", "gog.com", "nexusmods.com", "speedrun.com",
            "pcgamer.com", "jvc.com", "geoguessr.com", "addictinggames.com", "gamejolt.com"
        ),
        WebCategory.RESEAUX_SOCIAUX to listOf(
            "facebook.com", "fb.com", "instagram.com", "tiktok.com", "twitter.com", "x.com", "reddit.com",
            "snapchat.com", "pinterest.com", "pinterest.fr", "linkedin.com", "threads.net", "tumblr.com",
            "bsky.app", "mastodon.social", "discord.com", "9gag.com", "vk.com", "bereal.com", "quora.com"
        ),
        WebCategory.VIDEO to listOf(
            "youtube.com", "youtu.be", "netflix.com", "primevideo.com", "disneyplus.com", "dailymotion.com",
            "vimeo.com", "crunchyroll.com", "canalplus.com", "molotov.tv", "france.tv", "max.com",
            "paramountplus.com", "tf1.fr", "tf1plus.fr", "6play.fr", "m6plus.fr", "arte.tv", "kick.com",
            "rumble.com", "adn.fr", "tv.apple.com"
        ),
        WebCategory.ADULTE to listOf(
            "pornhub.com", "xvideos.com", "xnxx.com", "xhamster.com", "redtube.com", "youporn.com", "onlyfans.com",
            "chaturbate.com", "stripchat.com", "spankbang.com", "tube8.com", "brazzers.com", "eporner.com",
            "beeg.com", "porntrex.com", "txxx.com", "hqporner.com", "cam4.com", "bongacams.com", "livejasmin.com",
            "jacquieetmicheltv.net", "dorcelvision.com", "fansly.com", "rule34.xxx", "nhentai.net", "hentaihaven.xxx"
        ),
        WebCategory.PARIS to listOf(
            "winamax.fr", "betclic.fr", "unibet.fr", "pmu.fr", "parionssport.fdj.fr", "fdj.fr", "zebet.fr",
            "pokerstars.fr", "bwin.fr", "stake.com", "bet365.com", "partypoker.fr", "netbet.fr", "vbet.fr",
            "pokerstars.com", "betway.com", "williamhill.com", "1xbet.com", "casino.com", "roobet.com"
        ),
        WebCategory.SHOPPING to listOf(
            "amazon.fr", "amazon.com", "vinted.fr", "vinted.com", "leboncoin.fr", "aliexpress.com", "shein.com",
            "temu.com", "cdiscount.com", "fnac.com", "zalando.fr", "ebay.fr", "ebay.com", "wish.com", "asos.com",
            "etsy.com", "veepee.fr", "darty.com", "boulanger.com", "rakuten.fr", "showroomprive.com"
        ),
        WebCategory.ACTUS to listOf(
            "lemonde.fr", "lefigaro.fr", "bfmtv.com", "20minutes.fr", "francetvinfo.fr", "liberation.fr",
            "ouest-france.fr", "leparisien.fr", "cnews.fr", "huffingtonpost.fr", "news.google.com", "cnn.com",
            "bbc.com", "bbc.co.uk", "nytimes.com", "lequipe.fr", "lexpress.fr", "lepoint.fr", "nouvelobs.com",
            "mediapart.fr", "rmc.bfmtv.com", "actu.fr", "theguardian.com", "foxnews.com"
        ),
        WebCategory.RENCONTRES to listOf(
            "tinder.com", "meetic.fr", "bumble.com", "hinge.co", "happn.com", "badoo.com", "okcupid.com",
            "fruitz.io", "adopteunmec.com", "grindr.com", "match.com", "elitesingles.fr"
        )
    )

    private val index: List<Pair<String, WebCategory>> =
        domains.flatMap { (cat, list) -> list.map { it to cat } }.sortedByDescending { it.first.length }

    fun categoryOf(host: String?): WebCategory? {
        if (host.isNullOrBlank()) return null
        val h = host.lowercase().trimEnd('.')
        for ((d, cat) in index) {
            if (h == d || h.endsWith(".$d")) return cat
        }
        return null
    }

    /** Extrait le domaine d'un texte de barre d'adresse ("https://m.youtube.com/watch?v=..." -> "m.youtube.com"). */
    fun hostFromUrlBar(text: String?): String? {
        if (text.isNullOrBlank()) return null
        var t = text.trim().lowercase()
        if (t.contains(' ')) return null
        t = t.substringAfter("://")
        t = t.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
        t = t.removePrefix("www.")
        if (!t.contains('.') || t.length < 4) return null
        return t
    }
}

/**
 * Apps "utilitaires" : on s'en sert écran allumé, mais ce n'est pas de la consommation d'écran
 * (suivre un GPS, lancer sa musique, téléphoner, prendre une photo...). Déclic les propose
 * à l'exclusion du temps d'écran.
 */
object Utilities {
    private val knownUtility = setOf(
        "com.google.android.dialer", "com.samsung.android.dialer", "com.android.dialer",
        "com.google.android.GoogleCamera", "com.sec.android.app.camera", "com.android.camera", "com.android.camera2",
        "com.google.android.deskclock", "com.sec.android.app.clockpackage", "com.android.deskclock",
        "com.google.android.calculator", "com.sec.android.app.popupcalculator", "com.android.calculator2",
        "com.google.android.calendar", "com.samsung.android.calendar",
        "com.google.android.apps.authenticator2", "com.azure.authenticator", "com.android.settings",
        "com.google.android.apps.walletnfcrel", "com.samsung.android.spay", "com.google.android.contacts",
        "com.samsung.android.app.contacts", "com.google.android.keep", "com.sec.android.app.myfiles",
        "com.google.android.apps.nbu.files", "com.android.vending", "com.google.android.apps.fitness",
        "com.sec.android.app.shealth", "com.google.android.apps.translate", "com.google.android.apps.docs.editors.docs"
    )

    fun isUtility(pkg: String, cat: AppCategory): Boolean =
        cat == AppCategory.NAVIGATION || cat == AppCategory.MUSIQUE || pkg in knownUtility

    fun reason(pkg: String, cat: AppCategory): String = when {
        cat == AppCategory.NAVIGATION -> "Te guider sur la route, ce n'est pas du temps d'écran."
        cat == AppCategory.MUSIQUE -> "Lancer ta musique ou un podcast prend quelques secondes, l'écran n'est pas le but."
        pkg.contains("dialer") -> "Les appels ne sont pas de la consommation d'écran."
        pkg.contains("camera", true) -> "Prendre une photo, c'est vivre le moment."
        pkg.contains("clock") || pkg.contains("calendar") || pkg.contains("calculator") -> "Un outil, pas un piège."
        else -> "App utilitaire."
    }
}
