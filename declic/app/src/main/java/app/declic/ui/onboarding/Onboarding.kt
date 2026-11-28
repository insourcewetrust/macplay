@file:OptIn(ExperimentalLayoutApi::class)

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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.declic.data.Day
import app.declic.data.Exclusions
import app.declic.data.InstalledApp
import app.declic.data.Utilities
import app.declic.data.History
import app.declic.data.Services
import app.declic.data.Store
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
import app.declic.ui.components.Bar
import app.declic.ui.components.Chips
import app.declic.ui.components.DCard
import app.declic.ui.components.DayBars
import app.declic.ui.components.GhostButton
import app.declic.ui.components.GlowBackground
import app.declic.ui.components.HoldButton
import app.declic.ui.components.OptionCard
import app.declic.ui.components.Pill
import app.declic.ui.components.PrimaryButton
import app.declic.ui.components.ProgramCurve
import app.declic.ui.components.ProtectionPanel
import app.declic.ui.components.Ring
import app.declic.ui.components.permStatus
import app.declic.ui.components.rememberResumeTick
import app.declic.ui.theme.Caption
import app.declic.ui.theme.DC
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
    var rawReport by mutableStateOf<Report?>(null)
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

    GlowBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            val questions = Page.GOALS.ordinal..Page.PACE.ordinal
            if (st.page.ordinal in Page.NAME.ordinal..Page.COMMIT.ordinal && st.page != Page.ANALYSIS) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("←", fontSize = 24.sp, color = DC.TextDim, modifier = Modifier.clip(CircleShape).clickable { st.back() }.padding(8.dp))
                    Spacer(Modifier.width(8.dp))
                    val p = (st.page.ordinal.toFloat() / (Page.entries.size - 1))
                    Bar(p, Modifier.weight(1f), height = 6.dp, color = DC.Violet)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        if (st.page.ordinal in questions) "${st.page.ordinal - Page.GOALS.ordinal + 1}/${questions.last - questions.first + 1}" else "",
                        style = Caption
                    )
                }
            }
            AnimatedContent(
                targetState = st.page,
                transitionSpec = {
                    val dir = if (st.forward) 1 else -1
                    (slideInHorizontally(tween(350)) { it * dir / 3 } + fadeIn(tween(350))) togetherWith
                        (slideOutHorizontally(tween(250)) { -it * dir / 3 } + fadeOut(tween(200)))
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
}

@Composable
private fun PageScaffold(
    title: String,
    subtitle: String? = null,
    button: String = "Continuer",
    enabled: Boolean = true,
    onNext: () -> Unit,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
        ) {
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.headlineMedium)
            if (subtitle != null) {
                Spacer(Modifier.height(8.dp))
                Text(subtitle, color = DC.TextDim, style = MaterialTheme.typography.bodyLarge)
            }
            Spacer(Modifier.height(22.dp))
            content()
            Spacer(Modifier.height(24.dp))
        }
        Column(Modifier.padding(horizontal = 22.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(button, enabled = enabled, onClick = onNext)
            if (secondaryLabel != null) GhostButton(secondaryLabel, onClick = onSecondary)
        }
    }
}

