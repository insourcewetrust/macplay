package app.declic.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.declic.data.Day
import app.declic.data.Exclusions
import app.declic.data.History
import app.declic.data.InstalledApp
import app.declic.data.Services
import app.declic.data.Store
import app.declic.data.Utilities
import app.declic.data.fmtClock
import app.declic.data.fmtMin
import app.declic.logic.Analyzer
import app.declic.logic.Plan
import app.declic.logic.ProgramEngine
import app.declic.logic.Recommender
import app.declic.logic.Report
import app.declic.model.AppCategory
import app.declic.model.Goal
import app.declic.model.Moment
import app.declic.model.Pace
import app.declic.model.Profile
import app.declic.model.Trigger
import app.declic.model.WebCategory
import app.declic.ui.components.AppIcon
import app.declic.ui.components.Bars
import app.declic.ui.components.Breathing
import app.declic.ui.components.Card
import app.declic.ui.components.Checkmark
import app.declic.ui.components.Group
import app.declic.ui.components.Gutter
import app.declic.ui.components.Hairline
import app.declic.ui.components.HoldButton
import app.declic.ui.components.IconTile
import app.declic.ui.components.ListRow
import app.declic.ui.components.Notice
import app.declic.ui.components.OptionRow
import app.declic.ui.components.Overline
import app.declic.ui.components.PrimaryButton
import app.declic.ui.components.ProgressLine
import app.declic.ui.components.ProtectionPanel
import app.declic.ui.components.SecondaryButton
import app.declic.ui.components.SelectChip
import app.declic.ui.components.StepChart
import app.declic.ui.components.Tags
import app.declic.ui.components.openUsageSettings
import app.declic.ui.components.permStatus
import app.declic.ui.components.rememberResumeTick
import app.declic.ui.theme.C
import app.declic.ui.theme.Ico
import app.declic.work.Maintenance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private enum class Page {
    WELCOME, NAME, GOALS, ESTIMATE, TARGET, SINKS, MOMENTS, TRIGGERS, SLEEP, PACE,
    USAGE, ANALYSIS, EXCLUDE, REVEAL, PLAN, PROTECT, COMMIT
}

private data class ExclCandidate(
    val pkg: String,
    val label: String,
    val category: AppCategory,
    val minutes: Int,
    val suggested: Boolean,
    val reason: String
)

private class OnbState {
    var page by mutableStateOf(Page.WELCOME)
    var forward by mutableStateOf(true)
    var profile by mutableStateOf(Profile(goals = emptyList()))
    var report by mutableStateOf<Report?>(null)
    var insights by mutableStateOf<List<String>>(emptyList())
    var plan by mutableStateOf<Plan?>(null)
    val limitSel = mutableStateMapOf<String, Boolean>()
    val webSel = mutableStateMapOf<WebCategory, Boolean>()
    val schedSel = mutableStateMapOf<String, Boolean>()
    var strictDays by mutableIntStateOf(0)
    var installed by mutableStateOf<List<InstalledApp>>(emptyList())
    var candidates by mutableStateOf<List<ExclCandidate>>(emptyList())
    val exclSel = mutableStateMapOf<String, Boolean>()

    fun next() {
        forward = true
        page = Page.entries[(page.ordinal + 1).coerceAtMost(Page.entries.size - 1)]
    }

    fun back() {
        forward = false
        var p = Page.entries[(page.ordinal - 1).coerceAtLeast(0)]
        if (p == Page.ANALYSIS) p = Page.USAGE
        page = p
    }
}

