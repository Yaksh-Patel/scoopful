"""The app's colours (chunk 39): every accent palette x surface variant x contrast, checked, then written to Kotlin.

    python3 -I tools/palette_check.py            # check every combination; exit 1 on any FAIL
    python3 -I tools/palette_check.py --write    # check, then (only if all pass) write ui/theme/Palettes.kt

The tables below are the source: Palettes.kt is generated, edit here. The maths is the dataviz skill's validator
(WCAG contrast, OKLab, Machado 2009 CVD at severity 1.0), ported so the repo doesn't depend on the skill's path;
`--selftest` checks the port against numbers the Node validator printed.

What a combination must pass (light/dark x normal/high contrast):
  text      textPrimary and textSecondary >= 4.5:1 on surface, raised and edge (7:1 on surface/raised in high contrast)
  accent    marks >= 3:1 on surface and raised (WCAG's non-text ratio; high contrast keeps the same marks: a deeper
            accent at 4.5:1 lands on carbs' green for protan/deutan readers, a saturated one most of all)
  accentTxt >= 4.5:1 on surface, raised and the wash (7:1 on surface/raised in high contrast)
  button    onAccentFill >= 4.5:1 on accentFill; in high contrast the fill also >= 3:1 on the surface
  ring      [accentDim, accent] read as a ramp: monotone OKLCH L, delta L >= 0.06, light end >= 2:1 on raised,
            one hue (except Mono, which has none)
  macros    protein, carbs, fat >= 3:1 on surface and raised (they're fixed; new surfaces must suit them)
  clash     the accent and the fill stay apart from every macro: normal-vision delta E >= 15, and under protan
            and deutan >= 8 (the validator's CVD target), so a ring or button never reads as a macro's mark. In high
            contrast the button is the deep text colour with its label on it; it's checked as text, not as a mark
  error     is accentText (owner, 2026-12-22: no red, even on an invalid field), so >= 4.5:1 on surface, raised and
            the wash (7:1 in high contrast) as above; an invalid field's border is that colour too
  bars      a filled bar or arc never touches the edge-colour track: a 2 dp gap in the card colour separates them
            (Kit.BAR_GAP), so a fill is read against surface/raised, which the accent, ring and macro checks cover
  material  Theme.kt's Material scheme, for components left on their defaults: onPrimary (the surface) >= 4.5:1 on
            primary (accentText): the time picker's selected hour, a default checkbox's tick; primary as a mark
            (the time picker's hand) >= 3:1 on surfaceContainerHighest (the edge); inversePrimary (this palette's
            accentText in the other theme) >= 4.5:1 on inverseSurface (textPrimary): a snackbar's action. outline is
            textSecondary in both themes (field borders, a switch's off thumb), so the text checks cover it
"""
import functools, math, os, re, sys

# ---- maths (validate_palette.js) ----------------------------------------------------------------------------------
MACHADO = {
    "protan": [[0.152286, 1.052583, -0.204868], [0.114503, 0.786281, 0.099216], [-0.003882, -0.048116, 1.051998]],
    "deutan": [[0.367322, 0.860646, -0.227968], [0.280085, 0.672501, 0.047413], [-0.011820, 0.042940, 0.968881]],
}


def srgb(h):
    h = h.lstrip("#")
    return [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)]


def s2lin(c): return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4
def lin2s(c): c = min(1, max(0, c)); return 12.92 * c if c <= 0.0031308 else 1.055 * c ** (1 / 2.4) - 0.055
def lin(h): return [s2lin(c) for c in srgb(h)]


def rel_lum(h):
    r, g, b = lin(h)
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def contrast(a, b):
    hi, lo = sorted([rel_lum(a), rel_lum(b)], reverse=True)
    return (hi + 0.05) / (lo + 0.05)


def oklab_lin(rgb):
    r, g, b = rgb
    l = (0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b) ** (1 / 3)
    m = (0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b) ** (1 / 3)
    s = (0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b) ** (1 / 3)
    return [0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
            1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s]


def oklab(h): return oklab_lin(lin(h))
def oklch(h): L, a, b = oklab(h); return L, math.hypot(a, b), (math.degrees(math.atan2(b, a)) + 360) % 360


def simulate(h, kind):
    r, g, b = lin(h)
    return [min(1, max(0, m[0] * r + m[1] * g + m[2] * b)) for m in MACHADO[kind]]


def delta_e(h1, h2, kind=None):
    a = oklab_lin(simulate(h1, kind) if kind else lin(h1))
    b = oklab_lin(simulate(h2, kind) if kind else lin(h2))
    return 100 * math.dist(a, b)


