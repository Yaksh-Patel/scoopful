package com.yaksh.thali

/**
 * How the app looks, beyond light and dark (chunk 38; scope in docs/brainstorming/appearance.md). Every default is
 * today's look, so nobody's app changes until they choose something. One pref key per knob ([Appearance.KEYS]), so a
 * backup carries them like any other setting. Looks (43) add theirs here.
 */
data class Appearance(
    val corners: Corners = Corners.ROUND,
    val cards: CardStyle = CardStyle.RAISED,
    val buttons: ButtonStyle = ButtonStyle.FILLED,
    val density: Density = Density.COMFORTABLE,
    val font: FontChoice = FontChoice.EXPRESSIVE,
    val motion: MotionChoice = MotionChoice.FULL,
    val haptics: Boolean = true,
    /** Colour (chunk 39): the accent, the surfaces for each theme, high contrast. */
    val palette: Palette = Palette.SAFFRON,
    /** Take the accent from the wallpaper, snapped to the nearest [Palette]; [palette] is kept for when it's off. */
    val matchWallpaper: Boolean = false,
    val light: SurfaceStyle = SurfaceStyle.WARM,
    val dark: SurfaceStyle = SurfaceStyle.DARK,
    val highContrast: Boolean = false,
    /** How the day is shown (chunk 40): the tracker's picture, what its big number counts, and the rows under it. */
    val tracker: Tracker = Tracker.RING,
    val headline: Headline = Headline.EATEN,
    val macros: MacroStyle = MacroStyle.TILES,
    /** The protein-goal track under the macros (only ever shown with a goal set). */
    val proteinTrack: Boolean = true,
    /** Fibre and cholesterol, under everything. */
    val extras: Boolean = true,
    /** Today's cards: their order and which are hidden (chunk 43). */
    val today: TodayLayout = TodayLayout(),
) {
    /** The look these knobs make, or null for a mix of one's own ("Custom"). */
    val preset: Preset? get() = Preset.entries.firstOrNull { it.applyTo(this) == this }

    /**
     * The knobs that differ from the defaults, for You's summary line: "Sharp corners · Plain font". A look stands for
     * its knobs ("Minimal look"); the rest (what's shown, accessibility, Today's layout) are named after it.
     */
    fun changes(): List<String> {
        val d = Appearance()
        val look = when (val p = preset) {
            Preset.THALI -> emptyList()
            null -> listOfNotNull(
                "${tracker.label} tracker".takeIf { tracker != d.tracker },
                "Wallpaper colour".takeIf { matchWallpaper },
                palette.label.takeIf { !matchWallpaper && palette != d.palette },
                light.label.takeIf { light != d.light },
                dark.label.takeIf { dark != d.dark },
                "${corners.label} corners".takeIf { corners != d.corners },
                "${cards.label} cards".takeIf { cards != d.cards },
                "${buttons.label} buttons".takeIf { buttons != d.buttons },
                density.label.takeIf { density != d.density },
                "${font.label} font".takeIf { font != d.font },
            )
            else -> listOf("${p.label} look")
        }
        return look + listOfNotNull(
            "Counts down".takeIf { headline == Headline.LEFT },
            "Macro bar".takeIf { macros == MacroStyle.BAR },
            "Macros hidden".takeIf { macros == MacroStyle.HIDDEN },
            "No protein track".takeIf { !proteinTrack },
            "No fibre row".takeIf { !extras },
            "High contrast".takeIf { highContrast },
            "${motion.label} motion".takeIf { motion != d.motion },
            "No haptics".takeIf { haptics != d.haptics },
            "Today rearranged".takeIf { today != d.today },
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
        const val PALETTE = "look_palette"
        const val WALLPAPER = "look_wallpaper"
        const val LIGHT = "look_light"
        const val DARK = "look_dark"
        const val CONTRAST = "look_contrast"
        const val TRACKER = "look_tracker"
        const val HEADLINE = "look_headline"
        const val MACROS = "look_macros"
        const val PROTEIN = "look_protein"
        const val EXTRAS = "look_extras"
        const val TODAY = "look_today"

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
                palette = enumOr(string(PALETTE), d.palette),
                matchWallpaper = boolean(WALLPAPER) ?: d.matchWallpaper,
                light = enumOr<SurfaceStyle>(string(LIGHT), d.light).takeIf { !it.dark } ?: d.light,
                dark = enumOr<SurfaceStyle>(string(DARK), d.dark).takeIf { it.dark } ?: d.dark,
                highContrast = boolean(CONTRAST) ?: d.highContrast,
                tracker = enumOr(string(TRACKER), d.tracker),
                headline = enumOr(string(HEADLINE), d.headline),
                macros = enumOr(string(MACROS), d.macros),
                proteinTrack = boolean(PROTEIN) ?: d.proteinTrack,
                extras = boolean(EXTRAS) ?: d.extras,
                today = TodayLayout.decode(string(TODAY)),
            )
        }

        /** What to store: every knob, as enum names. */
        fun write(a: Appearance): Map<String, Any> = mapOf(
            CORNERS to a.corners.name, CARDS to a.cards.name, BUTTONS to a.buttons.name, DENSITY to a.density.name,
            FONT to a.font.name, MOTION to a.motion.name, HAPTICS to a.haptics,
            PALETTE to a.palette.name, WALLPAPER to a.matchWallpaper, LIGHT to a.light.name, DARK to a.dark.name,
            CONTRAST to a.highContrast,
            TRACKER to a.tracker.name, HEADLINE to a.headline.name, MACROS to a.macros.name, PROTEIN to a.proteinTrack,
            EXTRAS to a.extras, TODAY to a.today.encode(),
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

/**
 * The accent's family (chunk 39). Numbers in ui/theme/Palettes.kt, generated and checked by tools/palette_check.py:
 * every one is contrast-checked on every surface and kept apart from the macros' violet, green and pink.
 */
enum class Palette(override val label: String) : Labelled {
    SAFFRON("Saffron"), HALDI("Haldi"), NEEL("Neel"), GERU("Geru"), MONO("Mono"),
}

/** The page and card tones: two light, three dark. */
enum class SurfaceStyle(override val label: String, val dark: Boolean) : Labelled {
    WARM("Warm paper", false), COOL("Cool white", false),
    DARK("Dark", true), BLACK("True black", true), DIM("Dim", true),
}

/**
 * The day's picture on Today (chunks 40–42). Every style shows the same figures ([com.yaksh.thali.ui.today.dayFigures])
 * and reads the same words aloud; only the picture changes. [macros]: the style draws the macros itself, so the
 * Macros rows under it are left out rather than said twice.
 */
enum class Tracker(override val label: String, val macros: Boolean = false) : Labelled {
    RING("Ring"), NUMBER("Big number"), BARS("Bars", macros = true), CALCULATOR("Calculator", macros = true),
    CONCENTRIC("Rings", macros = true), TIMELINE("Timeline"), PLATE("Plate", macros = true),
}

/** What the big number counts: up as the day is eaten, or down to what's left. */
enum class Headline(override val label: String) : Labelled { EATEN("Eaten"), LEFT("Left") }

/** The macros under the tracker: three tiles (today's), one bar split three ways, or not at all. */
enum class MacroStyle(override val label: String) : Labelled { TILES("Tiles"), BAR("Bar"), HIDDEN("Hidden") }

/**
 * Looks (chunk 43): one tap sets the tracker, colour and shape knobs together; anything changed after that makes the
 * look Custom ([Appearance.preset] is null). A look leaves alone what's personal rather than a style: high contrast,
 * motion and haptics, what the tracker shows (headline, macro rows, extra rows) and Today's layout.
 */
enum class Preset(
    override val label: String,
    val tracker: Tracker,
    val palette: Palette,
    val light: SurfaceStyle,
    val dark: SurfaceStyle,
    val corners: Corners,
    val cards: CardStyle,
    val buttons: ButtonStyle,
    val density: Density,
    val font: FontChoice,
) : Labelled {
    /** Today's look, every default. */
    THALI("Thali", Tracker.RING, Palette.SAFFRON, SurfaceStyle.WARM, SurfaceStyle.DARK, Corners.ROUND, CardStyle.RAISED, ButtonStyle.FILLED, Density.COMFORTABLE, FontChoice.EXPRESSIVE),
    /** The number and nothing else: ink on cool white, square, flat, plain type. */
    MINIMAL("Minimal", Tracker.NUMBER, Palette.MONO, SurfaceStyle.COOL, SurfaceStyle.DARK, Corners.SHARP, CardStyle.FLAT, ButtonStyle.OUTLINED, Density.COMFORTABLE, FontChoice.PLAIN),
    /** Bars on one scale, blue, outlined and tight, monospace figures. */
    DATA("Data", Tracker.BARS, Palette.NEEL, SurfaceStyle.COOL, SurfaceStyle.DIM, Corners.SOFT, CardStyle.OUTLINED, ButtonStyle.TONAL, Density.COMPACT, FontChoice.DIGITAL),
    /** Rings in haldi on true black, like a watch face at night. Picking it also turns the app's theme to Dark. */
    NIGHT("Night", Tracker.CONCENTRIC, Palette.HALDI, SurfaceStyle.WARM, SurfaceStyle.BLACK, Corners.ROUND, CardStyle.FLAT, ButtonStyle.FILLED, Density.COMFORTABLE, FontChoice.EXPRESSIVE),
    /** The thali plate in geru on warm paper. */
    PLATE("Plate", Tracker.PLATE, Palette.GERU, SurfaceStyle.WARM, SurfaceStyle.DARK, Corners.ROUND, CardStyle.RAISED, ButtonStyle.FILLED, Density.COMFORTABLE, FontChoice.EXPRESSIVE);

    fun applyTo(a: Appearance) = a.copy(
        tracker = tracker, palette = palette, matchWallpaper = false, light = light, dark = dark,
        corners = corners, cards = cards, buttons = buttons, density = density, font = font,
    )
}

/** Today's cards, in the order they can be arranged. The meal list can move but never hide: it's where a logged item is corrected. */
enum class TodayCard(override val label: String, val canHide: Boolean = true) : Labelled {
    HERO("The day"), NEXT("Next meal"), WATER("Water"), MEALS("Meals", canHide = false),
}

/**
 * Today's cards in the user's order, and the ones hidden. Stored as one string ("NEXT,HERO,-WATER,MEALS": a minus is
 * hidden) so a backup carries it like any setting. Reading forgives: unknown names are dropped, a card the string
 * doesn't name (one added by a later version) goes at the end, shown, and the meal list is never hidden.
 */
data class TodayLayout(val order: List<TodayCard> = TodayCard.entries, val hidden: Set<TodayCard> = emptySet()) {
    val shown: List<TodayCard> get() = order.filter { it !in hidden }

    fun encode(): String = order.joinToString(",") { if (it in hidden) "-${it.name}" else it.name }

    fun moved(card: TodayCard, to: Int): TodayLayout =
        copy(order = order.toMutableList().apply { remove(card); add(to.coerceIn(0, size), card) })

    fun showing(card: TodayCard, on: Boolean): TodayLayout =
        if (!card.canHide) this else copy(hidden = if (on) hidden - card else hidden + card)

    companion object {
        fun decode(s: String?): TodayLayout {
            if (s.isNullOrBlank()) return TodayLayout()
            val order = mutableListOf<TodayCard>()
            val hidden = mutableSetOf<TodayCard>()
            for (part in s.split(',')) {
                val name = part.trim().removePrefix("-")
                val card = TodayCard.entries.firstOrNull { it.name == name } ?: continue
                if (card in order) continue
                order += card
                if (part.trim().startsWith("-") && card.canHide) hidden += card
            }
            order += TodayCard.entries.filter { it !in order }
            return TodayLayout(order, hidden)
        }
    }
}
