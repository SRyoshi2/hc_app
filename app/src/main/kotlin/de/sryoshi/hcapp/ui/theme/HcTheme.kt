@file:OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)

package de.sryoshi.hcapp.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import de.sryoshi.hcapp.R

/**
 * Das neue Design von HomeCenter (0.93.1085 ff.: `home/static/css/hc_design.css` und die App-Dateien `health.css`, `kitchen.css`,
 * `oweme.css`, `aufgaben.css`, `downloads.css`, `appcenter.css`): Schriften Gabarito (Überschriften, Zahlen) und Figtree (Text),
 * runde Karten (26), Knöpfe als Pillen, je App ein getönter Grund mit eigener Farbe. Ändert sich das Web-Design, hier nachziehen.
 */
@Immutable
class HcFarben(
    /** Grund, Karte, zweite Karte (Eingabefelder, Gruppen), Text, gedämpfter Text, Linie. */
    val bg: Color, val card: Color, val card2: Color, val ink: Color, val muted: Color, val line: Color,
    /** Die Farbe der App (`--hd-app`), ihr Hover-Ton, die Schriftfarbe auf getöntem Grund (`--hd-app-ink`) und die getönte Fläche. */
    val app: Color, val appHover: Color, val appInk: Color, val appSoft: Color,
    /** Fläche des Kopfbands (`--he-hero`), leerer Teil von Balken und Ring (`--he-track`), heller Ton (`--he-bright`), Schrift auf der App-Farbe (`--he-on`). */
    val hero: Color, val track: Color, val bright: Color, val on: Color,
    /** Sonnengelb (Wichtiges) und Koralle (Überfälliges, Warnung), je Fläche und Schrift. */
    val sun: Color, val sunSoft: Color, val sunInk: Color, val coral: Color, val coralSoft: Color,
    val ok: Color, val warn: Color,
    /** Neun unterscheidbare Töne für Kategorien und Personen (`--hc-cat-1..9`). */
    val kategorien: List<Color>,
    val dunkel: Boolean,
) {
    /** Bisheriger Name: Die Fehlerfarbe der App ist die Koralle des Designs. */
    val accentInk: Color get() = coral
    val accent: Color get() = app
}

private fun c(hex: Long) = Color(0xFF000000 or hex)

private val KATEGORIEN_HELL = listOf<Long>(0xd97227, 0x3e86cc, 0xbe8b1e, 0xbc5271, 0x2f949d, 0x6079d4, 0x8261c2, 0xcc5f95, 0x7e8034).map(::c)
private val KATEGORIEN_DUNKEL = listOf<Long>(0xe89a5c, 0x6fa9e0, 0xdcac4a, 0xdb829a, 0x58b6be, 0x8b9fe4, 0xa78bda, 0xe086b4, 0xa9ab5c).map(::c)

/** Jede App hat ihr eigenes Farbset; die Bildschirme der Instanzverwaltung und der Startseite gehören zu HomeCenter (Graphit). */
enum class Welt { HOMECENTER, EINKAUF, REZEPTE, OWEME, HEALTH, DOWNLOADS, AUFGABEN, XPLORER }

/** Alle Werte eines Sets in einem Aufruf, damit helle und dunkle Variante nebeneinander lesbar bleiben. */
private fun farben(
    dunkel: Boolean,
    bg: Long, card: Long, card2: Long, ink: Long, muted: Long, line: Long,
    app: Long, hover: Long, appInk: Long, soft: Long, hero: Long, bright: Long, on: Long, track: Color,
) = HcFarben(
    bg = c(bg), card = c(card), card2 = c(card2), ink = c(ink), muted = c(muted), line = c(line),
    app = c(app), appHover = c(hover), appInk = c(appInk), appSoft = c(soft),
    hero = c(hero), track = track, bright = c(bright), on = c(on),
    sun = if (dunkel) c(0xffd36e) else c(0xffc94d), sunSoft = if (dunkel) c(0x3a3119) else c(0xfff0c7),
    sunInk = if (dunkel) c(0xffd36e) else c(0x6b4a00),
    coral = if (dunkel) c(0xff9a85) else c(0xb03a27), coralSoft = if (dunkel) c(0x3d221d) else c(0xfce3dc),
    ok = if (dunkel) c(0x2ea36b) else c(0x198754), warn = if (dunkel) c(0xd9a520) else c(0xb8860b),
    kategorien = if (dunkel) KATEGORIEN_DUNKEL else KATEGORIEN_HELL,
    dunkel = dunkel,
)

