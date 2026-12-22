package com.yaksh.thali.ui.onboarding

import com.yaksh.thali.ui.ThaliButton
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.SoupKitchen
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yaksh.thali.Settings
import com.yaksh.thali.food.Portions
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.ui.CountUp
import com.yaksh.thali.ui.IconBubble
import com.yaksh.thali.ui.KatoriDrawing
import com.yaksh.thali.ui.LocalReduceMotion
import com.yaksh.thali.ui.Motion
import com.yaksh.thali.ui.RoundButton
import com.yaksh.thali.ui.ThaliCard
import com.yaksh.thali.ui.glow
import com.yaksh.thali.ui.goals.TargetCalculatorCard
import com.yaksh.thali.ui.portions.VesselSlider
import com.yaksh.thali.ui.settings.ModelCard
import com.yaksh.thali.ui.settings.OnPhoneCard
import com.yaksh.thali.ui.settings.SettingsViewModel
import com.yaksh.thali.ui.settings.goalsSummary
import com.yaksh.thali.parse.ParserAvailability
import com.yaksh.thali.ui.settings.modelsSummary
import com.yaksh.thali.ui.springClick
import com.yaksh.thali.ui.theme.Thali
import com.yaksh.thali.ui.today.TargetDialog
import kotlinx.coroutines.delay

private enum class Step { WELCOME, GOAL, PORTIONS, MODELS, DONE }

/** The three steps that set something, shown as the progress bar. */
private val SETUP = listOf(Step.GOAL, Step.PORTIONS, Step.MODELS)

/**
 * First run only (chunk 23): welcome → daily target → your katori → model keys → done. Every step
 * saves as it's tapped, through the same [SettingsViewModel] Settings uses, so skipping keeps what
 * was set and nothing here is different from Settings. Skip or finish, and it's never shown again.
 */
@Composable
fun OnboardingScreen(vm: SettingsViewModel = viewModel()) {
    var step by rememberSaveable { mutableStateOf(Step.WELCOME) }
    var editingTarget by remember { mutableStateOf(false) }
    BackHandler(enabled = step != Step.WELCOME) { step = Step.entries[step.ordinal - 1] }
    val next = { if (step == Step.DONE) vm.finishOnboarding(skipped = false) else step = Step.entries[step.ordinal + 1] }

    // Outside ThaliApp's Scaffold, so the surface sets the text colour itself (dark theme).
    Surface(Modifier.fillMaxSize(), color = Thali.surface, contentColor = Thali.textPrimary) {
        Column(
            Modifier.fillMaxSize().glow(Thali.accent, if (Thali.dark) 0.12f else 0.18f)
                .windowInsetsPadding(WindowInsets.statusBars).windowInsetsPadding(WindowInsets.navigationBars).imePadding(),
        ) {
            TopBar(step, back = { step = Step.entries[step.ordinal - 1] }, skip = { vm.finishOnboarding(skipped = true) })
            AnimatedContent(
                step,
                transitionSpec = {
                    val forward = targetState > initialState
                    (slideInHorizontally(Motion.soft()) { if (forward) it / 3 else -it / 3 } + fadeIn()) togetherWith
                        (slideOutHorizontally(Motion.soft()) { if (forward) -it / 3 else it / 3 } + fadeOut())
                },
                modifier = Modifier.weight(1f),
                label = "onboarding step",
            ) { s ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 16.dp)) {
                    when (s) {
                        Step.WELCOME -> Welcome()
                        Step.GOAL -> Goal(vm) { editingTarget = true }
                        Step.PORTIONS -> Katori(vm)
                        Step.MODELS -> Models(vm)
                        Step.DONE -> Done(vm)
                    }
                }
            }
            ThaliButton(
                onClick = next,
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 12.dp, top = 4.dp).height(52.dp),
            ) {
                Text(
                    when (step) {
                        Step.WELCOME -> "Set up"
                        Step.DONE -> "Start logging"
                        else -> "Next"
                    },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }

    if (editingTarget) {
        val target by vm.targetKcal.collectAsStateWithLifecycle()
        TargetDialog(target, onDone = { t -> t?.let(vm::setTarget); editingTarget = false })
    }
}

