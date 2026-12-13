package com.unspektrawesome.ui.camera

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.runtime.compositionLocalOf
import com.unspektrawesome.settings.DEFAULT_CONTROL_OPACITY

private val LocalControlBackgroundOverride = compositionLocalOf { Color.Unspecified }

/** Background behind camera controls: the theme background at the opacity chosen in settings. */
internal object LocalCameraControlBackground {
    val current: Color
        @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable
        get() = LocalControlBackgroundOverride.current.takeOrElse { CameraColors.PreviewControlBackground }
    infix fun provides(value: Color) = LocalControlBackgroundOverride provides value
}

/** The colours of the Paper theme. */
internal class PaperPalette(
    val accent: Color,
    val background: Color,
    val sheet: Color,
    val raised: Color,
    val card: Color,
    val selectedCard: Color,
    val well: Color,
    val text: Color,
    val muted: Color,
    val faint: Color,
    val border: Color,
    val glass: Color,
    val tray: Color,
    val onAccent: Color,
    val highlight: Color,
    val shutterLight: Color,
    val shutterDeep: Color,
    val track: Color,
    val pictureShade: Color,
    val pictureMuted: Color,
) {
    companion object {
        val Dark = PaperPalette(
            accent = Color(0xFFF0602A), background = Color(0xFF161513), sheet = Color(0xFF1E1D1A),
            raised = Color(0xFF24231F), card = Color(0xFF282723), selectedCard = Color(0xFF2F2D29), well = Color(0xFF0D0C0B),
            text = Color(0xFFEDEAE2), muted = Color(0xFFA29D92), faint = Color(0xFF67635B), border = Color(0xFF34322D),
            glass = Color(0xEB1E1D1A), tray = Color(0xF21E1D1A), onAccent = Color.White, highlight = Color(0x0FFFFFFF),
            shutterLight = Color(0xFFF7794A), shutterDeep = Color(0xFFDB4F1C), track = Color(0xFF3A3833),
            pictureShade = Color(0xFF161513), pictureMuted = Color(0xFFA29D92),
        )

        /** The app's colours: the charcoal surfaces of [Dark] with a lime accent. */
        val Charcoal = PaperPalette(
            accent = Color(0xFFDDFE52), background = Color(0xFF161513), sheet = Color(0xFF1E1D1A),
            raised = Color(0xFF24231F), card = Color(0xFF282723), selectedCard = Color(0xFF2F2D29), well = Color(0xFF0D0C0B),
            text = Color(0xFFEDEAE2), muted = Color(0xFFA29D92), faint = Color(0xFF67635B), border = Color(0xFF34322D),
            glass = Color(0xEB1E1D1A), tray = Color(0xF21E1D1A), onAccent = Color(0xFF000000), highlight = Color(0x0FFFFFFF),
            shutterLight = Color(0xFFE8FF80), shutterDeep = Color(0xFFC5E63A), track = Color(0xFF3A3833),
            pictureShade = Color(0xFF161513), pictureMuted = Color(0xFFA29D92),
        )

        /** Pure black with white text and a lime accent; kept for reference. */
        val Black = PaperPalette(
            accent = Color(0xFFDDFE52), background = Color(0xFF000000), sheet = Color(0xFF111111),
            raised = Color(0xFF161616), card = Color(0xFF161616), selectedCard = Color(0xFF1F1F1F), well = Color(0xFF050505),
            text = Color(0xFFFFFFFF), muted = Color(0xFF9A9A9A), faint = Color(0xFF5A5A5A), border = Color(0xFF2A2A2A),
            glass = Color(0xE6161616), tray = Color(0xF2111111), onAccent = Color(0xFF000000), highlight = Color(0x0FFFFFFF),
            shutterLight = Color(0xFFE8FF80), shutterDeep = Color(0xFFC5E63A), track = Color(0xFF2A2A2A),
            pictureShade = Color(0xFF000000), pictureMuted = Color(0xFF9A9A9A),
        )
    }
}

/** Shared colors of the Paper theme, in its dark charcoal look. */
internal object CameraColors {
    private val palette: PaperPalette = PaperPalette.Charcoal

