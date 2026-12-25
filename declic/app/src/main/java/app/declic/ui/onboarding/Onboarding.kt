package app.declic.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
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
import app.declic.ui.components.BarInfo
import app.declic.ui.components.Breathing
import app.declic.ui.components.Checkmark
import app.declic.ui.components.Gap
import app.declic.ui.components.Group
import app.declic.ui.components.Gutter
import app.declic.ui.components.HoldButton
import app.declic.ui.components.IconAction
import app.declic.ui.components.IconTile
import app.declic.ui.components.ListRow
import app.declic.ui.components.Meter
import app.declic.ui.components.MoreRow
import app.declic.ui.components.Notice
import app.declic.ui.components.OptionRow
import app.declic.ui.components.PrimaryButton
import app.declic.ui.components.ProtectionPanel
import app.declic.ui.components.SectionTitle
import app.declic.ui.components.Segmented
import app.declic.ui.components.StepChart
import app.declic.ui.components.TextAction
import app.declic.ui.components.TimeRow
import app.declic.ui.components.ValuePicker
import app.declic.ui.components.rememberPermActions
import app.declic.ui.main.delayLabel
import app.declic.ui.theme.C
import app.declic.ui.theme.Ico
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * On mesure d'abord, on questionne ensuite : ce que l'historique du téléphone dit déjà n'est pas demandé.
 * ESTIMATE et SINKS ne servent que si aucun historique n'est disponible.
 */
enum class Step { WELCOME, USAGE, ANALYSIS, ESTIMATE, SINKS, EXCLUDE, REVEAL, GOALS, MOMENTS, TARGET, PLAN, PROTECT, COMMIT }

data class ExclCandidate(val pkg: String, val label: String, val category: AppCategory, val minutes: Int, val suggested: Boolean)

class OnbState {
    var step by mutableStateOf(Step.WELCOME)
    var forward by mutableStateOf(true)
    /** Les apps à risque ont d'office une courte pause avant ouverture (réglable ensuite, app par app). */
    var profile by mutableStateOf(Profile(triggers = listOf(Trigger.REFLEXE)))
    var measured by mutableStateOf(true)
    var report by mutableStateOf(Report.EMPTY)
    var plan by mutableStateOf<Plan?>(null)
    val limitSel = mutableStateMapOf<String, Boolean>()
    val webSel = mutableStateMapOf<WebCategory, Boolean>()
    val schedSel = mutableStateMapOf<String, Boolean>()
    var installed by mutableStateOf<List<InstalledApp>>(emptyList())
    var candidates by mutableStateOf<List<ExclCandidate>>(emptyList())
    val exclSel = mutableStateMapOf<String, Boolean>()

    /** Point de départ pour lequel un objectif a déjà été proposé. */
    var targetFor = 0

    /** Les étapes réellement affichées, dans l'ordre. */
    val steps: List<Step>
        get() = Step.entries.filter { st ->
            when (st) {
                Step.ESTIMATE, Step.SINKS -> !measured
                Step.REVEAL -> measured
                Step.EXCLUDE -> candidates.isNotEmpty()
                else -> true
            }
        }

    fun next() { forward = true; steps.let { step = it[(it.indexOf(step) + 1).coerceAtMost(it.size - 1)] } }

    fun back() {
        forward = false
        steps.let { step = it[(it.indexOf(step) - 1).coerceAtLeast(0)] }
        if (step == Step.ANALYSIS) step = Step.USAGE
    }
}