/** Back (after the welcome), progress through the three setup steps, Skip (until the end). */
@Composable
private fun TopBar(step: Step, back: () -> Unit, skip: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(72.dp)) {
            if (step != Step.WELCOME) RoundButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onClick = back, modifier = Modifier.minimumInteractiveComponentSize())
        }
        // Read as one line, "Step 2 of 3", not three unlabelled dots.
        val progress = if (step in SETUP) "Step ${SETUP.indexOf(step) + 1} of ${SETUP.size}" else null
        Row(
            Modifier.weight(1f).then(if (progress != null) Modifier.clearAndSetSemantics { contentDescription = progress } else Modifier),
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        ) {
            if (step in SETUP) SETUP.forEach { s ->
                val here = s == step
                val w by animateDpAsState(if (here) 28.dp else 10.dp, Motion.bouncy(), label = "dot width")
                val fill by animateColorAsState(if (s.ordinal <= step.ordinal) Thali.accentFill else Thali.surfaceEdge, label = "dot fill")
                Box(Modifier.width(w).height(10.dp).background(fill, CircleShape))
            }
        }
        Box(Modifier.width(72.dp), contentAlignment = Alignment.CenterEnd) {
            if (step != Step.DONE) TextButton(onClick = skip, modifier = Modifier.semantics { contentDescription = "Skip setup" }) { Text("Skip", color = Thali.textSecondary) }
        }
    }
}

// ---- Steps ----

@Composable
private fun Welcome() {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        KatoriDrawing(Modifier.size(170.dp).clearAndSetSemantics { })
        Text("Scoopful", style = MaterialTheme.typography.displayMedium, modifier = Modifier.padding(top = 4.dp).semantics { heading() })
        Text(
            "Tell it what you ate, the way you'd tell a friend.",
            style = MaterialTheme.typography.bodyLarge,
            color = Thali.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp, start = 12.dp, end = 12.dp),
        )
    }
    Spacer(Modifier.height(20.dp))
    Demo()
    Spacer(Modifier.height(20.dp))
    Point(Icons.Rounded.Mic, "Type it or say it", "Hinglish is fine: “aadha katori”, “kam cheeni”.")
    Point(Icons.AutoMirrored.Rounded.MenuBook, "Numbers from a food list", "A model only reads your words. Every number comes from the Indian Nutrient Databank and USDA.")
    Point(Icons.Rounded.Lock, "Kept on this phone", "Your log and your foods, with no account. Keys are encrypted and never backed up.")
    Text(
        "Setup takes a minute. Everything in it is in the You tab later, so skip anything.",
        style = MaterialTheme.typography.bodySmall,
        color = Thali.textSecondary,
        modifier = Modifier.padding(top = 8.dp, start = 4.dp),
    )
}

/**
 * A sentence typing itself, then the foods it becomes. Food names only: a number here would be
 * one nobody looked up. Rows fade rather than appear, so the card never changes height.
 */
