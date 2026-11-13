package com.yaksh.thali

/**
 * How the app looks, beyond light and dark (chunk 38; scope in docs/brainstorming/appearance.md). Every default is
 * today's look, so nobody's app changes until they choose something. One pref key per knob ([Appearance.KEYS]), so a
 * backup carries them like any other setting. Colour (39), tracker styles (40–42) and looks (43) add their knobs here.
 */
data class Appearance(
    val corners: Corners = Corners.ROUND,
    val cards: CardStyle = CardStyle.RAISED,
    val buttons: ButtonStyle = ButtonStyle.FILLED,
    val density: Density = Density.COMFORTABLE,
    val font: FontChoice = FontChoice.EXPRESSIVE,
    val motion: MotionChoice = MotionChoice.FULL,
    val haptics: Boolean = true,
) {
    /** The knobs that differ from the defaults, for You's summary line: "Sharp corners · Plain font". */
    fun changes(): List<String> {
        val d = Appearance()
        return listOfNotNull(
            "${corners.label} corners".takeIf { corners != d.corners },
            "${cards.label} cards".takeIf { cards != d.cards },
            "${buttons.label} buttons".takeIf { buttons != d.buttons },
            density.label.takeIf { density != d.density },
            "${font.label} font".takeIf { font != d.font },
            "${motion.label} motion".takeIf { motion != d.motion },
            "No haptics".takeIf { haptics != d.haptics },
        )
    }

    companion object {
        const val CORNERS = "look_corners"
        const val CARDS = "look_cards"
        const val BUTTONS = "look_buttons"
        const val DENSITY = "look_density"
        const val FONT = "look_font"
        const val MOTION = "look_motion"
        const val HAPTICS = "look_haptics"

        /** Reads what's stored; a missing or unknown value (a newer backup, say) is the default. */
        fun read(string: (String) -> String?, boolean: (String) -> Boolean?): Appearance {
            val d = Appearance()
            return Appearance(
                corners = enumOr(string(CORNERS), d.corners),
                cards = enumOr(string(CARDS), d.cards),
                buttons = enumOr(string(BUTTONS), d.buttons),
                density = enumOr(string(DENSITY), d.density),
                font = enumOr(string(FONT), d.font),
                motion = enumOr(string(MOTION), d.motion),
                haptics = boolean(HAPTICS) ?: d.haptics,
            )
        }

        /** What to store: every knob, as enum names. */
        fun write(a: Appearance): Map<String, Any> = mapOf(
            CORNERS to a.corners.name, CARDS to a.cards.name, BUTTONS to a.buttons.name, DENSITY to a.density.name,
            FONT to a.font.name, MOTION to a.motion.name, HAPTICS to a.haptics,
        )

        private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
            name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default
    }
}

/** Every option a knob has carries the word the Appearance page shows. */
interface Labelled { val label: String }

enum class Corners(override val label: String) : Labelled { ROUND("Round"), SOFT("Soft"), SHARP("Sharp") }

/** Raised: a soft shadow in light, a hairline in dark (today's). Outlined: a hairline in both. Flat: tone only. */
enum class CardStyle(override val label: String) : Labelled { RAISED("Raised"), OUTLINED("Outlined"), FLAT("Flat") }

/** The main action buttons: saffron fill (today's), a soft wash, or an outline. */
enum class ButtonStyle(override val label: String) : Labelled { FILLED("Filled"), TONAL("Tonal"), OUTLINED("Outlined") }

enum class Density(override val label: String) : Labelled { COMFORTABLE("Comfortable"), COMPACT("Compact") }

/** Expressive: Bricolage titles and numbers (today's). Plain: Jakarta for everything. Digital: monospace numbers. */
enum class FontChoice(override val label: String) : Labelled { EXPRESSIVE("Expressive"), PLAIN("Plain"), DIGITAL("Digital") }

/** Calm: no bounce, no count-ups, no loops; what the phone's "Remove animations" also turns on. */
enum class MotionChoice(override val label: String) : Labelled { FULL("Full"), CALM("Calm") }