@Composable
fun OnboardingFlow() {
    val st = remember { OnbState() }
    BackHandler(enabled = st.page != Page.WELCOME) { st.back() }

    Column(Modifier.fillMaxSize().background(C.bg).statusBarsPadding().navigationBarsPadding()) {
        if (st.page != Page.WELCOME && st.page != Page.ANALYSIS) {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = Gutter, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).clickable { st.back() },
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour", tint = C.ink) }
                Spacer(Modifier.width(8.dp))
                ProgressLine(st.page.ordinal.toFloat() / (Page.entries.size - 1), Modifier.weight(1f), height = 4.dp, color = C.ink)
            }
        }
        AnimatedContent(
            targetState = st.page,
            transitionSpec = {
                val dir = if (st.forward) 1 else -1
                (slideInHorizontally(tween(320)) { it * dir / 4 } + fadeIn(tween(320))) togetherWith
                    (slideOutHorizontally(tween(220)) { -it * dir / 4 } + fadeOut(tween(180)))
            },
            modifier = Modifier.weight(1f),
            label = "onb"
        ) { page ->
            when (page) {
                Page.WELCOME -> Welcome(st)
                Page.NAME -> NamePage(st)
                Page.GOALS -> GoalsPage(st)
                Page.ESTIMATE -> EstimatePage(st)
                Page.TARGET -> TargetPage(st)
                Page.SINKS -> SinksPage(st)
                Page.MOMENTS -> MomentsPage(st)
                Page.TRIGGERS -> TriggersPage(st)
                Page.SLEEP -> SleepPage(st)
                Page.PACE -> PacePage(st)
                Page.USAGE -> UsagePage(st)
                Page.ANALYSIS -> AnalysisPage(st)
                Page.EXCLUDE -> ExcludePage(st)
                Page.REVEAL -> RevealPage(st)
                Page.PLAN -> PlanPage(st)
                Page.PROTECT -> ProtectPage(st)
                Page.COMMIT -> CommitPage(st)
            }
        }
    }
}

@Composable
private fun PageScaffold(
    title: String,
    subtitle: String? = null,
    overline: String? = null,
    button: String = "Continuer",
    enabled: Boolean = true,
    onNext: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Gutter)) {
            Spacer(Modifier.height(12.dp))
            if (overline != null) {
                Overline(overline)
                Spacer(Modifier.height(10.dp))
            }
            Text(title, style = MaterialTheme.typography.headlineMedium)
            if (subtitle != null) {
                Spacer(Modifier.height(10.dp))
                Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = C.inkSoft)
            }
            Spacer(Modifier.height(28.dp))
            content()
            Spacer(Modifier.height(24.dp))
        }
        Column(Modifier.padding(horizontal = Gutter, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton(button, enabled = enabled, onClick = onNext)
            if (secondaryLabel != null) SecondaryButton(secondaryLabel, onClick = onSecondary)
        }
    }
}