    const val OverlayDimAmount = .5f
    val OverlayScrim = Color.Black.copy(alpha = OverlayDimAmount)
    val Accent: Color get() = palette.accent
    /** Lit top and shaded bottom of the shutter key. */
    val ShutterLight: Color get() = palette.shutterLight
    val ShutterDeep: Color get() = palette.shutterDeep
    /** The unlit part of a progress ring or a row of pips. */
    val Track: Color get() = palette.track
    /** Text and icons placed on top of a solid accent fill. */
    val OnAccent: Color get() = palette.onAccent
    /** Text and icons drawn directly on the live viewfinder image. They stay white. */
    val OnViewfinder = Color.White
    val ExposurePriority = Color(0xFF8CCEFF)
    val FocusFailed = Color(0xFFFF756B)
    /** Focus target once autofocus has locked, as in camera apps. */
    val FocusLocked = Color(0xFF4ADE80)
    val SlowShutter = FocusFailed
    /** ISO reached with digital gain, beyond what the sensor does on its own. */
    val DigitalGain = Color(0xFFFFB547)
    /** Exposure compensation below zero (darker) and above zero (brighter). */
    val EvMinus = FocusFailed
    val EvPlus = FocusLocked
    /** White balance tint toward green and toward magenta. */
    val TintGreen = Color(0xFF8DDB7B)
    val TintMagenta = Color(0xFFE48BD8)
    /** Amber for things to correct, such as capture guide warnings. */
    val Warning = Color(0xFFFFB547)
    /** Soft red for actions that remove something, such as Delete in the custom look bar. */
    val Destructive = Color(0xFFFF8A7A)
    /** Labels and icons of the custom look action bar, a little softer than full text. */
    val ActionBarInk = Color(0xFFD6D3CD)
    /** The bare chevrons over the faded edges of the look card rows, and their drop shadow. */
    val EdgeChevron = Color.White
    val EdgeChevronShadow = Color.Black
    /** Capture guide chips: see-through over the picture, solid in the empty band above it. */
    val GuideGlass = Color(0x8C000000)
    val GuideChip = Color(0xFF232220)
    val GuideDivider = Color(0xFF444444)
    val GuideMuted = Color(0xFF9A9A9A)
    /** Lines and shadows drawn under capture guide marks so they read on any picture. */
    val GuideShade = Color.Black
    val Background: Color get() = palette.background
    val Glass: Color get() = palette.glass
    val Tray: Color get() = palette.tray
    val Muted: Color get() = palette.muted
    /** Least prominent text, such as small labels above values. */
    val Faint: Color get() = palette.faint
    val Surface: Color get() = palette.raised
    val DialogBackground: Color get() = palette.sheet
    /** Sheets and panels that slide over the camera, such as the look drawer and dropdowns. */
    val Sheet: Color get() = palette.sheet
    /** Recessed tracks, such as the capture mode switch. */
    val Well: Color get() = palette.well
    /** Faint top edge that makes raised surfaces read as raised in the dark variant. */
    val Highlight: Color get() = palette.highlight
    val Text: Color get() = palette.text
    val Border: Color get() = palette.border
    val MenuBackground: Brush get() = Brush.verticalGradient(List(2) { Background })
    val QuickMenuBackground: Brush get() = Brush.verticalGradient(List(2) { Glass.copy(alpha = .9f) })
    fun viewfinderDockBackground(extension: Float): Brush {
        val fade = 1f - extension.coerceIn(0f, 1f)
        return Brush.verticalGradient(listOf(.8f, .9f, 1f).map { Background.copy(alpha = it * fade) })
    }
    val MenuCard: Color get() = palette.card
    val MenuSelectedCard: Color get() = palette.selectedCard
    // Faint glass over the moving settings background, so cards read as outlined rather than filled.
    val AmbientCard: Color get() = Text.copy(alpha = .04f)
    val MenuBorder: Color get() = Border
    /**
     * Shade behind controls that sit over the live picture. It stays dark, so the white text over
     * the picture keeps its contrast; the control opacity setting decides how strong it is.
     */
    val PictureShade: Color get() = palette.pictureShade
    val PreviewControlBackground: Color get() = PictureShade.copy(alpha = DEFAULT_CONTROL_OPACITY)
    /** Muted labels on the dark shade over the picture, such as lenses not in use. */
    val PictureMuted: Color get() = palette.pictureMuted
    /** Faint top edge of raised controls on the dark shade over the picture. */
    val PictureHighlight = Color(0x0FFFFFFF)
    val PreviewControlBorder: Color get() = Border
    fun rulerBackdrop(background: Color, top: Float, bottom: Float): Brush = Brush.verticalGradient(
        0f to background.copy(alpha = 0f),
        .15f to background,
        .95f to background,
        1f to background.copy(alpha = 0f),
        startY = top, endY = bottom,
    )
    val RecordingOverlay: Color get() = Background.copy(alpha = .76f)
    val RailSelection: Color get() = MenuSelectedCard.copy(alpha = .38f)
    val RailHighlight: Color get() = Text.copy(alpha = .07f)
    val RailRim: Color get() = Text.copy(alpha = .14f)
    /** Lines and outlines of the profile editor: row dividers, stage connectors and value boxes, button outlines. */
    val EditorDivider = Color(0xFF22211F)
    val EditorLine = Color(0xFF33312E)
    val EditorButtonBorder = Color(0xFF262522)
    /** Switch track and knob while off. */
    val SwitchTrackOff = Color(0xFF2C2B28)
    val SwitchKnobOff = Color(0xFF77736B)
    /** Dot on a pipeline stage that is switched off. */
    val StageDotOff = Color(0xFF44423D)
    /** Ring of an unselected radio button and the default-value tick on editor sliders. */
    val RadioRing = Color(0xFF55524C)
    /** RAW source in the profile editor: glass chips over the picture, the selected source, unselected source text. */
    val RawGlass = Color(0x99000000)
    val RawSourceSelected = Color(0xFF2F2D29)
    val RawSourceIdle = Color(0xFFBBB5A8)
    /** Toast over the picture, its action button and selected filter, and an unselected filter. */
    val RawToast = Color(0xE0161513)
    val RawRaised = Color(0xFF2A2925)
    val RawFilterIdle = Color(0xFF22211E)
    /** Shade over the stopped viewfinder behind the RAW picker, and the ring around a recipe dot. */
    val RawShade = Color(0x8C000000)
    val HistogramRed = Color(0xFFFF7974)
    val HistogramGreen = Color(0xFF8DDB7B)
    val HistogramBlue = Color(0xFF7FA7FF)
    val WhiteBalanceCool = Color(0xFF82B5FF)
    val WhiteBalanceNeutral = Color(0xFFF2EBDD)
    val WhiteBalanceWarm = Color(0xFFFF9974)

    fun whiteBalanceColor(fraction: Float): Color {
        val amount = fraction.coerceIn(0f, 1f)
        return if (amount < .5f) androidx.compose.ui.graphics.lerp(WhiteBalanceCool, WhiteBalanceNeutral, amount * 2f)
        else androidx.compose.ui.graphics.lerp(WhiteBalanceNeutral, WhiteBalanceWarm, (amount - .5f) * 2f)
    }
}