def from_oklab(L, a, b):
    l = (L + 0.3963377774 * a + 0.2158037573 * b) ** 3
    m = (L - 0.1055613458 * a - 0.0638541728 * b) ** 3
    s = (L - 0.0894841775 * a - 1.2914855480 * b) ** 3
    rgb = [4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
           -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
           -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s]
    return "#" + "".join(f"{round(lin2s(c) * 255):02X}" for c in rgb)


def darken_to(h, bg, ratio):
    """Lower OKLab L (hue and chroma kept) in small steps until h reaches [ratio] on [bg]."""
    L, a, b = oklab(h)
    while contrast(from_oklab(L, a, b), bg) < ratio and L > 0.05:
        L -= 0.005
    return from_oklab(L, a, b)


# ---- the tables ---------------------------------------------------------------------------------------------------
# Surfaces: surface, raised, edge, textPrimary, textSecondary. Light ones first, then dark.
SURFACES = {
    # (variant, high contrast)
    ("WARM", False): ["#FAF8F4", "#F1EDE6", "#E6E1D8", "#1C1A17", "#625D55"],   # today's light
    ("COOL", False): ["#F8F9FB", "#EEF1F5", "#E2E6EC", "#15181D", "#59606B"],
    ("DARK", False): ["#0B0B0D", "#16161A", "#26262C", "#F2F0EC", "#9A9790"],   # today's dark
    ("BLACK", False): ["#000000", "#0F0F11", "#222226", "#F2F0EC", "#9A9790"],
    ("DIM", False): ["#1E1C1A", "#282523", "#3A3633", "#F2F0EC", "#ADA8A0"],
    # High contrast: stronger edges and secondary text, the surfaces themselves unchanged.
    ("WARM", True): ["#FAF8F4", "#F1EDE6", "#D9D2C6", "#14120F", "#45413B"],
    ("COOL", True): ["#F8F9FB", "#EEF1F5", "#D5DBE3", "#0F1216", "#3F4650"],
    ("DARK", True): ["#0B0B0D", "#16161A", "#34343C", "#FFFFFF", "#C4C1BA"],
    ("BLACK", True): ["#000000", "#0F0F11", "#2E2E34", "#FFFFFF", "#C4C1BA"],
    ("DIM", True): ["#1E1C1A", "#282523", "#46413D", "#FFFFFF", "#D0CBC3"],
}
LIGHT_VARIANTS, DARK_VARIANTS = ["WARM", "COOL"], ["DARK", "BLACK", "DIM"]

# Accents: accent (marks), accentText, accentFill, onAccentFill, accentDim (the ring's quiet end), accentWash.
# Saffron is today's, by hand (chunk 11). The others give a hue, a fill, the text on it and a wash; the marks, the
# accent text and the ring's quiet end are solved for (solve_accent): the lightest colour of that hue (light mode)
# or the darkest (dark) that clears the contrast rules and stays apart from every macro. So Geru is a deep brick in
# light, and nothing here is tuned by eye.
SAFFRON = {
    "light": ["#B06900", "#8F5200", "#FFA424", "#1C1A17", "#E08C00", "#FBE7C6"],
    "dark": ["#FFA424", "#FFA424", "#FFA424", "#0B0B0D", "#C97A12", "#2A1E0C"],
}
SPECS = {
    # palette: {mode: (OKLCH hue of the marks, max chroma, fill, onFill, wash, how far the hue may drift)}
    # The drift is kept small so the palettes stay apart: given room, everything in light mode solves to amber.
    "HALDI": {"light": (95, 0.13, "#F2C12E", "#1C1A17", "#F8EDC4", 8), "dark": (92, 0.15, "#F5C842", "#0B0B0D", "#2A230C", 8)},
    "NEEL": {"light": (232, 0.12, "#4FB3D9", "#0F1216", "#D9EEF6", 10), "dark": (222, 0.12, "#5CC3E6", "#0B0B0D", "#0C2129", 10)},
    "GERU": {"light": (35, 0.14, "#E9A88A", "#1C1A17", "#F8E0D5", 8), "dark": (45, 0.12, "#EFA07F", "#0B0B0D", "#2B1912", 8)},
    "MONO": {"light": (80, 0.008, "#2B2925", "#FAF8F4", "#E6E1D8", 0), "dark": (80, 0.008, "#ECE9E4", "#0B0B0D", "#2A2A30", 0)},
}
PALETTES = ["SAFFRON", "HALDI", "NEEL", "GERU", "MONO"]