@Composable
private fun Demo() {
    val sentence = "2 roti, dal tadka, aadha katori sabzi"
    val foods = listOf("2 roti", "Dal tadka", "½ katori sabzi")
    // Animations removed (system setting): the finished example, still.
    val still = LocalReduceMotion.current
    var typed by remember { mutableIntStateOf(0) }
    var shown by remember { mutableIntStateOf(0) }
    LaunchedEffect(still) {
        if (still) {
            typed = sentence.length
            shown = foods.size
            return@LaunchedEffect
        }
        while (true) {
            typed = 0
            shown = 0
            delay(600)
            for (i in 1..sentence.length) { typed = i; delay(42) }
            delay(300)
            for (i in 1..foods.size) { shown = i; delay(240) }
            delay(3200)
        }
    }
    ThaliCard(Modifier.clearAndSetSemantics { contentDescription = "Example: “$sentence” becomes ${foods.joinToString(", ")}." }) {
        Column(Modifier.padding(16.dp)) {
            Row(
                Modifier.fillMaxWidth().background(Thali.surfaceEdge, Thali.shapes.pill).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    sentence.take(typed) + if (typed < sentence.length) "▍" else "",
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
            }
            foods.forEachIndexed { i, f ->
                val on = i < shown
                val a by animateFloatAsState(if (on) 1f else 0f, Motion.soft(), label = "food alpha")
                val lift by animateFloatAsState(if (on) 0f else 1f, Motion.bouncy(), label = "food lift")
                Row(
                    Modifier.fillMaxWidth().padding(top = if (i == 0) 14.dp else 8.dp).alpha(a)
                        .graphicsLayer { translationY = lift * 8.dp.toPx(); scaleX = 0.96f + 0.04f * a; scaleY = scaleX },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = Thali.accent, modifier = Modifier.size(20.dp))
                    Text(f, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 10.dp))
                }
            }
        }
    }
}

@Composable
private fun Point(icon: ImageVector, title: String, body: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.Top) {
        IconBubble(icon, size = 40.dp)
        Column(Modifier.padding(start = 14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = Thali.textSecondary)
        }
    }
}

@Composable
private fun Goal(vm: SettingsViewModel, typeOwn: () -> Unit) {
    val target by vm.targetKcal.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    val weight by vm.latestWeight.collectAsStateWithLifecycle()
    Heading(Icons.Rounded.Flag, "Your daily target", "Work one out from a few numbers, or type one you already have.")
    ThaliCard(onClick = typeOwn) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                CountUp(target.toDouble(), MaterialTheme.typography.headlineMedium) { "${Amounts.kcal(it)} kcal" }
                Text("a day", style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
            }
            Text("Type your own", style = MaterialTheme.typography.labelLarge, color = Thali.accentText)
        }
    }
    Small("Or work it out", title = true)
    TargetCalculatorCard(profile, weight?.kg, target, onUse = vm::useCalculated)
    Small("An estimate to start from. If your weight moves differently over a few weeks, adjust it in You → Goals.", top = 8)
}

/** The katori on its own slider, drawn large; then the other containers the same way, smaller. */
@Composable
private fun Katori(vm: SettingsViewModel) {
    val sizes by vm.sizes.collectAsStateWithLifecycle()
    val katori = sizes.getValue("katori")
    Heading(
        Icons.Rounded.SoupKitchen,
        "How big is your katori?",
        "When you say “1 katori dal”, this is how much Scoopful counts. Slide until it looks like yours.",
    )
    ThaliCard {
        VesselSlider(
            "katori", katori, { vm.setSize("katori", it) },
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp), drawingHeight = 136.dp, showName = false,
        )
    }
    Small("Glass, bowl and cup", title = true)
    ThaliCard {
        Portions.HOUSEHOLD_CONTAINERS.filter { it != "katori" }.forEachIndexed { i, unit ->
            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Thali.surfaceEdge)
            VesselSlider(unit, sizes.getValue(unit), { vm.setSize(unit, it) }, Modifier.padding(horizontal = 16.dp, vertical = 14.dp), drawingHeight = 80.dp)
        }
    }
    Small("Meals you've saved keep their numbers if you change these later.", top = 8)
}