@Composable
fun OnboardingFlow() {
    val st = remember { OnbState() }
    BackHandler(enabled = st.step != Step.WELCOME) { st.back() }
    Column(Modifier.fillMaxSize().background(C.bg).statusBarsPadding().navigationBarsPadding()) {
        if (st.step != Step.WELCOME && st.step != Step.ANALYSIS) {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = Gutter, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconAction(Icons.AutoMirrored.Rounded.ArrowBack, "Retour") { st.back() }
                Spacer(Modifier.width(8.dp))
                Meter(st.steps.indexOf(st.step).toFloat() / (st.steps.size - 1), Modifier.weight(1f), color = C.ink)
            }
        }
        AnimatedContent(
            targetState = st.step,
            transitionSpec = {
                val dir = if (st.forward) 1 else -1
                (slideInHorizontally(tween(280)) { it * dir / 5 } + fadeIn(tween(260))) togetherWith (slideOutHorizontally(tween(200)) { -it * dir / 6 } + fadeOut(tween(140)))
            },
            modifier = Modifier.weight(1f), label = "onb"
        ) { StepContent(it, st) }
    }
}

@Composable
fun StepContent(step: Step, st: OnbState) = when (step) {
    Step.WELCOME -> Welcome(st)
    Step.USAGE -> UsageStep(st)
    Step.ANALYSIS -> AnalysisStep(st)
    Step.ESTIMATE -> EstimateStep(st)
    Step.SINKS -> SinksStep(st)
    Step.EXCLUDE -> ExcludeStep(st)
    Step.REVEAL -> RevealStep(st)
    Step.GOALS -> GoalsStep(st)
    Step.MOMENTS -> MomentsStep(st)
    Step.TARGET -> TargetStep(st)
    Step.PLAN -> PlanStep(st)
    Step.PROTECT -> ProtectStep(st)
    Step.COMMIT -> CommitStep(st)
}

@Composable
private fun StepScaffold(
    title: String, subtitle: String? = null, button: String = "Continuer", enabled: Boolean = true, onNext: () -> Unit,
    skip: String? = null, onSkip: () -> Unit = {}, content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Gutter)) {
            Text(title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 12.dp))
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = C.inkSoft, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(24.dp))
            content()
            Spacer(Modifier.height(24.dp))
        }
        Column(Modifier.padding(horizontal = Gutter, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            PrimaryButton(button, enabled = enabled, onClick = onNext)
            if (skip != null) TextAction(skip, color = C.inkSoft, onClick = onSkip)
        }
    }
}

@Composable
private fun Options(content: @Composable ColumnScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)

/** Marque Déclic : un anneau ouvert et un point. */
@Composable
fun LogoMark(size: Dp = 56.dp) {
    val ink = C.ink
    val accent = C.accent
    Canvas(Modifier.size(size)) {
        val sw = this.size.width * 0.12f
        drawArc(ink, 120f, 300f, false, Offset(sw / 2, sw / 2), Size(this.size.width - sw, this.size.height - sw), style = Stroke(sw, cap = StrokeCap.Round))
        drawCircle(accent, this.size.width * 0.14f)
    }
}

@Composable
private fun Welcome(st: OnbState) {
    Column(Modifier.fillMaxSize().padding(horizontal = Gutter)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            LogoMark(72.dp)
            Spacer(Modifier.height(36.dp))
            Text("Reprends la main sur ton téléphone", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(14.dp))
            Text("Un peu moins d'écran chaque semaine, avec des limites qui tiennent vraiment.", style = MaterialTheme.typography.bodyLarge, color = C.inkSoft)
        }
        PrimaryButton("Commencer") { st.next() }
        Spacer(Modifier.height(12.dp))
        Text("3 minutes. Aucun compte, rien ne quitte ton téléphone.", style = MaterialTheme.typography.bodySmall, color = C.inkSoft, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
    }
}

// ---------------------------------------------------------------- Mesurer

@Composable
private fun UsageStep(st: OnbState) {
    val a = rememberPermActions()
    val ok = a.status.usage
    StepScaffold(
        "Voyons ton usage réel", "Android garde environ une semaine d'historique. Autorise Déclic à le lire.",
        button = if (ok) "Analyser" else "Ouvrir le réglage", onNext = { if (ok) st.next() else a.openUsage() },
        skip = if (ok) null else "Continuer sans", onSkip = { st.next() }
    ) {
        if (ok) Notice("On peut lancer l'analyse.", title = "Accès autorisé", tone = C.accent, bg = C.accentSoft)
        else Group {
            listOf("Trouve Déclic dans la liste", "Active l'accès", "Reviens ici").forEachIndexed { i, t ->
                if (i > 0) Gap()
                ListRow(t, leading = {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(C.surfaceAlt), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", style = MaterialTheme.typography.titleSmall)
                    }
                })
            }
        }
    }
}

