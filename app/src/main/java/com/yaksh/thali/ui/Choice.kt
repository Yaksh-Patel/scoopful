package com.yaksh.thali.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yaksh.thali.ui.theme.Thali

/** One option in a row of them (measure, size, meal, theme), with an optional note under it. */
@Composable
fun Choice(selected: Boolean, label: String, note: String?, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val fill by animateColorAsState(if (selected) Thali.accentWash else Thali.surfaceEdge, label = "choice fill")
    val edge by animateColorAsState(if (selected) Thali.accent else Thali.surfaceEdge, label = "choice edge")
    val ink by animateColorAsState(if (selected) Thali.accentText else Thali.textPrimary, label = "choice ink")
    Surface(
        onClick = onClick,
        interactionSource = source,
        modifier = Modifier.pressScale(source).semantics { this.selected = selected; role = Role.RadioButton },
        shape = RoundedCornerShape(14.dp),
        color = fill,
        border = BorderStroke(1.5.dp, edge),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 9.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = ink)
            note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary) }
        }
    }
}
