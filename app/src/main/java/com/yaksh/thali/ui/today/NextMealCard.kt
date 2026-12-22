package com.yaksh.thali.ui.today

import com.yaksh.thali.ui.ThaliButton
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yaksh.thali.log.Amounts
import com.yaksh.thali.log.Days
import com.yaksh.thali.log.Meal
import com.yaksh.thali.log.Repeats
import com.yaksh.thali.log.Suggestion
import com.yaksh.thali.ui.Motion
import com.yaksh.thali.ui.ThaliCard
import com.yaksh.thali.ui.springClick
import com.yaksh.thali.ui.theme.Thali

/** What the card does; the Today screen hands these to [TodayViewModel]. */
interface NextMealActions {
    fun choose(meal: Meal)
    fun ate(s: Suggestion)
    fun skip(s: Suggestion)
    fun hide(s: Suggestion, label: String)
}

/**
 * The next-meal card on Today (chunk 37): a past meal not had for the longest ([com.yaksh.thali.log.Suggestions]).
 * One pick at a time; Another steps through the rest. Ate this puts it on the strip to check and save, like
 * "Same as yesterday's lunch". The ⋮ menu skips it for today or hides it for good.
 */
@Composable
fun NextMealCard(next: NextMealUi, actions: NextMealActions, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    var index by rememberSaveable(next.day, next.meal) { mutableIntStateOf(0) }
    val i = index.coerceIn(0, next.picks.lastIndex)
    val pick = next.picks[i]

    ThaliCard(modifier) {
        Column(Modifier.padding(start = 18.dp, end = 8.dp, top = Thali.space(14.dp, 10.dp), bottom = Thali.space(12.dp, 6.dp))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // The card's heading, read as one: "Up next, What's for lunch?".
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }) {
                    Text(overline(next), style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary)
                    Text(question(next), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 2.dp))
                }
                MealSwitch(next.meal, onPick = { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); actions.choose(it) })
                Overflow(onSkip = { actions.skip(pick) }, onHide = { actions.hide(pick, title(pick)) })
            }

            AnimatedContent(
                targetState = pick,
                transitionSpec = {
                    (fadeIn(Motion.soft()) + slideInVertically(Motion.soft()) { it / 5 }) togetherWith
                        (fadeOut(Motion.soft()) + slideOutVertically(Motion.soft()) { -it / 5 }) using SizeTransform(clip = false)
                },
                contentKey = { it.key },
                label = "suggestion",
                modifier = Modifier.padding(top = Thali.space(12.dp, 8.dp), end = 10.dp),
            ) { s ->
                Column(Modifier.semantics(mergeDescendants = true) {}) {
                    Text(title(s), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    sides(s).takeIf { it.isNotEmpty() }?.let {
                        Text(
                            "with " + it.joinToString(", "), style = MaterialTheme.typography.bodyMedium, color = Thali.textSecondary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Schedule, contentDescription = null, tint = Thali.accentText, modifier = Modifier.size(16.dp))
                        Text(
                            reason(s, next), style = MaterialTheme.typography.labelMedium, color = Thali.textSecondary,
                            modifier = Modifier.padding(start = 6.dp),
                        )
                    }
                }
            }

            Row(Modifier.fillMaxWidth().padding(top = Thali.space(12.dp, 6.dp), end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (next.canLog) {
                    ThaliButton(
                        onClick = { haptics.performHapticFeedback(HapticFeedbackType.Confirm); actions.ate(pick) },
                        contentPadding = PaddingValues(start = 14.dp, end = 18.dp, top = 10.dp, bottom = 10.dp),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ate this")
                    }
                }
                Spacer(Modifier.weight(1f))
                if (next.picks.size > 1) {
                    Dots(next.picks.size, i)
                    TextButton(onClick = { haptics.performHapticFeedback(HapticFeedbackType.ContextClick); index = (i + 1) % next.picks.size }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Another")
                    }
                }
            }
        }
    }
}

/** Breakfast · lunch · dinner as three small round toggles, each the meal's own icon. */
@Composable
private fun MealSwitch(selected: Meal, onPick: (Meal) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Meal.entries.forEach { m ->
            val on = m == selected
            val bg by animateColorAsState(if (on) Thali.accentFill else Thali.surfaceEdge, Motion.soft(), label = "meal bg")
            val tint by animateColorAsState(if (on) Thali.onAccentFill else Thali.textSecondary, Motion.soft(), label = "meal tint")
            Box(
                Modifier.size(34.dp).springClick(role = null) { onPick(m) }.background(bg, Thali.shapes.bubble)
                    .semantics {
                        contentDescription = "Suggest for ${Repeats.mealName(m)}"
                        this.selected = on
                        role = Role.Tab
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(m.icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun Overflow(onSkip: () -> Unit, onHide: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "More for this suggestion", tint = Thali.textSecondary)
        }
        DropdownMenu(
            expanded = open, onDismissRequest = { open = false },
            containerColor = Thali.surfaceRaised, shape = Thali.shapes.r(20.dp),
        ) {
            DropdownMenuItem(text = { Text("Not today") }, onClick = { open = false; onSkip() })
            DropdownMenuItem(text = { Text("Don't suggest this") }, onClick = { open = false; onHide() })
        }
    }
}

/** Which of the picks is showing. */
@Composable
private fun Dots(count: Int, at: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.semantics(mergeDescendants = true) {
        contentDescription = "Suggestion ${at + 1} of $count"
    }) {
        repeat(count) { k ->
            val c by animateColorAsState(if (k == at) Thali.accent else Thali.surfaceEdge, Motion.soft(), label = "dot")
            Box(Modifier.size(6.dp).background(c, CircleShape))
        }
    }
}

/** "Up next", unless a meal was picked on the switch that isn't the current one. */
private fun overline(n: NextMealUi): String {
    if (!n.chosen || n.day != Days.logDay(n.now)) return "Up next"
    val now = Days.meal(n.now.toLocalTime())
    return when {
        n.meal < now -> "Earlier today"
        n.meal > now -> "Later today"
        else -> "Up next"
    }
}

private fun question(n: NextMealUi): String {
    val meal = Repeats.mealName(n.meal)
    return if (n.day != Days.logDay(n.now)) "Tomorrow's $meal?"
    else "What's for $meal?"
}

/** The meal's dishes, as logged: "Shahi paneer", "Mixed dal · Pea potato curry". */
internal fun title(s: Suggestion): String = s.main.ifEmpty { s.entries }.map { Amounts.foodLabel(it.foodName) }.distinct().joinToString(" · ")

/** Its staples and sides: "with Chapati, Mango pickle". */
internal fun sides(s: Suggestion): List<String> = (s.entries - s.main.toSet()).map { Amounts.foodLabel(it.foodName) }.distinct()

private fun reason(s: Suggestion, n: NextMealUi): String {
    val days = s.daysAgo(n.now)
    val ago = when {
        days < 1 -> "earlier today"
        days < 2 -> "yesterday"
        days < 14 -> "$days days ago"
        else -> "${days / 7} weeks ago"
    }
    val t = s.total
    val numbers = "${Amounts.kcal(t.kcal)} kcal · ${Amounts.grams(t.proteinG)} g protein"
    return if (n.floorHit) "All had lately; this one $ago · $numbers" else "Last had $ago · $numbers"
}