@Composable
private fun AnalysisStep(st: OnbState) {
    LaunchedEffect(Unit) {
        val start = System.currentTimeMillis()
        val repo = Services.usage
        val (raw, installed) = withContext(Dispatchers.IO) {
            runCatching { History.snapshot() }
            Analyzer.analyze(Store.value.history, repo, Day.today()) to repo.launchableApps()
        }
        st.installed = installed
        st.measured = raw.hasData
        val used = raw.apps.associate { it.pkg to it.avgMinutes }
        st.candidates = installed.mapNotNull { a ->
            val m = used[a.pkg] ?: 0
            when {
                Utilities.isUtility(a.pkg, a.category) -> ExclCandidate(a.pkg, a.label, a.category, m, true)
                m > 0 && a.category == AppCategory.MESSAGERIE -> ExclCandidate(a.pkg, a.label, a.category, m, true)
                m > 0 && (a.category == AppCategory.PRODUCTIVITE || a.category == AppCategory.AUTRE) -> ExclCandidate(a.pkg, a.label, a.category, m, false)
                else -> null
            }
        }.sortedWith(compareByDescending<ExclCandidate> { it.suggested }.thenByDescending { it.minutes }.thenBy { it.label.lowercase() })
        val already = Store.value.settings.excluded.toSet()
        st.exclSel.clear()
        st.candidates.forEach { st.exclSel[it.pkg] = it.suggested || it.pkg in already }
        // Juste assez pour que l'écran se lise, pas d'attente artificielle.
        delay((1_200 - (System.currentTimeMillis() - start)).coerceAtLeast(0))
        st.next()
    }
    Column(Modifier.fillMaxSize().padding(Gutter), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Breathing(size = 180.dp)
        Spacer(Modifier.height(32.dp))
        Text("Analyse en cours", style = MaterialTheme.typography.headlineMedium)
    }
}

@Composable
private fun EstimateStep(st: OnbState) {
    StepScaffold("Combien de temps par jour, à ton avis ?", "Une estimation suffit. Déclic mesurera tes 3 premiers jours et ajustera.", onNext = { st.next() }) {
        Group { ValuePicker(st.profile.estimatedMinutes, { st.profile = st.profile.copy(estimatedMinutes = it) }, 30, 600, 15, ::fmtMin, "sur ton téléphone") }
    }
}

@Composable
private fun SinksStep(st: OnbState) {
    val cats = listOf(
        AppCategory.SOCIAL, AppCategory.VIDEO, AppCategory.JEUX, AppCategory.ACTUS, AppCategory.SHOPPING,
        AppCategory.MESSAGERIE, AppCategory.RENCONTRES, AppCategory.ADULTE, AppCategory.PARIS
    )
    StepScaffold("Où part ton temps ?", "Plusieurs réponses possibles.", enabled = st.profile.sinks.isNotEmpty(), onNext = { st.next() }) {
        Options {
            cats.forEach { c ->
                val sel = c in st.profile.sinks
                OptionRow(c.label, icon = Ico.category(c), selected = sel) { st.profile = st.profile.copy(sinks = if (sel) st.profile.sinks - c else st.profile.sinks + c) }
            }
        }
    }
}