private fun alpha(farbe: Long, a: Float) = c(farbe).copy(alpha = a)

/** Das Farbset einer Welt in hell oder dunkel, nach den Token der Web-App. */
fun hcFarben(welt: Welt, dunkel: Boolean): HcFarben = when (welt) {
    // Startseite und App-Center: Graphit wie das Logo (appcenter.css, startseite.css)
    Welt.HOMECENTER -> if (!dunkel) farben(
        false, 0xf3f4f6, 0xffffff, 0xeceef2, 0x16181c, 0x5d6470, 0xe1e4ea,
        0x16181c, 0x2c3038, 0x16181c, 0xe4e6ec, 0xe4e6ec, 0xc9ccd6, 0xffffff, alpha(0x16181c, .12f),
    ) else farben(
        true, 0x0f1013, 0x1a1c21, 0x22252b, 0xeef0f3, 0xa3a9b4, 0x2c3038,
        0xeef0f3, 0xffffff, 0xeef0f3, 0x2a2d34, 0x1c1f25, 0x3a3f49, 0x16181c, alpha(0xeef0f3, .14f),
    )
    // Küche: Rezeptverwaltung und Einkaufsliste (kitchen.css)
    Welt.EINKAUF, Welt.REZEPTE -> if (!dunkel) farben(
        false, 0xf0f6f1, 0xffffff, 0xe6f1e8, 0x12301e, 0x50705c, 0xd2e6d7,
        0x2e7d4f, 0x256641, 0x276b44, 0xd7eedd, 0xcbebd3, 0x8ed3aa, 0xffffff, alpha(0x2e7d4f, .16f),
    ) else farben(
        true, 0x0b140e, 0x142118, 0x1b2c20, 0xe3f1e6, 0x93ad9a, 0x26392c,
        0x57b57c, 0x6fc491, 0x8ed3aa, 0x173a24, 0x12321e, 0x8ed3aa, 0x0e2416, alpha(0x8ed3aa, .16f),
    )
    // OweMe (oweme.css): das Kopfband ist auch im Hellen dunkles Petrol
    Welt.OWEME -> if (!dunkel) farben(
        false, 0xf1f5f4, 0xffffff, 0xe6eeec, 0x10282a, 0x4e6665, 0xd3e1df,
        0x1d5e5a, 0x164b48, 0x1d5e5a, 0xd6e8e5, 0x123a36, 0x8fd3c8, 0xffffff, alpha(0x1d5e5a, .14f),
    ) else farben(
        true, 0x0a1312, 0x121e1d, 0x182927, 0xe2efec, 0x93aaa6, 0x243734,
        0x55c0b2, 0x6fcdc0, 0x7fd3c7, 0x143330, 0x0f2d2a, 0x7fd3c7, 0x06201d, alpha(0x7fd3c7, .14f),
    )
    // Health (health.css)
    Welt.HEALTH -> if (!dunkel) farben(
        false, 0xeef6f4, 0xffffff, 0xe5f2ef, 0x10302b, 0x52706a, 0xd3e6e1,
        0x0f766e, 0x0b5e57, 0x0f766e, 0xd3efe9, 0xc9ece5, 0x5eead4, 0xffffff, alpha(0x0f766e, .16f),
    ) else farben(
        true, 0x0b1413, 0x14211f, 0x1b2c29, 0xe3f1ee, 0x93ada8, 0x263a36,
        0x2dd4bf, 0x5eead4, 0x5eead4, 0x163a34, 0x12322d, 0x5eead4, 0x06201d, alpha(0x5eead4, .16f),
    )
    // Download Center (downloads.css): Kupferorange
    Welt.DOWNLOADS -> if (!dunkel) farben(
        false, 0xfbf3ee, 0xffffff, 0xf6e8de, 0x2e1a10, 0x74594a, 0xefdccf,
        0xbf540e, 0xa3470b, 0xa5480c, 0xfbe3d2, 0xf8d9c3, 0xf2a874, 0xffffff, alpha(0xbf540e, .14f),
    ) else farben(
        true, 0x150e0a, 0x211710, 0x2b1f16, 0xf6ebe3, 0xb7a091, 0x3b2b20,
        0xf09257, 0xf4a672, 0xf6b083, 0x3b2214, 0x2f1c11, 0xf6b083, 0x2a1205, alpha(0xf6b083, .14f),
    )
    // Xplorer (xplorer.css): Meerblau
    Welt.XPLORER -> if (!dunkel) farben(
        false, 0xf1f5f9, 0xffffff, 0xe8eff6, 0x14212b, 0x5a6b79, 0xd9e3ec,
        0x1d6fa5, 0x175e8e, 0x175f8e, 0xdcebf6, 0xd3e4f2, 0x86b8dd, 0xffffff, alpha(0x1d6fa5, .14f),
    ) else farben(
        true, 0x0e151b, 0x16202a, 0x1e2a36, 0xe6eef5, 0x98a9b8, 0x2a3947,
        0x79b4e0, 0x93c4e9, 0x9ccaec, 0x172e42, 0x15293a, 0x4a86b3, 0x0c1a24, alpha(0x9ccaec, .14f),
    )
    // Aufgaben (aufgaben.css): Tannengrün
    Welt.AUFGABEN -> if (!dunkel) farben(
        false, 0xf2f7f3, 0xffffff, 0xe3efe6, 0x13261a, 0x536b5b, 0xd5e6da,
        0x2f7d4f, 0x256640, 0x276b43, 0xd9ecdf, 0xcfe6d6, 0x8fd0a6, 0xffffff, alpha(0x2f7d4f, .16f),
    ) else farben(
        true, 0x0b130e, 0x141f18, 0x1b2a20, 0xe6f2ea, 0x9bb4a3, 0x26382c,
        0x6cc48d, 0x85d1a1, 0x8fd8aa, 0x173323, 0x14291c, 0x8fd8aa, 0x08200f, alpha(0x8fd8aa, .16f),
    )
}

