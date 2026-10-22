package com.yaksh.thali.ui

import androidx.compose.foundation.BorderStroke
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
    Surface(
        onClick = onClick,
        modifier = Modifier.semantics { this.selected = selected; role = Role.RadioButton },
        shape = RoundedCornerShape(12.dp),
        color = if (selected) Thali.accentWash else Thali.surfaceEdge,
        border = if (selected) BorderStroke(1.5.dp, Thali.accent) else null,
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = if (selected) Thali.accentText else Thali.textPrimary)
            note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Thali.textSecondary) }
        }
    }
}