@Composable
private fun ExcludeStep(st: OnbState) {
    var all by remember { mutableStateOf(false) }
    val shown = st.candidates.filter { it.minutes > 0 || st.exclSel[it.pkg] == true }.sortedByDescending { it.minutes }
    StepScaffold("Ces apps ne comptent pas", "Des outils et des messages, pas du temps perdu. Décoche celles que tu veux compter.", onNext = {
        Exclusions.set(st.candidates.filter { st.exclSel[it.pkg] == true }.map { it.pkg })
        st.report = Analyzer.analyze(Store.value.history, Services.usage, Day.today(), excluded = Store.value.settings.excluded.toSet())
        st.next()
    }) {
        Group {
            shown.take(if (all) shown.size else 8).forEachIndexed { i, c ->
                if (i > 0) Gap()
                val sel = st.exclSel[c.pkg] == true
                ListRow(c.label, leading = { AppIcon(c.pkg, c.label, 40.dp) }, value = if (c.minutes > 0) "${fmtMin(c.minutes)} / jour" else null, trailing = { Checkmark(sel) }) { st.exclSel[c.pkg] = !sel }
            }
            if (!all && shown.size > 8) { Gap(); MoreRow("Voir les ${shown.size} apps") { all = true } }
        }
    }
}

@Composable
private fun RevealStep(st: OnbState) {
    // Sans page d'exclusion (aucune app à proposer), le rapport n'a pas encore été calculé.
    LaunchedEffect(Unit) {
        if (!st.report.hasData) st.report = Analyzer.analyze(Store.value.history, Services.usage, Day.today(), excluded = Store.value.settings.excluded.toSet())
    }
    val r = st.report
    StepScaffold("Ton vrai temps d'écran", onNext = { st.next() }) {
        Text(fmtMin(r.avgMinutes), style = MaterialTheme.typography.displayLarge)
        Text("par jour, soit ${r.yearlyDays} jours entiers par an.", style = MaterialTheme.typography.bodyLarge, color = C.inkSoft)
        Spacer(Modifier.height(28.dp))
        if (r.apps.isNotEmpty()) {
            val max = r.apps.first().avgMinutes.coerceAtLeast(1)
            Group("Ce qui te prend le plus") {
                r.apps.take(5).forEachIndexed { i, a ->
                    if (i > 0) Gap()
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(a.pkg, a.label)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Row {
                                Text(a.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1)
                                Text(fmtMin(a.avgMinutes), style = MaterialTheme.typography.titleMedium)
                            }
                            Spacer(Modifier.height(8.dp))
                            Meter(a.avgMinutes / max.toFloat(), color = C.ink)
                        }
                    }
                }
            }
        }
        Analyzer.insights(r).drop(1).take(3).forEach {
            Row(Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
                Box(Modifier.padding(top = 9.dp).size(6.dp).clip(CircleShape).background(C.accent))
                Spacer(Modifier.width(12.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

// ---------------------------------------------------------------- Choisir

@Composable
private fun GoalsStep(st: OnbState) {
    StepScaffold("Qu'est-ce que tu veux y gagner ?", "Plusieurs réponses possibles.", enabled = st.profile.goals.isNotEmpty(), onNext = { st.next() }) {
        Options {
            Goal.entries.forEach { g ->
                val sel = g in st.profile.goals
                OptionRow(g.label, icon = Ico.goal(g), selected = sel) { st.profile = st.profile.copy(goals = if (sel) st.profile.goals - g else st.profile.goals + g) }
            }
        }
    }
}

@Composable
private fun MomentsStep(st: OnbState) {
    StepScaffold("Quels moments veux-tu protéger ?", "Les apps qui distraient seront fermées à ces heures-là.", onNext = { st.next() }) {
        Options {
            listOf(
                Moment.LIT to "La nuit", Moment.REVEIL to "Le réveil", Moment.REPAS to "Les repas", Moment.TRAVAIL to "Le travail ou les cours"
            ).forEach { (m, label) ->
                val sel = m in st.profile.moments
                OptionRow(label, icon = Ico.moment(m), selected = sel) { st.profile = st.profile.copy(moments = if (sel) st.profile.moments - m else st.profile.moments + m) }
            }
        }
        if (Moment.LIT in st.profile.moments || Moment.REVEIL in st.profile.moments) {
            Spacer(Modifier.height(20.dp))
            Group("Tes heures") {
                TimeRow("Coucher", st.profile.bedtime) { st.profile = st.profile.copy(bedtime = it) }
                Gap()
                TimeRow("Lever", st.profile.wake) { st.profile = st.profile.copy(wake = it) }
            }
        }
    }
}

@Composable
private fun TargetStep(st: OnbState) {
    val base = if (st.report.hasData) st.report.avgMinutes.coerceAtLeast(15) else st.profile.estimatedMinutes
    val max = (base / 15 * 15).coerceIn(45, 480)
    // Proposé une seule fois : revenir en arrière ne doit pas effacer le choix fait.
    LaunchedEffect(base) { if (st.targetFor != base) { st.targetFor = base; st.profile = st.profile.copy(targetMinutes = (base / 2 / 15 * 15).coerceIn(30, max)) } }
    val weeks = Recommender.stepsFor(base, st.profile.targetMinutes, st.profile)
    StepScaffold("Ton objectif", "Tu es à ${fmtMin(base)} par jour. Où veux-tu arriver ?", button = "Voir mon plan", onNext = { computePlan(st); st.next() }) {
        Group { ValuePicker(st.profile.targetMinutes.coerceAtMost(max), { st.profile = st.profile.copy(targetMinutes = it) }, 30, max, 15, ::fmtMin, "par jour") }
        SectionTitle("À quel rythme ?")
        Segmented(Pace.entries.map { it.label }, Pace.entries.indexOf(st.profile.pace)) { st.profile = st.profile.copy(pace = Pace.entries[it]) }
        Spacer(Modifier.height(16.dp))
        Text("$weeks semaines pour y arriver, en baissant un peu à chaque fois.", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 4.dp))
        Spacer(Modifier.height(4.dp))
        Text("Assouplir une règle prendra ${delayLabel(st.profile.pace.increaseDelayHours)}.", style = MaterialTheme.typography.bodyMedium, color = C.inkSoft, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

private fun computePlan(st: OnbState) {
    val ex = Store.value.settings.excluded.toSet()
    val plan = Recommender.build(st.profile, st.report, st.installed, Day.today(), ex)
    st.plan = plan
    st.limitSel.clear(); st.webSel.clear(); st.schedSel.clear()
    plan.limits.forEach { st.limitSel[it.item.pkg] = it.selected }
    plan.web.forEach { st.webSel[it.item.category] = it.selected }
    plan.schedules.forEach { st.schedSel[it.item.id] = it.selected }
}

// ---------------------------------------------------------------- Valider

@Composable
private fun PlanStep(st: OnbState) {
    val plan = st.plan ?: return
    val p = plan.program
    val curve = remember(p) { ProgramEngine.curve(p) }
    StepScaffold("Ton plan", "Décoche ce qui ne te convient pas. Tout se règle ensuite.", button = "Valider ce plan", onNext = { st.next() }) {
        app.declic.ui.components.Card {
            var sel by remember { mutableStateOf<Int?>(null) }
            val i = sel ?: 0
            StepChart(
                curve, p.baselineMinutes, 0,
                BarInfo("Semaine ${i + 1} sur ${curve.size}", "${fmtMin(curve[i])} / jour", if (i == curve.size - 1) "Ton objectif" else "Objectif final : ${fmtMin(p.targetMinutes)}"),
                sel, { sel = it }
            )
        }
        Spacer(Modifier.height(20.dp))
        if (plan.limits.isNotEmpty()) Group("Apps limitées") {
            plan.limits.forEachIndexed { i, sg ->
                val l = sg.item
                val sel = st.limitSel[l.pkg] ?: sg.selected
                if (i > 0) Gap()
                val now = l.currentDaily(ProgramEngine.factor(p))
                ListRow(
                    l.label, if (now == null || now == 0) null else "Puis ${fmtMin(l.finalDaily ?: now)}".takeIf { l.finalDaily != now },
                    leading = { AppIcon(l.pkg, l.label) }, value = if (now == 0) "Bloquée" else now?.let { "${fmtMin(it)} / jour" }, trailing = { Checkmark(sel) }
                ) { st.limitSel[l.pkg] = !sel }
            }
        }
        if (plan.web.isNotEmpty()) Group("Sites web") {
            plan.web.forEachIndexed { i, sg ->
                val w = sg.item
                val sel = st.webSel[w.category] ?: sg.selected
                if (i > 0) Gap()
                val now = w.current(ProgramEngine.factor(p))
                ListRow(w.category.label, leading = { IconTile(Ico.web(w.category)) }, value = if (now == 0) "Bloqués" else "${fmtMin(now)} / jour", trailing = { Checkmark(sel) }) { st.webSel[w.category] = !sel }
            }
        }
        if (plan.schedules.isNotEmpty()) Group("Horaires sans écran") {
            plan.schedules.forEachIndexed { i, sg ->
                val sc = sg.item
                val sel = st.schedSel[sc.id] ?: sg.selected
                if (i > 0) Gap()
                ListRow(sc.name, "${fmtClock(sc.start)} à ${fmtClock(sc.end)}" + if (sc.days.size < 7) ", en semaine" else "", leading = { IconTile(Ico.schedule(sc.emoji)) }, trailing = { Checkmark(sel) }) { st.schedSel[sc.id] = !sel }
            }
        }
    }
}

@Composable
private fun ProtectStep(st: OnbState) {
    val ok = rememberPermActions().status.required
    StepScaffold(
        "Active la protection", "Sans ces deux accès, Déclic ne peut rien limiter.", enabled = ok, onNext = { st.next() },
        skip = if (ok) null else "Plus tard", onSkip = { st.next() }
    ) { ProtectionPanel(optional = false) }
}

@Composable
private fun CommitStep(st: OnbState) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val p = st.plan?.program ?: return
    val n = st.limitSel.count { it.value }
    Column(Modifier.fillMaxSize().padding(horizontal = Gutter)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text("On y va ?", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 12.dp))
            Spacer(Modifier.height(28.dp))
            Pledge("De ${fmtMin(p.baselineMinutes)} à ${fmtMin(p.targetMinutes)} par jour", "En ${p.totalSteps} semaines, une petite marche à la fois.")
            Pledge(if (n > 1) "$n apps limitées" else if (n == 1) "1 app limitée" else "Un budget total par jour", "Quand c'est fini, c'est fini jusqu'au lendemain.")
            Pledge("Une semaine ratée n'est pas grave", "On garde le même budget une semaine de plus.")
            Pledge("Assouplir prend ${delayLabel(st.profile.pace.increaseDelayHours)}", "Pour décider à froid, jamais sur un coup de tête.")
        }
        HoldButton("Maintiens pour commencer") { finalize(st, ctx) }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun Pledge(title: String, text: String) {
    Row(Modifier.padding(bottom = 24.dp)) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(C.accentSoft), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Check, null, tint = C.accent, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.titleLarge)
            Text(text, style = MaterialTheme.typography.bodyLarge, color = C.inkSoft)
        }
    }
}

private fun finalize(st: OnbState, ctx: android.content.Context) {
    val plan = st.plan ?: return
    val limits = plan.limits.filter { st.limitSel[it.item.pkg] ?: it.selected }.map { it.item }
    val web = plan.web.map { it.item.copy(enabled = st.webSel[it.item.category] ?: it.selected) }
    val schedules = plan.schedules.map { it.item.copy(enabled = st.schedSel[it.item.id] ?: it.selected) }
    val essentials = Services.usage.defaultEssentials().filter { e -> limits.none { it.pkg == e } }
    Store.update { s ->
        s.copy(
            profile = st.profile, limits = limits, web = web, schedules = schedules, program = plan.program, pending = emptyList(),
            settings = s.settings.copy(onboardingDone = true, committedAt = System.currentTimeMillis(), essentials = essentials, strictUntil = 0L)
        )
    }
    Store.saveNow()
    app.declic.work.Maintenance.schedule(ctx)
}