/**
 * Farbset einer App für Kopfzeile und Material. [kopf] ist das getönte Kopfband mit Schrift in [HcFarben.ink], [akzent] die
 * App-Farbe für Knöpfe, Links und Auswahl mit [onAkzent] darauf, [sekundaer] der Ton für Schrift auf getöntem Grund.
 */
@Immutable
class AppFarben(val kopf: Color, val onKopf: Color, val akzent: Color, val onAkzent: Color, val sekundaer: Color)

fun HcFarben.set(@Suppress("UNUSED_PARAMETER") welt: Welt): AppFarben =
    AppFarben(kopf = hero, onKopf = ink, akzent = app, onAkzent = on, sekundaer = appInk)

fun HcFarben.akzent(welt: Welt): Color = set(welt).akzent

/** Kopfzeile einer Welt: Hintergrund und Schriftfarbe. */
fun HcFarben.kopf(welt: Welt): Pair<Color, Color> = set(welt).let { it.kopf to it.onKopf }

/** Farbe einer Kategorie/Person: stabil je Name, wie im Web per Hash auf die neun Töne verteilt. */
fun HcFarben.kategorieFarbe(name: String): Color {
    if (name.isBlank()) return line
    return kategorien[(name.trim().lowercase().hashCode() and 0x7fffffff) % kategorien.size]
}

val LocalHcFarben = staticCompositionLocalOf { hcFarben(Welt.HOMECENTER, false) }

object Hc {
    val farben: HcFarben
        @Composable @ReadOnlyComposable get() = LocalHcFarben.current
}

// ── Schriften und Formen ────────────────────────────────────────────────

/** Figtree (Text) und Gabarito (Überschriften, Zahlen): variable Schriften aus `res/font`, unter OFL (siehe `docs/OFL-*.txt`). */
private fun variabel(res: Int, gewicht: FontWeight) = Font(res, gewicht, variationSettings = FontVariation.Settings(FontVariation.weight(gewicht.weight)))

val Figtree = FontFamily(
    variabel(R.font.figtree, FontWeight.Normal), variabel(R.font.figtree, FontWeight.Medium),
    variabel(R.font.figtree, FontWeight.SemiBold), variabel(R.font.figtree, FontWeight.Bold),
)

