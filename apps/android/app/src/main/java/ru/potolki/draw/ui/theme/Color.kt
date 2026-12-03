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
 * change lands everywhere at once. Values follow the supplied Apriori colour map and are
 * documented in `docs/design/ui-redesign-spec.md` §3.1.
 */
internal object Palette {

    /** A palette row: the tokens Material needs plus the canvas and pill colours it has no slot for. */
    data class Tokens(
        val background: Long,
        val surface: Long,
        val form: Long,
        val surfaceVariant: Long,
        /** Мягкая пастельная подложка для чередования строк таблиц. */
        val zebra: Long,
        val outline: Long,
        val fieldOutline: Long,
        val focusOutline: Long,
        val onSurface: Long,
        val onSurfaceVariant: Long,
        val primary: Long,
        val onPrimary: Long,
        val brand: Long,
        val onBrand: Long,
        val primaryPressed: Long,
        val primaryContainer: Long,
        val onPrimaryContainer: Long,
        val containerPressed: Long,
        val disabledContainer: Long,
        val disabledInk: Long,
        val snackbar: Long,
        val onSnackbar: Long,
        val snackbarAction: Long,
        val error: Long,
        val onError: Long,
        val errorContainer: Long,
        val onErrorContainer: Long,
        val warning: Long,
        val warningContainer: Long,
        val success: Long,
        val successContainer: Long,
        val info: Long,
        val infoContainer: Long,
        val canvasPaper: Long,
        val canvasGrid: Long,
        val canvasGridMajor: Long,
        val canvasInk: Long,
        val canvasOutline: Long,
        val canvasFocus: Long,
        val canvasDiagonal: Long,
        val canvasSeam: Long,
        val canvasObject: Long,
        val canvasAreaFill: Long,
        val dimensionLine: Long,
        val canvasGuide: Long,
        val drawingToolbar: Long,
        val drawingHeader: Long,
        val drawingPanel: Long,
    )

    val Light = Tokens(
        background = 0xFFF1F3F7,
        surface = 0xFFFAFBFD,
        form = 0xFFF4F6FA,
        surfaceVariant = 0xFFE8ECF3,
        zebra = 0xFFEDF0F6,
        outline = 0xFFC2CAD7,
        fieldOutline = 0xFF838FA4,
        focusOutline = 0xFF566C8C,
        onSurface = 0xFF243149,
        onSurfaceVariant = 0xFF56647C,
        primary = 0xFF2C3954,
        onPrimary = 0xFFF1F4FA,
        brand = 0xFF2C3954,
        onBrand = 0xFFEBF0F8,
        primaryPressed = 0xFF223047,
        primaryContainer = 0xFFDDE5F2,
        onPrimaryContainer = 0xFF2C3954,
        containerPressed = 0xFFCEDAEC,
        disabledContainer = 0xFFE5E9F0,
        disabledInk = 0xFF788397,
        snackbar = 0xFF2C3954,
        onSnackbar = 0xFFEBF0F8,
        snackbarAction = 0xFFBFCFE9,
        error = 0xFF8C4550,
        onError = 0xFFFFF2F3,
        errorContainer = 0xFFF2E2E6,
        onErrorContainer = 0xFF733442,
        warning = 0xFF705736,
        warningContainer = 0xFFEFE7D9,
        success = 0xFF3B6459,
        successContainer = 0xFFE0EBE6,
        info = 0xFF435C81,
        infoContainer = 0xFFE0E8F4,
        canvasPaper = 0xFFF8F9FC,
        canvasGrid = 0xFFE7EBF2,
        canvasGridMajor = 0xFFD5DDEA,
        canvasInk = 0xFF26334B,
        canvasOutline = 0xFF2C3954,
        canvasFocus = 0xFF8B594D,
        canvasDiagonal = 0xFF635873,
        canvasSeam = 0xFF786444,
        canvasObject = 0xFF4E617C,
        canvasAreaFill = 0xFFEEF2F8,
        dimensionLine = 0xFF596983,
        canvasGuide = 0xFF687A97,
        drawingToolbar = 0xFFE2E8F2,
        drawingHeader = 0xFFE8ECF3,
        drawingPanel = 0xFFECF0F6,
    )