/** Free providers' cards first; the paid ones fold away (and start off even with a key). */
@Composable
private fun Models(vm: SettingsViewModel) {
    val rows by vm.cloudRows.collectAsStateWithLifecycle()
    val parser by vm.parser.collectAsStateWithLifecycle()
    var paidOpen by rememberSaveable { mutableStateOf(false) }
    Heading(
        Icons.Rounded.AutoAwesome,
        "Who reads your meals",
        "A model turns your words into food names and amounts. Gemini Nano does it on this phone; " +
            "a free key makes it quicker and better when you're online. Optional: only the meal you type is sent.",
    )
    OnPhoneCard(parser, cloud = rows.any { r -> r.saved && r.models.any { it.enabled } })
    Small("Free keys", title = true)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        rows.filter { it.provider.free }.forEach { ModelCard(it, vm) }
    }
    val paid = rows.filter { !it.provider.free }
    if (paid.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().padding(top = 16.dp).springClick { paidOpen = !paidOpen }
                .semantics { stateDescription = if (paidOpen) "Expanded" else "Collapsed" }
                .padding(vertical = 10.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Paid models", style = MaterialTheme.typography.titleMedium)
                Text(
                    paid.joinToString(" · ") { it.provider.label } + " · off until you switch them on",
                    style = MaterialTheme.typography.labelMedium,
                    color = Thali.textSecondary,
                )
            }
            Icon(if (paidOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null, tint = Thali.textSecondary)
        }
        AnimatedVisibility(paidOpen, enter = expandVertically(Motion.soft()) + fadeIn(), exit = shrinkVertically(Motion.soft()) + fadeOut()) {
            Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                paid.forEach { ModelCard(it, vm) }
            }
        }
    }
}

@Composable
private fun Done(vm: SettingsViewModel) {
    val parser by vm.parser.collectAsStateWithLifecycle()
    val target by vm.targetKcal.collectAsStateWithLifecycle()
    val goals by vm.goals.collectAsStateWithLifecycle()
    val sizes by vm.sizes.collectAsStateWithLifecycle()
    val rows by vm.cloudRows.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        IconBubble(Icons.Rounded.CheckCircle, size = 88.dp)
        Text("You're set", style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(top = 16.dp).semantics { heading() })
        Text(
            "Change any of this later in the You tab.",
            style = MaterialTheme.typography.bodyMedium,
            color = Thali.textSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
    Spacer(Modifier.height(24.dp))
    ThaliCard {
        Column(Modifier.padding(vertical = 4.dp)) {
            Summary(Icons.Rounded.Flag, "Daily target", "${Amounts.kcal(target.toDouble())} kcal" + goalsSummary(goals))
            HorizontalDivider(Modifier.padding(start = 70.dp, end = 16.dp), color = Thali.surfaceEdge)
            Summary(Icons.Rounded.SoupKitchen, "Your portions", "Katori ${Amounts.grams(sizes.getValue("katori"))} ml · glass ${Amounts.grams(sizes.getValue("glass"))} ml")
            HorizontalDivider(Modifier.padding(start = 70.dp, end = 16.dp), color = Thali.surfaceEdge)
            Summary(Icons.Rounded.AutoAwesome, "Models", modelsSummary(rows, parser))
        }
    }
    // Without Nano or a key, typing only searches the food list (most phones).
    val reads = parser !is ParserAvailability.Unavailable || rows.any { r -> r.saved && r.models.any { it.enabled } }
    Small(if (reads) "Try “2 roti, dal tadka” first." else "Search a food to log it, or add a free key in You to type whole meals.", top = 16)
}

// ---- Pieces ----

@Composable
private fun Heading(icon: ImageVector, title: String, body: String) {
    IconBubble(icon, size = 48.dp)
    Text(title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 14.dp).semantics { heading() })
    Text(body, style = MaterialTheme.typography.bodyMedium, color = Thali.textSecondary, modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
}

@Composable
private fun Summary(icon: ImageVector, title: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).semantics(mergeDescendants = true) { },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBubble(icon, size = 40.dp)
        Column(Modifier.padding(start = 14.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun Small(text: String, top: Int = 20, title: Boolean = false) = Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = Thali.textSecondary,
    // [title]: a quiet label over a card, a heading for a screen reader.
    modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = top.dp, bottom = 8.dp).then(if (title) Modifier.semantics { heading() } else Modifier),
)