val Gabarito = FontFamily(
    variabel(R.font.gabarito, FontWeight.Normal), variabel(R.font.gabarito, FontWeight.Medium),
    variabel(R.font.gabarito, FontWeight.SemiBold), variabel(R.font.gabarito, FontWeight.Bold), variabel(R.font.gabarito, FontWeight.ExtraBold),
)

private val BASIS = Typography()

private val HcTypografie = Typography(
    displayLarge = BASIS.displayLarge.copy(fontFamily = Gabarito, fontWeight = FontWeight.Bold),
    displayMedium = BASIS.displayMedium.copy(fontFamily = Gabarito, fontWeight = FontWeight.Bold),
    displaySmall = BASIS.displaySmall.copy(fontFamily = Gabarito, fontWeight = FontWeight.Bold),
    headlineLarge = BASIS.headlineLarge.copy(fontFamily = Gabarito, fontWeight = FontWeight.Bold),
    headlineMedium = BASIS.headlineMedium.copy(fontFamily = Gabarito, fontWeight = FontWeight.Bold),
    headlineSmall = BASIS.headlineSmall.copy(fontFamily = Gabarito, fontWeight = FontWeight.Bold),
    titleLarge = BASIS.titleLarge.copy(fontFamily = Gabarito, fontWeight = FontWeight.Bold),
    titleMedium = BASIS.titleMedium.copy(fontFamily = Gabarito, fontWeight = FontWeight.SemiBold),
    titleSmall = BASIS.titleSmall.copy(fontFamily = Gabarito, fontWeight = FontWeight.SemiBold),
    bodyLarge = BASIS.bodyLarge.copy(fontFamily = Figtree),
    bodyMedium = BASIS.bodyMedium.copy(fontFamily = Figtree),
    bodySmall = BASIS.bodySmall.copy(fontFamily = Figtree),
    labelLarge = BASIS.labelLarge.copy(fontFamily = Figtree, fontWeight = FontWeight.SemiBold),
    labelMedium = BASIS.labelMedium.copy(fontFamily = Figtree, fontWeight = FontWeight.SemiBold),
    labelSmall = BASIS.labelSmall.copy(fontFamily = Figtree, fontWeight = FontWeight.SemiBold),
)

/** Karten 26, kleine Fenster und Menüs 16, Eingabefelder 14, Chips als Pillen; Knöpfe sind in Material 3 schon Pillen. */
private val HcFormen = Shapes(
    extraSmall = RoundedCornerShape(14.dp),
    small = RoundedCornerShape(50),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun HcTheme(welt: Welt, dunkel: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val f = hcFarben(welt, dunkel)
    val set = f.set(welt)
    // Material verlangt deckende Container: die getönte Fläche (--hd-app-soft) ist bereits deckend.
    val soft = f.appSoft

    val schema = (if (dunkel) darkColorScheme() else lightColorScheme()).copy(
        primary = set.akzent, onPrimary = set.onAkzent,
        primaryContainer = soft, onPrimaryContainer = f.ink,
        // Ausgewählte Chips, Schalter u. Ä. nehmen `secondaryContainer`: sonst bliebe dort das Standard-Violett.
        secondary = set.akzent, onSecondary = set.onAkzent,
        secondaryContainer = soft, onSecondaryContainer = f.appInk,
        tertiary = set.sekundaer,
        background = f.bg, onBackground = f.ink,
        surface = f.card, onSurface = f.ink,
        surfaceVariant = f.card2, onSurfaceVariant = f.muted,
        surfaceContainer = f.card, surfaceContainerHigh = f.card, surfaceContainerHighest = f.card2,
        outline = f.line, outlineVariant = f.line,
        error = f.coral, onError = if (dunkel) c(0x1c0b07) else Color.White,
    )

    // Symbole der Statusleiste: dunkel auf heller Kopfzeile, hell auf dunkler.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val fenster = (view.context as? Activity)?.window
            if (fenster != null) WindowCompat.getInsetsController(fenster, view).isAppearanceLightStatusBars = set.kopf.luminance() > 0.5f
        }
    }

    CompositionLocalProvider(LocalHcFarben provides f) {
        MaterialTheme(colorScheme = schema, typography = HcTypografie, shapes = HcFormen, content = content)
    }
}