MACROS = {"light": {"protein": "#6250D6", "carbs": "#006300", "fat": "#D55181"},
          "dark": {"protein": "#9085E9", "carbs": "#008300", "fat": "#D55181"}}


def lch(L, C, H):
    """An sRGB hex for OKLCH (L, C, H), or None if it's outside sRGB."""
    hx = from_oklab(L, C * math.cos(math.radians(H)), C * math.sin(math.radians(H)))
    L2, C2, _ = oklch(hx)
    return hx if abs(L2 - L) < 0.004 and abs(C2 - C) < 0.004 else None


def clash_free(h, mode, hc=False):
    return all(delta_e(h, m) >= 15 and min(delta_e(h, m, k) for k in ("protan", "deutan")) >= 8 for m in MACROS[mode].values())


def bgs(mode, hc):
    variants = LIGHT_VARIANTS if mode == "light" else DARK_VARIANTS
    return [c for v in variants for c in SURFACES[(v, hc)][:2]]   # every surface and raised tone of that mode


def solve(H, cmax, target, mode, ratio, hc, drift=20):
    floor = 0.35 if hc else 0.6   # high contrast: readable first, so it may be duller
    """The colour of hue H nearest (OKLab) to [target] (the palette's fill) that is >= ratio on every surface of the
    mode and apart from the macros, never below 60% of the palette's chroma (35% in high contrast): a palette stays itself, it gets darker
    or lighter rather than grey (Mono, chroma ~0, is grey anyway). The hue may drift 20 degrees where the exact one
    has no room (a dark enough gold is olive); nearness to the fill keeps the drift as small as it can be."""
    if min(contrast(target, b) for b in bgs(mode, hc)) >= ratio and clash_free(target, mode, hc):
        return target   # the fill itself will do (most dark modes): the ring and the button are one colour
    want = oklab(target)
    best = None
    for Li in range(200, 960, 5):
        for Ci in range(int(cmax * floor * 1000), int(cmax * 1000) + 1, 5):
          for dH in sorted(range(-drift, drift + 1), key=abs):
            hx = lch(Li / 1000, Ci / 1000, H + dH)
            if not hx or min(contrast(hx, b) for b in bgs(mode, hc)) < ratio or not clash_free(hx, mode, hc):
                continue
            d = math.dist(oklab(hx), want)
            if best is None or d < best[0]:
                best = (d, hx)
    if best is None:
        raise SystemExit(f"no colour of hue {H} passes for {mode} at {ratio}:1")
    return best[1]


def quieter(accent, mode, hc):
    """The ring's quiet end: the accent's hue, 0.08 lighter (light) or darker (dark) in OKLCH L, still >= 2:1."""
    L, C, H = oklch(accent)
    for k in range(16, 41):
        cand = lch(L + k * 0.005 if mode == "light" else L - k * 0.005, C * (0.9 if mode == "light" else 0.75), H) \
            or lch(L + k * 0.005 if mode == "light" else L - k * 0.005, C * 0.6, H)
        if cand and min(contrast(cand, b) for b in bgs(mode, hc)) >= 2.0:
            return cand
    raise SystemExit(f"no quiet end for {accent}")


def adjust_to(h, ratio, mode, hc):
    """Move h's OKLCH L away from the surfaces (darker in light, lighter in dark) until >= ratio on all of them."""
    L, C, H = oklch(h)
    while True:
        cand = lch(L, C, H) or lch(L, C * 0.8, H) or from_oklab(L, C * math.cos(math.radians(H)), C * math.sin(math.radians(H)))
        if min(contrast(cand, b) for b in bgs(mode, hc)) >= ratio:
            return cand
        L += -0.005 if mode == "light" else 0.005


@functools.lru_cache(maxsize=None)
def accents(p, mode, hc):
    if hc:
        return high_contrast(p, mode)
    if p == "SAFFRON":
        return tuple(SAFFRON[mode])
    H, cmax, fill, on, wash, drift = SPECS[p][mode]
    accent = solve(H, cmax, fill, mode, 3.0, False, drift)
    text = adjust_to(accent, 4.5, mode, False)
    while contrast(text, wash) < 4.5:
        text = adjust_to(text, contrast(text, bgs(mode, False)[0]) + 0.1, mode, False)
    return (accent, text, fill, on, quieter(accent, mode, False), wash)