@Composable
private fun Options(content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

/** Marque Déclic : un anneau ouvert et un point. */
@Composable
fun LogoMark(size: androidx.compose.ui.unit.Dp = 56.dp) {
    val ink = C.ink
    val accent = C.accent
    Canvas(Modifier.size(size)) {
        val sw = this.size.width * 0.11f
        drawArc(ink, 120f, 300f, false, Offset(sw / 2, sw / 2), Size(this.size.width - sw, this.size.height - sw), style = Stroke(sw, cap = StrokeCap.Round))
        drawCircle(accent, this.size.width * 0.13f)
    }
}

// ---------------------------------------------------------------- Accueil et questions

@Composable
private fun Welcome(st: OnbState) {
    Column(Modifier.fillMaxSize().padding(horizontal = Gutter)) {
        Spacer(Modifier.height(36.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            LogoMark(34.dp)
            Spacer(Modifier.width(10.dp))
            Text("Déclic", style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.weight(1f))
        Text("Reprends ton temps. Un jour après l'autre.", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(16.dp))
        Text(
            "Un programme progressif pour passer moins de temps sur ton téléphone, avec des limites qui tiennent vraiment.",
            style = MaterialTheme.typography.bodyLarge, color = C.inkSoft
        )
        Spacer(Modifier.height(32.dp))
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Feature(Icons.Rounded.Insights, "Une analyse honnête de ton usage réel")
            Feature(Icons.Rounded.TrendingDown, "Une baisse par paliers, semaine après semaine")
            Feature(Icons.Rounded.Lock, "Pas de rallonge quand une limite est atteinte")
            Feature(Icons.Rounded.Public, "Des sites bloqués dans tous les navigateurs")
        }
        Spacer(Modifier.weight(1.3f))
        PrimaryButton("Commencer") { st.next() }
        Spacer(Modifier.height(12.dp))
        Text(
            "Aucun compte. Rien ne quitte ton téléphone.",
            style = MaterialTheme.typography.bodySmall, color = C.inkSoft,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Feature(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, C.ink, C.surfaceAlt, 34.dp)
        Spacer(Modifier.width(14.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun NamePage(st: OnbState) {
    PageScaffold("Comment veux-tu qu'on t'appelle ?", "Facultatif. Les questions suivantes prennent une minute et servent à construire un plan qui te ressemble.", onNext = { st.next() }) {
        OutlinedTextField(
            value = st.profile.firstName,
            onValueChange = { st.profile = st.profile.copy(firstName = it.take(24)) },
            placeholder = { Text("Ton prénom", color = C.inkFaint) },
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineSmall,
            shape = RoundedCornerShape(18.dp),
            colors = textFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun textFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = C.ink, unfocusedBorderColor = C.line,
    focusedContainerColor = C.surface, unfocusedContainerColor = C.surface,
    cursorColor = C.accent, focusedTextColor = C.ink, unfocusedTextColor = C.ink
)

@Composable
private fun GoalsPage(st: OnbState) {
    PageScaffold(
        "Qu'est-ce qui te ferait du bien ?", "Plusieurs choix possibles. Le premier devient ton objectif principal.",
        overline = "Tes objectifs", enabled = st.profile.goals.isNotEmpty(), onNext = { st.next() }
    ) {
        Options {
            Goal.entries.forEach { g ->
                val idx = st.profile.goals.indexOf(g)
                OptionRow(g.label, g.blurb, Ico.goal(g), selected = idx >= 0, badge = if (idx == 0) "Principal" else null) {
                    st.profile = st.profile.copy(goals = if (idx >= 0) st.profile.goals - g else st.profile.goals + g)
                }
            }
        }
    }
}

@Composable
private fun EstimatePage(st: OnbState) {
    PageScaffold(
        "Combien de temps passes-tu sur ton téléphone chaque jour ?", "Réponds au feeling, on comparera avec la réalité juste après.",
        overline = "Ton ressenti", onNext = { st.next() }
    ) {
        BigValue(fmtMin(st.profile.estimatedMinutes))
        Slider(
            value = st.profile.estimatedMinutes.toFloat(),
            onValueChange = { st.profile = st.profile.copy(estimatedMinutes = (it / 15).toInt() * 15) },
            valueRange = 30f..600f,
            colors = sliderColors()
        )
        Row(Modifier.fillMaxWidth()) {
            Text("30 min", style = MaterialTheme.typography.bodySmall, color = C.inkSoft, modifier = Modifier.weight(1f))
            Text("10 h", style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
        }
    }
}

@Composable
private fun TargetPage(st: OnbState) {
    LaunchedEffect(Unit) {
        if (st.profile.targetMinutes > st.profile.estimatedMinutes) {
            st.profile = st.profile.copy(targetMinutes = (st.profile.estimatedMinutes * 0.5).toInt().coerceAtLeast(30) / 15 * 15)
        }
    }
    PageScaffold(
        "Et ton objectif final ?", "Le temps d'écran par jour que tu veux atteindre à la fin du programme. On y va par paliers.",
        overline = "Ta destination", onNext = { st.next() }
    ) {
        BigValue(fmtMin(st.profile.targetMinutes))
        Slider(
            value = st.profile.targetMinutes.toFloat(),
            onValueChange = { st.profile = st.profile.copy(targetMinutes = (it / 15).toInt() * 15) },
            valueRange = 30f..360f,
            colors = sliderColors()
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(45, 60, 90, 120).forEach { m ->
                SelectChip(fmtMin(m), st.profile.targetMinutes == m) { st.profile = st.profile.copy(targetMinutes = m) }
            }
        }
        Spacer(Modifier.height(24.dp))
        Notice(
            "On compte le temps passé à consommer de l'écran : réseaux, vidéos, jeux, navigation, messages. Le GPS, la musique ou les appels ne compteront pas, tu les choisiras après l'analyse. Viser 1 h à 1 h 30 est ambitieux mais atteignable en quelques semaines.",
            title = "Bon à savoir", tone = C.accent, bg = C.accentSoft
        )
    }
}

@Composable
private fun SinksPage(st: OnbState) {
    val cats = listOf(
        AppCategory.SOCIAL, AppCategory.VIDEO, AppCategory.JEUX, AppCategory.ACTUS, AppCategory.SHOPPING,
        AppCategory.MESSAGERIE, AppCategory.RENCONTRES, AppCategory.ADULTE, AppCategory.PARIS
    )
    PageScaffold(
        "Où part ton temps, selon toi ?", "Sois honnête, personne d'autre ne verra tes réponses.",
        overline = "Tes pièges", enabled = st.profile.sinks.isNotEmpty(), onNext = { st.next() }
    ) {
        Options {
            cats.forEach { c ->
                val sel = c in st.profile.sinks
                OptionRow(c.label, icon = Ico.category(c), selected = sel) {
                    st.profile = st.profile.copy(sinks = if (sel) st.profile.sinks - c else st.profile.sinks + c)
                }
            }
        }
    }
}

@Composable
private fun MomentsPage(st: OnbState) {
    PageScaffold(
        "À quels moments ça déraille ?", "On protégera ces moments avec des plages sans écran.",
        overline = "Tes moments", onNext = { st.next() }
    ) {
        Options {
            Moment.entries.forEach { m ->
                val sel = m in st.profile.moments
                OptionRow(m.label, icon = Ico.moment(m), selected = sel) {
                    st.profile = st.profile.copy(moments = if (sel) st.profile.moments - m else st.profile.moments + m)
                }
            }
        }
    }
}

@Composable
private fun TriggersPage(st: OnbState) {
    PageScaffold(
        "Pourquoi tu prends ton téléphone ?", "Si c'est souvent par réflexe, on ajoutera une courte pause avant les apps piégeuses.",
        overline = "Tes déclencheurs", enabled = st.profile.triggers.isNotEmpty(), onNext = { st.next() }
    ) {
        Options {
            Trigger.entries.forEach { t ->
                val sel = t in st.profile.triggers
                OptionRow(t.label, icon = Ico.trigger(t), selected = sel) {
                    st.profile = st.profile.copy(triggers = if (sel) st.profile.triggers - t else st.profile.triggers + t)
                }
            }
        }
    }
}

@Composable
private fun SleepPage(st: OnbState) {
    PageScaffold("Ton rythme de sommeil", "Pour protéger la fin de soirée et le réveil.", overline = "Tes nuits", onNext = { st.next() }) {
        Group {
            TimeRow("Je me couche vers", st.profile.bedtime) { st.profile = st.profile.copy(bedtime = it) }
            Hairline()
            TimeRow("Je me lève vers", st.profile.wake) { st.profile = st.profile.copy(wake = it) }
        }
    }
}

/** Ligne de réglage d'heure, par pas de [step] minutes. */
@Composable
fun TimeRow(label: String, minute: Int, step: Int = 15, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        StepBtn(Icons.Rounded.Remove) { onChange((minute - step + 1440) % 1440) }
        Text(fmtClock(minute), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.width(78.dp), textAlign = TextAlign.Center)
        StepBtn(Icons.Rounded.Add) { onChange((minute + step) % 1440) }
    }
}

@Composable
private fun StepBtn(icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Box(Modifier.size(36.dp).clip(CircleShape).background(C.surfaceAlt).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = C.ink, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun PacePage(st: OnbState) {
    PageScaffold(
        "À quel rythme veux-tu avancer ?", "Plus c'est intense, plus vite tu arrives, et plus il faut attendre pour assouplir une règle.",
        overline = "Ton rythme", onNext = { st.next() }
    ) {
        Options {
            Pace.entries.forEach { p ->
                val delay = if (p.increaseDelayHours >= 48) "${p.increaseDelayHours / 24} jours" else "${p.increaseDelayHours} h"
                OptionRow(p.label, "${p.desc} Délai pour assouplir : $delay.", Ico.pace(p), selected = st.profile.pace == p, multi = false) {
                    st.profile = st.profile.copy(pace = p)
                }
            }
        }
    }
}

@Composable
private fun UsagePage(st: OnbState) {
    val ctx = LocalContext.current
    val tick = rememberResumeTick()
    val granted = remember(tick) { Services.usage.hasPermission() }
    PageScaffold(
        "Regardons la réalité en face", "Autorise Déclic à lire ton historique d'utilisation. Tout est analysé sur ton téléphone.",
        overline = "Analyse",
        button = if (granted) "Analyser mon usage" else "Autoriser l'accès",
        onNext = { if (granted) st.next() else openUsageSettings(ctx) },
        secondaryLabel = if (!granted) "Passer, observer 3 jours d'abord" else null,
        onSecondary = { st.next() }
    ) {
        if (granted) {
            Notice("Déclic peut analyser tes derniers jours. Android garde environ une semaine de détail.", title = "Accès accordé", tone = C.accent, bg = C.accentSoft)
        } else {
            Group {
                listOf(
                    "Touche « Autoriser l'accès »",
                    "Trouve Déclic dans la liste",
                    "Active l'accès aux données d'utilisation",
                    "Reviens ici"
                ).forEachIndexed { i, t ->
                    if (i > 0) Hairline(56.dp)
                    ListRow(t, leading = { StepNumber(i + 1) })
                }
            }
        }
    }
}

@Composable
private fun StepNumber(n: Int) {
    Box(Modifier.size(26.dp).clip(CircleShape).background(C.surfaceAlt), contentAlignment = Alignment.Center) {
        Text("$n", style = MaterialTheme.typography.labelMedium)
    }
}

// ---------------------------------------------------------------- Analyse

@Composable
private fun AnalysisPage(st: OnbState) {
    val steps = listOf("Lecture de ton historique", "Repérage des apps qui te captent", "Analyse de tes moments à risque", "Préparation de ton plan")
    var i by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        val start = System.currentTimeMillis()
        val repo = Services.usage
        val (raw, installed) = withContext(Dispatchers.IO) {
            runCatching { History.snapshot() }
            Analyzer.analyze(Store.value.history, repo, Day.today()) to repo.launchableApps()
        }
        while (System.currentTimeMillis() - start < 3_600) {
            delay(900)
            i = (i + 1).coerceAtMost(steps.size - 1)
        }
        st.installed = installed
        val used = raw.apps.associate { it.pkg to it.avgMinutes }
        st.candidates = installed.mapNotNull { a ->
            val m = used[a.pkg] ?: 0
            when {
                Utilities.isUtility(a.pkg, a.category) -> ExclCandidate(a.pkg, a.label, a.category, m, true, Utilities.reason(a.pkg, a.category))
                m > 0 && a.category == AppCategory.MESSAGERIE ->
                    ExclCandidate(a.pkg, a.label, a.category, m, AppCategory.MESSAGERIE !in st.profile.sinks, "Communiquer avec tes proches. Coche-la si pour toi ce n'est pas du temps d'écran.")
                m > 0 && (a.category == AppCategory.PRODUCTIVITE || a.category == AppCategory.AUTRE) ->
                    ExclCandidate(a.pkg, a.label, a.category, m, false, "Peu addictive. Outil ou temps d'écran, à toi de voir.")
                else -> null
            }
        }.sortedWith(compareByDescending<ExclCandidate> { it.suggested }.thenByDescending { it.minutes }.thenBy { it.label.lowercase() })
        st.exclSel.clear()
        val already = Store.value.settings.excluded.toSet()
        st.candidates.forEach { st.exclSel[it.pkg] = it.suggested || it.pkg in already }
        st.next()
    }
    Column(Modifier.fillMaxSize().padding(Gutter), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Breathing(size = 200.dp)
        Spacer(Modifier.height(40.dp))
        AnimatedContent(targetState = i, label = "step") { k ->
            Text(steps[k], style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(8.dp))
        Text("Quelques secondes", style = MaterialTheme.typography.bodyMedium, color = C.inkSoft)
    }
}

/** Applique les exclusions choisies puis calcule le rapport et le plan sur le vrai temps d'écran. */
private fun computePlan(st: OnbState) {
    val excluded = st.candidates.filter { st.exclSel[it.pkg] == true }.map { it.pkg }
    Exclusions.set(excluded)
    val ex = excluded.toSet()
    val repo = Services.usage
    val report = Analyzer.analyze(Store.value.history, repo, Day.today(), excluded = ex)
    val plan = Recommender.build(st.profile, report, st.installed, Day.today(), ex)
    st.report = report
    st.insights = Analyzer.insights(report, st.profile)
    st.plan = plan
    st.limitSel.clear(); st.webSel.clear(); st.schedSel.clear()
    plan.limits.forEach { st.limitSel[it.item.pkg] = it.selected }
    plan.web.forEach { st.webSel[it.item.category] = it.selected }
    plan.schedules.forEach { st.schedSel[it.item.id] = it.selected }
}

@Composable
private fun ExcludePage(st: OnbState) {
    val suggested = st.candidates.filter { it.suggested }
    val others = st.candidates.filter { !it.suggested }.take(12)
    val savedMin = st.candidates.filter { st.exclSel[it.pkg] == true }.sumOf { it.minutes }
    PageScaffold(
        "Ce qui ne compte pas", "Suivre un GPS, lancer ta musique, téléphoner : ce n'est pas consommer de l'écran. Ces apps ne seront ni comptées, ni bloquées.",
        overline = "Apps utilitaires", onNext = { computePlan(st); st.next() }
    ) {
        if (savedMin > 0) {
            Notice("${fmtMin(savedMin)} par jour retirées de ton temps d'écran.", tone = C.accent, bg = C.accentSoft)
            Spacer(Modifier.height(20.dp))
        }
        if (suggested.isNotEmpty()) {
            Group("Recommandées") {
                suggested.forEachIndexed { i, c ->
                    if (i > 0) Hairline(70.dp)
                    ExclRow(st, c)
                }
            }
        }
        if (others.isNotEmpty()) {
            Group("Autres apps peu addictives", footer = "Les réseaux, vidéos, jeux et navigateurs ne peuvent pas être exclus ici.") {
                others.forEachIndexed { i, c ->
                    if (i > 0) Hairline(70.dp)
                    ExclRow(st, c)
                }
            }
        }
        if (st.candidates.isEmpty()) {
            Text("Aucune app utilitaire repérée. Tu pourras en ajouter plus tard dans Limites.", color = C.inkSoft)
        }
    }
}

@Composable
private fun ExclRow(st: OnbState, c: ExclCandidate) {
    val sel = st.exclSel[c.pkg] == true
    ListRow(
        title = c.label,
        subtitle = c.reason,
        leading = { AppIcon(c.pkg, c.label, 40.dp) },
        trailingText = if (c.minutes > 0) "${fmtMin(c.minutes)}/j" else null,
        trailing = { Checkmark(sel, round = false) },
        onClick = { st.exclSel[c.pkg] = !sel }
    )
}

@Composable
private fun RevealPage(st: OnbState) {
    val r = st.report ?: Report.EMPTY
    var shown by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (shown < st.insights.size) { delay(500); shown++ } }
    PageScaffold(
        if (r.hasData) "Voilà ton vrai usage" else "On va apprendre à te connaître",
        if (r.hasData) "Sur tes ${r.days} derniers jours, hors apps utilitaires." else null,
        overline = "Ton miroir", button = "Voir mon plan", onNext = { st.next() }
    ) {
        if (r.hasData) {
            Card {
                Overline("Temps d'écran moyen")
                Spacer(Modifier.height(8.dp))
                Text(fmtMin(r.avgMinutes), style = MaterialTheme.typography.displayLarge)
                Text("par jour, soit environ ${r.yearlyDays} jours pleins par an", style = MaterialTheme.typography.bodyMedium, color = C.inkSoft)
                if (r.hourly.any { it > 0 }) {
                    Spacer(Modifier.height(20.dp))
                    Bars(r.hourly, List(24) { null }, (0 until 24).map { if (it % 6 == 0) "${it}h" else "" }, height = 72.dp, neutral = true)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        st.insights.forEachIndexed { idx, s ->
            AnimatedVisibility(visible = idx < shown, enter = fadeIn(tween(350)) + slideInVertically(tween(350)) { it / 3 }) {
                Column {
                    Row(Modifier.padding(vertical = 12.dp)) {
                        Text("${idx + 1}".padStart(2, '0'), style = MaterialTheme.typography.titleSmall, color = C.accent, modifier = Modifier.width(32.dp))
                        Text(s, style = MaterialTheme.typography.bodyLarge)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
                }
            }
        }
        if (r.apps.isNotEmpty()) {
            Spacer(Modifier.height(28.dp))
            val top = r.apps.take(6)
            val max = top.first().avgMinutes.coerceAtLeast(1)
            Group("Tes apps les plus prenantes") {
                top.forEachIndexed { i, a ->
                    if (i > 0) Hairline(70.dp)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(a.pkg, a.label, 40.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Row {
                                Text(a.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1)
                                Text(fmtMin(a.avgMinutes), style = MaterialTheme.typography.titleMedium)
                            }
                            Spacer(Modifier.height(8.dp))
                            ProgressLine(a.avgMinutes / max.toFloat(), color = if (a.category.risk >= 0.8) C.over else C.inkSoft)
                            if (a.avgOpens > 0) {
                                Spacer(Modifier.height(6.dp))
                                Text("${a.avgOpens} ouvertures par jour", style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Plan, protection, engagement

@Composable
private fun PlanPage(st: OnbState) {
    val plan = st.plan ?: return
    val p = plan.program
    val curve = remember(p) { ProgramEngine.curve(p) }
    PageScaffold(
        "Ton plan sur mesure", "Décoche ce qui ne te convient pas. Après ton engagement, durcir sera toujours possible, assouplir beaucoup moins.",
        overline = "Ton programme", button = "Valider ce plan", onNext = { st.next() }
    ) {
        Card {
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Overline("Aujourd'hui")
                    Text(fmtMin(p.baselineMinutes), style = MaterialTheme.typography.headlineMedium, color = C.inkSoft)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Overline("Dans ${p.totalSteps} semaines")
                    Text(fmtMin(p.targetMinutes), style = MaterialTheme.typography.headlineMedium, color = C.accent)
                }
            }
            Spacer(Modifier.height(20.dp))
            StepChart(curve, p.baselineMinutes, current = 0)
            Spacer(Modifier.height(16.dp))
            Text(
                "Une marche par semaine. Première semaine : ${fmtMin(curve.first())} par jour. Une semaine difficile ? On la consolide au lieu de forcer.",
                style = MaterialTheme.typography.bodyMedium, color = C.inkSoft
            )
            if (!p.calibrated) {
                Spacer(Modifier.height(12.dp))
                Notice("Ton point de départ sera recalibré automatiquement après 3 jours d'observation.")
            }
        }
        Spacer(Modifier.height(28.dp))

        if (plan.limits.isNotEmpty()) {
            Group("Apps à limiter") {
                plan.limits.forEachIndexed { i, s ->
                    val l = s.item
                    val sel = st.limitSel[l.pkg] ?: s.selected
                    if (i > 0) Hairline(70.dp)
                    Column(Modifier.fillMaxWidth().clickable { st.limitSel[l.pkg] = !sel }.padding(horizontal = 16.dp, vertical = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(l.pkg, l.label, 40.dp)
                            Spacer(Modifier.width(14.dp))
                            Text(l.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Checkmark(sel, round = false)
                        }
                        Spacer(Modifier.height(10.dp))
                        Tags(buildList {
                            if (l.finalDaily == 0) add("Bloquée") else l.finalDaily?.let { add("${fmtMin(it)} par jour") }
                            l.finalOpens?.let { add("$it ouvertures") }
                            if (l.weeklyDays != null && l.finalDaily != 0) add("Enveloppe hebdo")
                            if (l.intentionPause) add("Pause avant")
                        })
                        Spacer(Modifier.height(8.dp))
                        Text(l.reason, style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
                    }
                }
            }
        }

        if (plan.web.isNotEmpty()) {
            Group("Sites web, tous navigateurs") {
                plan.web.forEachIndexed { i, s ->
                    val w = s.item
                    val sel = st.webSel[w.category] ?: s.selected
                    if (i > 0) Hairline(66.dp)
                    ListRow(
                        title = w.category.label, subtitle = w.reason, icon = Ico.web(w.category), iconTint = C.ink, iconBg = C.surfaceAlt,
                        trailingText = if (w.finalDaily == 0) "Bloqué" else "${fmtMin(w.finalDaily)}/j",
                        trailing = { Checkmark(sel, round = false) },
                        onClick = { st.webSel[w.category] = !sel }
                    )
                }
            }
        }

        Group("Plages sans écran", footer = "Les apps et sites qui captent l'attention sont en pause. Appels, SMS, réveil et GPS restent accessibles.") {
            plan.schedules.forEachIndexed { i, s ->
                val sc = s.item
                val sel = st.schedSel[sc.id] ?: s.selected
                if (i > 0) Hairline(66.dp)
                ListRow(
                    title = sc.name,
                    subtitle = "${fmtClock(sc.start)} à ${fmtClock(sc.end)}" + if (sc.days.size < 7) ", en semaine" else "",
                    icon = Ico.schedule(sc.emoji), iconTint = C.ink, iconBg = C.surfaceAlt,
                    trailing = { Checkmark(sel, round = false) },
                    onClick = { st.schedSel[sc.id] = !sel }
                )
            }
        }
    }
}

@Composable
private fun ProtectPage(st: OnbState) {
    val ctx = LocalContext.current
    val tick = rememberResumeTick()
    val ok = remember(tick) { permStatus(ctx).accessibility }
    val weeks = st.plan?.program?.totalSteps ?: 8
    PageScaffold(
        "Verrouillons tout ça", "Sans le gardien, Déclic ne peut rien bloquer. Le reste renforce ta protection.",
        overline = "Protection", button = if (ok) "Continuer" else "Continuer sans protection", onNext = { st.next() }
    ) {
        ProtectionPanel()
        Spacer(Modifier.height(4.dp))
        Overline("Mode Béton", Modifier.padding(start = 4.dp, bottom = 6.dp))
        Text(
            "Pendant la durée choisie, impossible d'assouplir tes règles. Les réglages qui permettraient de désactiver Déclic se ferment tout seuls.",
            style = MaterialTheme.typography.bodyMedium, color = C.inkSoft, modifier = Modifier.padding(start = 4.dp, bottom = 14.dp)
        )
        Options {
            OptionRow("Pas maintenant", "Tu pourras l'activer plus tard", selected = st.strictDays == 0, multi = false) { st.strictDays = 0 }
            OptionRow("7 jours", "Idéal pour démarrer fort", selected = st.strictDays == 7, multi = false) { st.strictDays = 7 }
            OptionRow("30 jours", "Le temps d'installer de nouvelles habitudes", selected = st.strictDays == 30, multi = false) { st.strictDays = 30 }
            OptionRow("Tout le programme", "$weeks semaines sans retour en arrière", selected = st.strictDays == weeks * 7, multi = false) { st.strictDays = weeks * 7 }
        }
    }
}

@Composable
private fun CommitPage(st: OnbState) {
    val ctx = LocalContext.current
    val plan = st.plan ?: return
    val p = plan.program
    val n = st.limitSel.count { it.value }
    val name = st.profile.firstName.trim()
    Column(Modifier.fillMaxSize().padding(horizontal = Gutter)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(12.dp))
            Overline("Ton engagement")
            Spacer(Modifier.height(10.dp))
            Text(if (name.isNotEmpty()) "$name, à partir d'aujourd'hui," else "À partir d'aujourd'hui,", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(24.dp))
            Pledge("Je passe de ${fmtMin(p.baselineMinutes)} à ${fmtMin(p.targetMinutes)} d'écran par jour, en ${p.totalSteps} semaines.")
            if (n > 0) Pledge("Je respecte les limites de mes $n apps sans chercher à les contourner.")
            Pledge("Une limite atteinte, c'est fini pour la journée. Pas de rallonge.")
            Pledge("Je fais mon bilan du soir, même les jours difficiles.")
            st.profile.goals.firstOrNull()?.let { Pledge("Je le fais pour ${it.label.lowercase()}.") }
            Spacer(Modifier.height(16.dp))
            val d = st.profile.pace.increaseDelayHours
            Text(
                "Assouplir une règle prendra ${if (d >= 48) "${d / 24} jours" else "$d h"}" +
                    (if (st.strictDays > 0) ", et sera impossible pendant ${st.strictDays} jours." else "."),
                style = MaterialTheme.typography.bodySmall, color = C.inkSoft
            )
        }
        Column(Modifier.padding(vertical = 12.dp)) {
            HoldButton("Maintiens pour t'engager") { finalize(st, ctx) }
        }
    }
}

@Composable
private fun Pledge(t: String) {
    Row(Modifier.padding(vertical = 8.dp)) {
        Box(Modifier.padding(top = 2.dp).size(22.dp).clip(CircleShape).background(C.accentSoft), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Check, null, tint = C.accent, modifier = Modifier.size(14.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(t, style = MaterialTheme.typography.bodyLarge)
    }
}

private fun finalize(st: OnbState, ctx: android.content.Context) {
    val plan = st.plan ?: return
    val now = System.currentTimeMillis()
    val limits = plan.limits.filter { st.limitSel[it.item.pkg] ?: it.selected }.map { it.item }
    val web = plan.web.map { it.item.copy(enabled = st.webSel[it.item.category] ?: it.selected) }
    val schedules = plan.schedules.map { it.item.copy(enabled = st.schedSel[it.item.id] ?: it.selected) }
    val essentials = Services.usage.defaultEssentials().filter { e -> limits.none { it.pkg == e } }
    Store.update { s ->
        s.copy(
            profile = st.profile,
            limits = limits,
            web = web,
            schedules = schedules,
            program = plan.program,
            pending = emptyList(),
            settings = s.settings.copy(
                onboardingDone = true,
                committedAt = now,
                essentials = essentials,
                strictUntil = if (st.strictDays > 0) now + st.strictDays * 86_400_000L else 0L
            )
        )
    }
    Store.saveNow()
    Maintenance.schedule(ctx)
}

@Composable
private fun BigValue(t: String) {
    Text(t, style = MaterialTheme.typography.displayLarge, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    Spacer(Modifier.height(20.dp))
}

@Composable
fun sliderColors() = SliderDefaults.colors(
    thumbColor = C.ink,
    activeTrackColor = C.ink,
    inactiveTrackColor = C.surfaceAlt,
    activeTickColor = C.ink,
    inactiveTickColor = C.surfaceAlt
)