    val Dark = Tokens(
        background = 0xFF181F2B,
        surface = 0xFF212B3A,
        form = 0xFF1B2534,
        surfaceVariant = 0xFF263244,
        zebra = 0xFF243043,
        outline = 0xFF48566D,
        fieldOutline = 0xFF77869F,
        focusOutline = 0xFFA6B8D5,
        onSurface = 0xFFE4EAF4,
        onSurfaceVariant = 0xFFADB9CD,
        primary = 0xFFA6B8D5,
        onPrimary = 0xFF202C41,
        brand = 0xFF2C3954,
        onBrand = 0xFFEBF0F8,
        primaryPressed = 0xFF8FA4C7,
        primaryContainer = 0xFF354664,
        onPrimaryContainer = 0xFFE3EBF8,
        containerPressed = 0xFF405372,
        disabledContainer = 0xFF2B3547,
        disabledInk = 0xFF8693AB,
        snackbar = 0xFF354664,
        onSnackbar = 0xFFECF1F8,
        snackbarAction = 0xFFC7D7F1,
        error = 0xFFDEABB4,
        onError = 0xFF411F28,
        errorContainer = 0xFF422D3A,
        onErrorContainer = 0xFFF2CDD5,
        warning = 0xFFD0B78D,
        warningContainer = 0xFF403626,
        success = 0xFF9FC5B5,
        successContainer = 0xFF293C39,
        info = 0xFFB3C5E4,
        infoContainer = 0xFF2C3B54,
        canvasPaper = 0xFF1B2433,
        canvasGrid = 0xFF232E40,
        canvasGridMajor = 0xFF2E3A50,
        canvasInk = 0xFFDFE7F5,
        canvasOutline = 0xFFA6B8D5,
        canvasFocus = 0xFFD0A091,
        canvasDiagonal = 0xFFB7ACC7,
        canvasSeam = 0xFFC3B18D,
        canvasObject = 0xFF9DADC4,
        canvasAreaFill = 0xFF243044,
        dimensionLine = 0xFFA8B6CD,
        canvasGuide = 0xFF8195B6,
        drawingToolbar = 0xFF2B384C,
        drawingHeader = 0xFF263244,
        drawingPanel = 0xFF253247,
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
    val dimensionLine: Color,
    val guide: Color,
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
    areaFill = Color(canvasAreaFill),
    dimensionLine = Color(dimensionLine),
    guide = Color(canvasGuide),
)

internal val LocalCanvasColors: ProvidableCompositionLocal<CanvasColors> =
    staticCompositionLocalOf { Palette.Light.canvas() }

internal data class DrawingPanelColors(val toolbar: Color, val header: Color, val panel: Color)

internal fun Palette.Tokens.drawingPanels() = DrawingPanelColors(
    toolbar = Color(drawingToolbar), header = Color(drawingHeader), panel = Color(drawingPanel),
)

internal val LocalDrawingPanelColors = staticCompositionLocalOf { Palette.Light.drawingPanels() }
internal val LocalDarkTheme = staticCompositionLocalOf { false }

internal data class AppColors(
    val form: Color, val fieldOutline: Color, val focusOutline: Color,
    val brand: Color, val onBrand: Color, val disabledContainer: Color, val disabledInk: Color,
)

internal fun Palette.Tokens.appColors() = AppColors(
    form = Color(form), fieldOutline = Color(fieldOutline), focusOutline = Color(focusOutline),
    brand = Color(brand), onBrand = Color(onBrand), disabledContainer = Color(disabledContainer), disabledInk = Color(disabledInk),
)

internal val LocalAppColors = staticCompositionLocalOf { Palette.Light.appColors() }

/** Мягкая пастельная подложка чередующихся строк таблицы. */
internal val LocalZebra: ProvidableCompositionLocal<Color> =
    staticCompositionLocalOf { Color(Palette.Light.zebra) }

/** Convenience accessor so screens can write `PotolkiTheme.canvas.outline`. */
internal object PotolkiTheme {
    val canvas: CanvasColors
        @Composable get() = LocalCanvasColors.current

    val drawingPanels: DrawingPanelColors
        @Composable get() = LocalDrawingPanelColors.current

    val isDark: Boolean
        @Composable get() = LocalDarkTheme.current

    val app: AppColors
        @Composable get() = LocalAppColors.current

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
        outline = Color(fieldOutline),
        outlineVariant = Color(outline),
        error = Color(error),
        onError = Color(onError),
        errorContainer = Color(errorContainer),
        onErrorContainer = Color(onErrorContainer),
        inverseSurface = Color(snackbar),
        inverseOnSurface = Color(onSnackbar),
        inversePrimary = Color(snackbarAction),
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
        outline = Color(fieldOutline),
        outlineVariant = Color(outline),
        error = Color(error),
        onError = Color(onError),
        errorContainer = Color(errorContainer),
        onErrorContainer = Color(onErrorContainer),
        inverseSurface = Color(snackbar),
        inverseOnSurface = Color(onSnackbar),
        inversePrimary = Color(snackbarAction),
        surfaceTint = Color(primary),
    )
}

/**
 * Applies the selected palette, type scale and canvas tokens together.
 */
@Composable
fun PotolkiTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val tokens = if (darkTheme) Palette.Dark else Palette.Light
    CompositionLocalProvider(
        LocalCanvasColors provides tokens.canvas(),
        LocalDrawingPanelColors provides tokens.drawingPanels(),
        LocalAppColors provides tokens.appColors(),
        LocalDarkTheme provides darkTheme,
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