@Composable
private fun Welcome(st: OnbState) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.weight(1f))
        Ring(progress = 0.72f, size = 140.dp, stroke = 14.dp) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(DC.Mint))
        }
        Spacer(Modifier.height(28.dp))
        Text("Déclic", style = MaterialTheme.typography.displayLarge)
        Spacer(Modifier.height(10.dp))
        Text(
            "Reprends le contrôle de ton temps.\nUn jour après l'autre.",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium,
            color = DC.TextDim
        )
        Spacer(Modifier.height(36.dp))
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Feature("🔍", "Une analyse honnête de ton usage réel")
            Feature("📉", "Un programme progressif, comme pour arrêter de fumer")
            Feature("🧱", "Des limites qui tiennent vraiment, sans rallonge")
            Feature("🌐", "Des sites bloqués sur tous tes navigateurs")
        }
        Spacer(Modifier.weight(1.2f))
        PrimaryButton("C'est parti") { st.next() }
        Spacer(Modifier.height(8.dp))
        Text("Tout reste sur ton téléphone. Aucun compte, aucune donnée envoyée.", style = Caption, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Feature(emoji: String, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(emoji, fontSize = 22.sp)
        Spacer(Modifier.width(14.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun NamePage(st: OnbState) {
    PageScaffold(
        "Faisons connaissance 👋",
        "Comment veux-tu qu'on t'appelle ? (facultatif)",
        onNext = { st.next() }
    ) {
        OutlinedTextField(
            value = st.profile.firstName,
            onValueChange = { st.profile = st.profile.copy(firstName = it.take(24)) },
            placeholder = { Text("Ton prénom") },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = DC.Violet,
                unfocusedBorderColor = DC.Stroke,
                focusedContainerColor = DC.Surface,
                unfocusedContainerColor = DC.Surface
            ),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(20.dp))
        Text(
            "Les prochaines questions prennent 1 minute. Elles servent à construire un plan qui te ressemble, pas un réglage générique.",
            color = DC.TextDim
        )
    }
}

@Composable
private fun GoalsPage(st: OnbState) {
    PageScaffold(
        "Qu'est-ce qui te ferait du bien ?",
        "Choisis ce qui compte. Le premier choix sera ton objectif principal.",
        enabled = st.profile.goals.isNotEmpty(),
        onNext = { st.next() }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Goal.entries.forEach { g ->
                val idx = st.profile.goals.indexOf(g)
                OptionCard(g.emoji, g.label + if (idx == 0) "  ·  principal" else "", g.blurb, selected = idx >= 0) {
                    st.profile = st.profile.copy(goals = if (idx >= 0) st.profile.goals - g else st.profile.goals + g)
                }
            }
        }
    }
}

@Composable
private fun EstimatePage(st: OnbState) {
    PageScaffold(
        "À ton avis, combien de temps passes-tu sur ton téléphone par jour ?",
        "Réponds au feeling. On comparera avec la réalité juste après 😉",
        onNext = { st.next() }
    ) {
        BigValue(fmtMin(st.profile.estimatedMinutes))
        Slider(
            value = st.profile.estimatedMinutes.toFloat(),
            onValueChange = { st.profile = st.profile.copy(estimatedMinutes = (it / 15).toInt() * 15) },
            valueRange = 30f..600f,
            colors = sliderColors()
        )
        Row(Modifier.fillMaxWidth()) {
            Text("30 min", style = Caption, modifier = Modifier.weight(1f))
            Text("10 h", style = Caption)
        }
    }
}

@Composable
private fun TargetPage(st: OnbState) {
    val max = 360
    LaunchedEffect(Unit) {
        if (st.profile.targetMinutes > st.profile.estimatedMinutes) {
            st.profile = st.profile.copy(targetMinutes = (st.profile.estimatedMinutes * 0.5).toInt().coerceAtLeast(30) / 15 * 15)
        }
    }
    PageScaffold(
        "Ton objectif final, c'est combien par jour ?",
        "Le temps d'écran total que tu veux atteindre à la fin du programme. On y va par paliers, pas d'un coup.",
        onNext = { st.next() }
    ) {
        BigValue(fmtMin(st.profile.targetMinutes))
        Slider(
            value = st.profile.targetMinutes.toFloat(),
            onValueChange = { st.profile = st.profile.copy(targetMinutes = (it / 15).toInt() * 15) },
            valueRange = 30f..max.toFloat(),
            colors = sliderColors()
        )
        Spacer(Modifier.height(16.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(60, 90, 120, 180).forEach { m ->
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (st.profile.targetMinutes == m) DC.Violet else DC.Surface2)
                        .clickable { st.profile = st.profile.copy(targetMinutes = m) }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) { Text(fmtMin(m), fontWeight = FontWeight.SemiBold) }
            }
        }
        Spacer(Modifier.height(20.dp))
        DCard {
            Text("💡 Bon à savoir", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(
                "On parle du temps passé à consommer de l'écran : réseaux, vidéos, jeux, navigation, messages. Les apps utilitaires (GPS, musique, appels...) ne compteront pas, tu les choisiras juste après l'analyse. Viser 1 h à 1 h 30 par jour est ambitieux mais très atteignable en quelques semaines.",
                color = DC.TextDim, style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun SinksPage(st: OnbState) {
    val cats = listOf(
        AppCategory.SOCIAL, AppCategory.VIDEO, AppCategory.JEUX, AppCategory.ACTUS, AppCategory.SHOPPING,
        AppCategory.MESSAGERIE, AppCategory.RENCONTRES, AppCategory.ADULTE, AppCategory.PARIS
    )
    PageScaffold(
        "Où part ton temps, selon toi ?",
        "Plusieurs choix possibles. Sois honnête, personne d'autre ne verra tes réponses.",
        enabled = st.profile.sinks.isNotEmpty(),
        onNext = { st.next() }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            cats.forEach { c ->
                val sel = c in st.profile.sinks
                OptionCard(c.emoji, c.label, selected = sel) {
                    st.profile = st.profile.copy(sinks = if (sel) st.profile.sinks - c else st.profile.sinks + c)
                }
            }
        }
    }
}

@Composable
private fun MomentsPage(st: OnbState) {
    PageScaffold(
        "À quels moments ça déraille ?",
        "On posera des plages sans écran là où ça compte vraiment.",
        onNext = { st.next() }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Moment.entries.forEach { m ->
                val sel = m in st.profile.moments
                OptionCard(m.emoji, m.label, selected = sel) {
                    st.profile = st.profile.copy(moments = if (sel) st.profile.moments - m else st.profile.moments + m)
                }
            }
        }
    }
}

@Composable
private fun TriggersPage(st: OnbState) {
    PageScaffold(
        "Pourquoi tu prends ton téléphone ?",
        "Si c'est souvent par réflexe, on ajoutera une pause de respiration avant d'ouvrir les apps piégeuses.",
        enabled = st.profile.triggers.isNotEmpty(),
        onNext = { st.next() }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Trigger.entries.forEach { t ->
                val sel = t in st.profile.triggers
                OptionCard(t.emoji, t.label, selected = sel) {
                    st.profile = st.profile.copy(triggers = if (sel) st.profile.triggers - t else st.profile.triggers + t)
                }
            }
        }
    }
}

@Composable
private fun SleepPage(st: OnbState) {
    PageScaffold(
        "Ton rythme de sommeil",
        "Pour protéger la fin de soirée et le réveil.",
        onNext = { st.next() }
    ) {
        TimeStepper("🌙 Je me couche vers", st.profile.bedtime) { st.profile = st.profile.copy(bedtime = it) }
        Spacer(Modifier.height(14.dp))
        TimeStepper("☀️ Je me lève vers", st.profile.wake) { st.profile = st.profile.copy(wake = it) }
    }
}

@Composable
fun TimeStepper(label: String, minute: Int, onChange: (Int) -> Unit) {
    DCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
            StepBtn("−") { onChange((minute - 15 + 1440) % 1440) }
            Text(fmtClock(minute), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 14.dp))
            StepBtn("+") { onChange((minute + 15) % 1440) }
        }
    }
}