def high_contrast(p, mode):
    """The normal marks and ring; text deepened to 7:1 (and 4.5:1 on the neutral wash, the surface edge); in light the
    button becomes that deep text colour with white on it, so it stands out from the page; dark buttons already do."""
    accent, text, fill, on, dim, _ = accents(p, mode, False)
    edges = [SURFACES[(v, True)][2] for v in (LIGHT_VARIANTS if mode == "light" else DARK_VARIANTS)]
    text = adjust_to(text, 7.0, mode, True)
    while min(contrast(text, e) for e in edges) < 4.5:
        text = adjust_to(text, min(contrast(text, b) for b in bgs(mode, True)) + 0.1, mode, True)
    if mode == "light":
        fill, on = text, "#FFFFFF"
    return (accent, text, fill, on, dim, None)


# ---- checks -------------------------------------------------------------------------------------------------------
def combo(p, variant, hc):
    mode = "light" if variant in LIGHT_VARIANTS else "dark"
    surface, raised, edge, ink, ink2 = SURFACES[(variant, hc)]
    accent, text, fill, on, dim, wash = accents(p, mode, hc)
    wash = wash or edge
    return dict(mode=mode, surface=surface, raised=raised, edge=edge, ink=ink, ink2=ink2, accent=accent, text=text,
                fill=fill, on=on, dim=dim, wash=wash, **MACROS[mode], error=text)


def check(p, variant, hc):
    c = combo(p, variant, hc)
    fails = []

    def need(what, fg, bg, ratio):
        r = contrast(c[fg], c[bg])
        if r < ratio - 1e-9:
            fails.append(f"{what}: {fg} {c[fg]} on {bg} {c[bg]} = {r:.2f}:1 < {ratio}")

    text_ratio = 7.0 if hc else 4.5
    for bg in ("surface", "raised"):
        need("text", "ink", bg, text_ratio)
        need("text", "ink2", bg, text_ratio)
        need("marks", "accent", bg, 3.0)
        need("accent text", "text", bg, text_ratio)
        for m in ("protein", "carbs", "fat"):
            need("macro", m, bg, 3.0)
        need("error", "error", bg, 4.5)
    need("text on edge", "ink", "edge", 4.5)
    need("text on edge", "ink2", "edge", 4.5)
    need("accent text on wash", "text", "wash", 4.5)
    need("button text", "on", "fill", 4.5)
    if hc:
        need("button edge", "fill", "surface", 3.0)

    # Material's own roles (Theme.kt scheme()), for components on their default colours.
    need("material onPrimary on primary", "surface", "text", 4.5)
    need("material primary mark on edge", "text", "edge", 3.0)
    inverse = accents(p, "dark" if c["mode"] == "light" else "light", hc)[1]
    r = contrast(inverse, c["ink"])
    if r < 4.5 - 1e-9:
        fails.append(f"inverse: other theme's accentText {inverse} on inverseSurface (ink) {c['ink']} = {r:.2f}:1 < 4.5")

    # The ring as an ordinal ramp: quiet end -> accent.
    (Ld, _, hd), (La, _, ha) = oklch(c["dim"]), oklch(c["accent"])
    if abs(La - Ld) < 0.06:
        fails.append(f"ring: dim {c['dim']} and accent {c['accent']} only delta L {abs(La - Ld):.3f} apart")
    light_end = c["dim"] if c["mode"] == "light" else c["accent"]   # the paler one on its surface
    if c["mode"] == "light" and contrast(light_end, c["raised"]) < 2.0:
        fails.append(f"ring: quiet end {light_end} {contrast(light_end, c['raised']):.2f}:1 on raised < 2")
    if c["mode"] == "dark" and contrast(c["dim"], c["raised"]) < 2.0:
        fails.append(f"ring: quiet end {c['dim']} {contrast(c['dim'], c['raised']):.2f}:1 on raised < 2")
    spread = min(abs(ha - hd), 360 - abs(ha - hd))
    if p != "MONO" and spread > 40:
        fails.append(f"ring: hue spread {spread:.0f} deg > 40")

    # The accent is not a macro.
    for key in (("accent",) if hc else ("accent", "fill")):
        for m in ("protein", "carbs", "fat"):
            n = delta_e(c[key], c[m])
            cvd = min(delta_e(c[key], c[m], k) for k in ("protan", "deutan"))
            if n < 15 or cvd < 8:
                fails.append(f"clash: {key} {c[key]} vs {m} {c[m]}: normal {n:.1f}, CVD {cvd:.1f}")
    return c, fails


