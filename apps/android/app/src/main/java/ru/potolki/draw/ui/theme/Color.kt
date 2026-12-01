package ru.potolki.draw.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * The one place colours are written down. Screens never use a literal `Color(...)`, so a palette
 * change lands everywhere at once. Values are fixed by
 * `docs/design/ui-redesign-spec.md` §3.1 and checked by `ThemeContrastTest`.
 */
internal object Palette {

    /** A palette row: the tokens Material needs plus the canvas and pill colours it has no slot for. */
    data class Tokens(
        val background: Long,
        val surface: Long,
        val surfaceVariant: Long,
        /** Мягкая пастельная подложка для чередования строк таблиц. */
        val zebra: Long,
        val outline: Long,
        val onSurface: Long,
        val onSurfaceVariant: Long,
        val primary: Long,
        val onPrimary: Long,
        val primaryContainer: Long,
        val onPrimaryContainer: Long,
        val error: Long,
        val onError: Long,
        val canvasPaper: Long,
        val canvasGrid: Long,
        val canvasGridMajor: Long,
        val canvasInk: Long,
        val canvasOutline: Long,
        val canvasFocus: Long,
        val canvasDiagonal: Long,
        val canvasSeam: Long,
        val canvasObject: Long,
    )

    val Light = Tokens(
        background = 0xFFF2F3F1,
        surface = 0xFFFFFFFF,
        surfaceVariant = 0xFFE8EAE6,
        zebra = 0xFFEDF2F1,
        outline = 0xFFC9CDC7,
        onSurface = 0xFF1A1D1B,
        onSurfaceVariant = 0xFF575E58,
        primary = 0xFF0E6E7A,
        onPrimary = 0xFFFFFFFF,
        primaryContainer = 0xFFCFE7E9,
        onPrimaryContainer = 0xFF00343A,
        error = 0xFFB3261E,
        onError = 0xFFFFFFFF,
        canvasPaper = 0xFFFAFBFA,
        canvasGrid = 0xFFE7ECEA,
        canvasGridMajor = 0xFFD7E0DC,
        canvasInk = 0xFF12373D,
        canvasOutline = 0xFF0E6E7A,
        canvasFocus = 0xFFB64E2E,
        canvasDiagonal = 0xFF62639A,
        canvasSeam = 0xFFAB5B29,
        canvasObject = 0xFF376998,
    )

    val Dark = Tokens(
        background = 0xFF0E1110,
        surface = 0xFF181C1B,
        surfaceVariant = 0xFF222826,
        zebra = 0xFF1C2221,
        outline = 0xFF39423F,
        onSurface = 0xFFE6EAE7,
        onSurfaceVariant = 0xFFA3ACA6,
        primary = 0xFF5FC8CE,
        onPrimary = 0xFF00363B,
        primaryContainer = 0xFF084850,
        onPrimaryContainer = 0xFFB8ECEF,
        error = 0xFFF2B8B5,
        onError = 0xFF601410,
        canvasPaper = 0xFF14171A,
        canvasGrid = 0xFF1E2422,
        canvasGridMajor = 0xFF283029,
        canvasInk = 0xFFDCE6E4,
        canvasOutline = 0xFF5FC8CE,
        canvasFocus = 0xFFF0A183,
        canvasDiagonal = 0xFF9C9DD2,
        canvasSeam = 0xFFE39A63,
        canvasObject = 0xFF7FB2E0,
    )
}

/** The canvas needs tokens Material 3 does not carry, so they travel beside the scheme. */
internal data class CanvasColors(
    val paper: Color,
    val grid: Color,
    val gridMajor: Color,
    val ink: Color,
    val outline: Color,
    val focus: Color,
    val diagonal: Color,
    val seam: Color,
    val objectInk: Color,
    val areaFill: Color,
)

internal fun Palette.Tokens.canvas(): CanvasColors = CanvasColors(
    paper = Color(canvasPaper),
    grid = Color(canvasGrid),
    gridMajor = Color(canvasGridMajor),
    ink = Color(canvasInk),
    outline = Color(canvasOutline),
    focus = Color(canvasFocus),
    diagonal = Color(canvasDiagonal),
    seam = Color(canvasSeam),
    objectInk = Color(canvasObject),
    areaFill = Color(canvasOutline).copy(alpha = 0.06f),
)

internal val LocalCanvasColors: ProvidableCompositionLocal<CanvasColors> =
    staticCompositionLocalOf { Palette.Light.canvas() }

/** Мягкая пастельная подложка чередующихся строк таблицы. */
internal val LocalZebra: ProvidableCompositionLocal<Color> =
    staticCompositionLocalOf { Color(Palette.Light.zebra) }

/** Convenience accessor so screens can write `PotolkiTheme.canvas.outline`. */
internal object PotolkiTheme {
    val canvas: CanvasColors
        @Composable get() = LocalCanvasColors.current

    val zebra: Color
        @Composable get() = LocalZebra.current
}

internal fun Palette.Tokens.scheme(dark: Boolean) = if (dark) {
    darkColorScheme(
        primary = Color(primary),
        onPrimary = Color(onPrimary),
        primaryContainer = Color(primaryContainer),
        onPrimaryContainer = Color(onPrimaryContainer),
        secondary = Color(onSurfaceVariant),
        onSecondary = Color(surface),
        secondaryContainer = Color(primaryContainer),
        onSecondaryContainer = Color(onPrimaryContainer),
        background = Color(background),
        onBackground = Color(onSurface),
        surface = Color(surface),
        onSurface = Color(onSurface),
        surfaceVariant = Color(surfaceVariant),
        onSurfaceVariant = Color(onSurfaceVariant),
        outline = Color(outline),
        outlineVariant = Color(outline),
        error = Color(error),
        onError = Color(onError),
        surfaceTint = Color(primary),
    )
} else {
    lightColorScheme(
        primary = Color(primary),
        onPrimary = Color(onPrimary),
        primaryContainer = Color(primaryContainer),
        onPrimaryContainer = Color(onPrimaryContainer),
        secondary = Color(onSurfaceVariant),
        onSecondary = Color(surface),
        secondaryContainer = Color(primaryContainer),
        onSecondaryContainer = Color(onPrimaryContainer),
        background = Color(background),
        onBackground = Color(onSurface),
        surface = Color(surface),
        onSurface = Color(onSurface),
        surfaceVariant = Color(surfaceVariant),
        onSurfaceVariant = Color(onSurfaceVariant),
        outline = Color(outline),
        outlineVariant = Color(outline),
        error = Color(error),
        onError = Color(onError),
        surfaceTint = Color(primary),
    )
}

/**
 * Applies the palette, the type scale and the canvas tokens together. Dark mode follows the
 * system setting; there is no in-app switch by decision (spec §3.1).
 */
@Composable
fun PotolkiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val tokens = if (darkTheme) Palette.Dark else Palette.Light
    CompositionLocalProvider(
        LocalCanvasColors provides tokens.canvas(),
        LocalZebra provides Color(tokens.zebra),
    ) {
        MaterialTheme(
            colorScheme = tokens.scheme(darkTheme),
            typography = PotolkiTypography,
            shapes = PotolkiShapes,
            content = content,
        )
    }
}
