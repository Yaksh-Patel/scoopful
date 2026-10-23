package com.yaksh.thali.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Icons drawn for this app. Everything else comes from material-icons-extended (Rounded) since the
 * chunk 17 redesign. Tinted by the Icon that draws them.
 */
object ThaliIcons {
    /** Drawn for this app (not Material): a barcode in a viewfinder's corners. */
    val Barcode = icon(
        "Barcode",
        "M2,2h5v2H4v3H2zM17,2h5v5h-2V4h-3zM2,17h2v3h3v2H2zM20,17h2v5h-5v-2h3z" +
            "M6,7h1.5v10H6zM8.5,7h1v10h-1zM10.5,7h2v10h-2zM13.5,7h1v10h-1zM15.5,7h1v10h-1zM17,7h1v10h-1z",
    )

    private fun icon(name: String, path: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(PathParser().parsePathString(path).toNodes(), fill = SolidColor(Color.Black))
        .build()
}