def selftest():
    """The port against what validate_palette.js printed for the same pairs (2026-11-13): min(protan, deutan) delta E,
    normal delta E, both x100 in OKLab, to one decimal."""
    js = {("#8F5200", "#006300"): (0.1, 18.1), ("#3592BD", "#D55181"): (11.0, 25.2),
          ("#602823", "#D55181"): (23.7, 28.7), ("#AA8304", "#006300"): (14.9, 23.5)}
    for (a, b), (cvd, normal) in js.items():
        got = (round(min(delta_e(a, b, k) for k in ("protan", "deutan")), 1), round(delta_e(a, b), 1))
        assert got == (cvd, normal), (a, b, got)
    assert round(contrast("#FFA424", "#FAF8F4"), 1) == 1.9   # Theme.kt's note on saffron as text
    # Theme.kt keeps its own copy of the fixed colours (protein, carbs, fat): they must be the ones checked here.
    theme = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "..",
                              "app/src/main/java/com/yaksh/thali/ui/theme/Theme.kt")).read()
    for name, mode in (("DARK_MARKS", "dark"), ("LIGHT_MARKS", "light")):
        line = next(l for l in theme.splitlines() if f"val {name} =" in l)
        got = ["#" + h.upper() for h in re.findall(r"Color\(0xFF([0-9A-Fa-f]{6})\)", line)]
        want = [MACROS[mode][m] for m in ("protein", "carbs", "fat")]
        assert got == want, (name, got, want)
    assert "error = a[1]!!" in theme, "Theme.kt's error must be the palette's accentText (checked as such here)"
    print("selftest ok")


def kotlin(table):
    def col(h): return f"Color(0xFF{h.lstrip('#').upper()})"
    out = ["// GENERATED by tools/palette_check.py --write. Edit the tables there and re-run; never by hand.",
           "package com.yaksh.thali.ui.theme", "", "import androidx.compose.ui.graphics.Color",
           "import com.yaksh.thali.Palette", "import com.yaksh.thali.SurfaceStyle", "",
           "/** surface, surfaceRaised, surfaceEdge, textPrimary, textSecondary for a [SurfaceStyle], normal or high contrast. */",
           "internal fun surfaces(style: SurfaceStyle, high: Boolean): List<Color> = when (style) {"]
    for v in LIGHT_VARIANTS + DARK_VARIANTS:
        n, h = (", ".join(col(x) for x in SURFACES[(v, hc)]) for hc in (False, True))
        out.append(f"    SurfaceStyle.{v} -> if (high) listOf({h}) else listOf({n})")
    out += ["}", "",
            "/** accent, accentText, accentFill, onAccentFill, accentDim, accentWash (null: the surface edge, high contrast). */",
            "internal fun accents(palette: Palette, dark: Boolean, high: Boolean): List<Color?> = when (palette) {"]
    for p in PALETTES:
        parts = []
        for mode in ("light", "dark"):
            for hc in (False, True):
                parts.append("listOf(" + ", ".join("null" if x is None else col(x) for x in accents(p, mode, hc)) + ")")
        out.append(f"    Palette.{p} -> if (dark) {{ if (high) {parts[3]} else {parts[2]} }} else {{ if (high) {parts[1]} else {parts[0]} }}")
    out += ["}", "",
            "/** Each palette's hue as designed (OKLCH), for snapping a wallpaper colour to the nearest (Match wallpaper). */",
            "internal val PALETTE_HUES: Map<Palette, Float?> = mapOf("]
    for p in PALETTES:
        H = oklch(SAFFRON["light"][2])[2] if p == "SAFFRON" else SPECS[p]["light"][0]
        out.append(f"    Palette.{p} to " + ("null" if p == "MONO" else f"{H:.1f}f") + ",")
    out += [")", ""]
    return "\n".join(out)


if __name__ == "__main__":
    if "--selftest" in sys.argv:
        selftest(); sys.exit(0)
    bad = 0
    for p in PALETTES:
        for v in LIGHT_VARIANTS + DARK_VARIANTS:
            for hc in (False, True):
                _, fails = check(p, v, hc)
                tag = f"{p:8} {v:6} {'high' if hc else 'normal'}"
                if fails:
                    bad += 1
                    print(f"FAIL {tag}")
                    for f in fails:
                        print("     ", f)
                elif "-v" in sys.argv:
                    print(f"ok   {tag}")
    total = len(PALETTES) * 5 * 2
    print(f"{total - bad}/{total} combinations pass")
    if bad:
        sys.exit(1)
    if "--write" in sys.argv:
        here = os.path.dirname(os.path.abspath(__file__))
        path = os.path.join(here, "..", "app/src/main/java/com/yaksh/thali/ui/theme/Palettes.kt")
        open(path, "w").write(kotlin(None))
        print("wrote", os.path.normpath(path))