@Composable
private fun StepBtn(t: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).background(DC.Surface2).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(t, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun PacePage(st: OnbState) {
    PageScaffold(
        "Quel rythme pour décrocher ?",
        "Plus c'est intense, plus vite tu y arrives, et plus un assouplissement de tes règles mettra de temps à s'appliquer.",
        onNext = { st.next() }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Pace.entries.forEach { p ->
                val delay = if (p.increaseDelayHours >= 48) "${p.increaseDelayHours / 24} jours" else "${p.increaseDelayHours} h"
                OptionCard(p.emoji, p.label, "${p.desc} Assouplir une règle : délai de $delay.", selected = st.profile.pace == p) {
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
        "Regardons la réalité en face",
        "Autorise Déclic à lire ton historique d'utilisation. Tout est analysé sur ton téléphone, rien n'est envoyé.",
        button = if (granted) "Analyser mon usage" else "Autoriser l'accès",
        onNext = { if (granted) st.next() else app.declic.ui.components.openUsageSettings(ctx) },
        secondaryLabel = if (!granted) "Passer (mode observation 3 jours)" else null,
        onSecondary = { st.next() }
    ) {
        DCard(highlight = !granted) {
            Text(if (granted) "✅ Accès accordé" else "📊 Comment faire", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(
                if (granted) "Parfait. Déclic peut analyser tes derniers jours (Android garde environ une semaine de détail)."
                else "1. Appuie sur « Autoriser l'accès »\n2. Trouve « Déclic » dans la liste\n3. Active « Autoriser l'accès aux données d'utilisation »\n4. Reviens ici",
                color = DC.TextDim
            )
        }
    }
}

@Composable
private fun AnalysisPage(st: OnbState) {
    val steps = listOf(
        "Lecture de ton historique...",
        "Repérage des apps qui te captent...",
        "Analyse de tes moments à risque...",
        "Construction de ton plan sur mesure..."
    )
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
        st.rawReport = raw
        st.installed = installed
        val used = raw.apps.associate { it.pkg to it.avgMinutes }
        st.candidates = installed.mapNotNull { a ->
            val m = used[a.pkg] ?: 0
            when {
                Utilities.isUtility(a.pkg, a.category) ->
                    ExclCandidate(a.pkg, a.label, a.category, m, true, Utilities.reason(a.pkg, a.category))
                m > 0 && (a.category == AppCategory.PRODUCTIVITE || a.category == AppCategory.AUTRE) ->
                    ExclCandidate(a.pkg, a.label, a.category, m, false, "Peu addictive. À toi de voir si c'est un outil ou du temps d'écran.")
                else -> null
            }
        }.sortedWith(compareByDescending<ExclCandidate> { it.suggested }.thenByDescending { it.minutes }.thenBy { it.label.lowercase() })
        st.exclSel.clear()
        val already = Store.value.settings.excluded.toSet()
        st.candidates.forEach { st.exclSel[it.pkg] = it.suggested || it.pkg in already }
        st.next()
    }
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        app.declic.ui.components.BreathingCircle(size = 180.dp)
        Spacer(Modifier.height(36.dp))
        AnimatedContent(targetState = i, label = "step") { k ->
            Text(steps[k], style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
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
    val others = st.candidates.filter { !it.suggested }
    val savedMin = st.candidates.filter { st.exclSel[it.pkg] == true }.sumOf { it.minutes }
    PageScaffold(
        "Ce qui ne compte pas",
        "Suivre un GPS, lancer ta musique, téléphoner : ce n'est pas de la consommation d'écran. Ces apps ne seront ni comptées, ni bloquées.",
        onNext = { computePlan(st); st.next() }
    ) {
        if (savedMin > 0) {
            Pill("${fmtMin(savedMin)} par jour retirées de ton temps d'écran", DC.Mint)
            Spacer(Modifier.height(16.dp))
        }
        if (suggested.isNotEmpty()) {
            Text("✨ Recommandées", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                suggested.forEach { c -> ExclRow(st, c) }
            }
        }
        if (others.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Text("Autres apps peu addictives que tu utilises", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                others.take(12).forEach { c -> ExclRow(st, c) }
            }
        }
        if (st.candidates.isEmpty()) {
            Text("Aucune app utilitaire repérée. Tu pourras en ajouter plus tard dans l'onglet Limites.", color = DC.TextDim)
        }
        Spacer(Modifier.height(14.dp))
        Text("Les réseaux sociaux, vidéos, jeux et navigateurs ne peuvent pas être exclus ici : ce serait trop facile 😉", style = Caption)
    }
}

@Composable
private fun ExclRow(st: OnbState, c: ExclCandidate) {
    val sel = st.exclSel[c.pkg] == true
    SelectCard(sel, onClick = { st.exclSel[c.pkg] = !sel }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(c.pkg, c.label, 36.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(c.label, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(
                    "${c.category.emoji} ${c.category.label}" + if (c.minutes > 0) "  ·  ${fmtMin(c.minutes)}/jour" else "",
                    style = Caption
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(c.reason, style = MaterialTheme.typography.bodySmall, color = DC.TextDim)
    }
}

@Composable
private fun RevealPage(st: OnbState) {
    val r = st.report ?: Report.EMPTY
    var shown by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (shown < st.insights.size) { delay(650); shown++ }
    }
    PageScaffold(
        if (r.hasData) "Voilà ton vrai usage" else "On va apprendre à te connaître",
        if (r.hasData) "Basé sur tes ${r.days} derniers jours." else null,
        button = "Voir mon plan",
        onNext = { st.next() }
    ) {
        if (r.hasData) {
            DCard(highlight = true) {
                Text("Temps d'écran moyen", style = Caption)
                Text(fmtMin(r.avgMinutes), style = MaterialTheme.typography.displayMedium)
                Text("par jour  ·  ≈ ${r.yearlyDays} jours par an", color = DC.TextDim)
                if (r.hourly.any { it > 0 }) {
                    Spacer(Modifier.height(16.dp))
                    DayBars(
                        values = r.hourly,
                        budgets = List(24) { null },
                        labels = (0 until 24).map { if (it % 6 == 0) "${it}h" else "" },
                        height = 70.dp
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
        }
        st.insights.forEachIndexed { idx, s ->
            AnimatedVisibility(visible = idx < shown, enter = fadeIn(tween(400)) + slideInVertically(tween(400)) { it / 2 }) {
                Row(Modifier.padding(vertical = 6.dp)) {
                    Text("→", color = DC.Mint, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    Text(s, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (r.apps.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Text("Tes apps les plus prenantes", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            val top = r.apps.take(6)
            val max = top.first().avgMinutes.coerceAtLeast(1)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                top.forEach { a ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(a.pkg, a.label, 38.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Row {
                                Text(a.label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
                                Text(fmtMin(a.avgMinutes), fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(4.dp))
                            Bar(a.avgMinutes / max.toFloat(), color = if (a.category.risk >= 0.8) DC.Coral else DC.Violet)
                            if (a.avgOpens > 0) Text("${a.avgOpens} ouvertures / jour  ·  ${a.category.emoji} ${a.category.label}", style = Caption)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlanPage(st: OnbState) {
    val plan = st.plan ?: return
    val p = plan.program
    val curve = remember(p) { ProgramEngine.curve(p) }
    PageScaffold(
        "Ton plan sur mesure",
        "Tu peux décocher ce qui ne te convient pas. Après ton engagement, durcir sera toujours possible, assouplir beaucoup moins.",
        button = "Valider ce plan",
        onNext = { st.next() }
    ) {
        DCard(highlight = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Départ", style = Caption)
                    Text(fmtMin(p.baselineMinutes), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = DC.Coral)
                }
                Text("→", fontSize = 22.sp, color = DC.TextDim)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text("Objectif", style = Caption)
                    Text(fmtMin(p.targetMinutes), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = DC.Mint)
                }
            }
            Spacer(Modifier.height(14.dp))
            ProgramCurve(curve, p.baselineMinutes, current = -1)
            Spacer(Modifier.height(10.dp))
            Text(
                "${p.totalSteps} semaines, un palier par semaine. Semaine 1 : ${fmtMin(curve.first())} par jour. " +
                    "Si une semaine est trop dure, on la consolide au lieu de forcer.",
                color = DC.TextDim, style = MaterialTheme.typography.bodyMedium
            )
            if (!p.calibrated) {
                Spacer(Modifier.height(8.dp))
                Pill("🔭 Calibrage automatique après 3 jours", DC.Amber)
            }
        }

        if (plan.limits.isNotEmpty()) {
            SubTitle("📱 Apps à limiter")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                plan.limits.forEach { s ->
                    val l = s.item
                    val sel = st.limitSel[l.pkg] ?: s.selected
                    SelectCard(sel, onClick = { st.limitSel[l.pkg] = !sel }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(l.pkg, l.label, 36.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(l.label, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(8.dp))
                        val chips = buildList {
                            if (l.finalDaily == 0) add("⛔ Bloquée") else l.finalDaily?.let { add("🎯 ${fmtMin(it)}/jour") }
                            l.finalOpens?.let { add("🚪 $it ouvertures") }
                            if (l.weeklyDays != null && l.finalDaily != 0) add("📅 enveloppe hebdo")
                            if (l.intentionPause) add("🫁 pause")
                        }
                        Chips(chips)
                        Spacer(Modifier.height(8.dp))
                        Text(l.reason, style = MaterialTheme.typography.bodySmall, color = DC.TextDim)
                    }
                }
            }
        }

        if (plan.web.isNotEmpty()) {
            SubTitle("🌐 Sites web (tous navigateurs)")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                plan.web.forEach { s ->
                    val w = s.item
                    val sel = st.webSel[w.category] ?: s.selected
                    SelectCard(sel, onClick = { st.webSel[w.category] = !sel }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(w.category.emoji, fontSize = 22.sp)
                            Spacer(Modifier.width(10.dp))
                            Text(w.category.label, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Pill(if (w.finalDaily == 0) "Bloqué" else "${fmtMin(w.finalDaily)}/jour", if (w.finalDaily == 0) DC.Coral else DC.Mint)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(w.reason, style = MaterialTheme.typography.bodySmall, color = DC.TextDim)
                    }
                }
            }
        }

        SubTitle("🕰️ Plages sans écran")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            plan.schedules.forEach { s ->
                val sc = s.item
                val sel = st.schedSel[sc.id] ?: s.selected
                SelectCard(sel, onClick = { st.schedSel[sc.id] = !sel }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(sc.emoji, fontSize = 22.sp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(sc.name, fontWeight = FontWeight.Bold)
                            Text("${fmtClock(sc.start)} → ${fmtClock(sc.end)}" + if (sc.days.size < 7) "  ·  en semaine" else "", style = Caption)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Pendant une plage sans écran, les apps et sites qui captent l'attention sont en pause. Téléphone, SMS, réveil et GPS restent toujours accessibles.",
            style = Caption
        )
    }
}

@Composable
private fun SubTitle(t: String) {
    Spacer(Modifier.height(22.dp))
    Text(t, style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(10.dp))
}

@Composable
private fun SelectCard(selected: Boolean, onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DCard(onClick = onClick, highlight = selected, padding = 16.dp) {
        Box {
            Column(Modifier.padding(end = 34.dp), content = content)
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (selected) DC.Mint else DC.Surface2),
                contentAlignment = Alignment.Center
            ) { if (selected) Text("✓", color = DC.Bg, fontWeight = FontWeight.Black, fontSize = 13.sp) }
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
        "Verrouillons tout ça",
        "Sans le service d'accessibilité, Déclic ne peut rien bloquer. Le reste renforce ta protection.",
        button = if (ok) "Continuer" else "Continuer sans protection",
        onNext = { st.next() }
    ) {
        ProtectionPanel()
        SubTitle("🧱 Mode Béton")
        Text(
            "Pendant la durée choisie : impossible d'assouplir tes règles, et les pages des réglages qui permettraient de désactiver ou désinstaller Déclic se ferment toutes seules.",
            color = DC.TextDim, style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OptionCard("🙂", "Pas maintenant", "Tu pourras l'activer plus tard.", st.strictDays == 0) { st.strictDays = 0 }
            OptionCard("🧱", "7 jours", "Idéal pour démarrer fort.", st.strictDays == 7) { st.strictDays = 7 }
            OptionCard("🏰", "30 jours", "Le temps de créer de nouvelles habitudes.", st.strictDays == 30) { st.strictDays = 30 }
            OptionCard("💎", "Tout le programme", "$weeks semaines sans retour en arrière.", st.strictDays == weeks * 7) { st.strictDays = weeks * 7 }
        }
    }
}

@Composable
private fun CommitPage(st: OnbState) {
    val ctx = LocalContext.current
    val plan = st.plan ?: return
    val p = plan.program
    val n = st.limitSel.count { it.value }
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Spacer(Modifier.height(20.dp))
            Text("Ton engagement", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(20.dp))
            DCard(highlight = true) {
                val name = st.profile.firstName.ifBlank { "Moi" }
                Text("$name, je m'engage à :", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Spacer(Modifier.height(14.dp))
                Pledge("Passer de ${fmtMin(p.baselineMinutes)} à ${fmtMin(p.targetMinutes)} d'écran par jour en ${p.totalSteps} semaines.")
                if (n > 0) Pledge("Respecter les limites de mes $n apps, sans chercher à les contourner.")
                Pledge("Accepter qu'une limite atteinte, c'est fini pour la journée. Pas de rallonge.")
                Pledge("Faire mon bilan du soir, même les jours difficiles.")
                st.profile.goals.firstOrNull()?.let { Pledge("Le faire pour ${it.emoji} ${it.label.lowercase()}.") }
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "Assouplir une règle prendra ${if (st.profile.pace.increaseDelayHours >= 48) "${st.profile.pace.increaseDelayHours / 24} jours" else "${st.profile.pace.increaseDelayHours} h"}" +
                    (if (st.strictDays > 0) ", et sera impossible pendant ${st.strictDays} jours (Mode Béton)." else "."),
                style = Caption
            )
        }
        Column(Modifier.padding(vertical = 16.dp)) {
            HoldButton("Maintiens pour t'engager") {
                finalize(st, ctx)
            }
        }
    }
}

@Composable
private fun Pledge(t: String) {
    Row(Modifier.padding(vertical = 5.dp)) {
        Text("✦", color = DC.Mint)
        Spacer(Modifier.width(10.dp))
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
    Text(t, style = MaterialTheme.typography.displayMedium, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
    Spacer(Modifier.height(16.dp))
}

@Composable
fun sliderColors() = SliderDefaults.colors(
    thumbColor = DC.Mint,
    activeTrackColor = DC.Violet,
    inactiveTrackColor = DC.Surface2
)
