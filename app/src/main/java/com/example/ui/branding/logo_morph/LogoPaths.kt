package com.example.ui.branding.logo_morph

import androidx.compose.ui.graphics.Color

/**
 * Official brand palette tokens from "Ezan Vakti — Logo Morphing Teknik Dokümanı" (Section 6.1).
 */
object LogoMorphPalette {
    // Marka Zümrüt (Recommended Default)
    val BrandEmerald = Color(0xFF0F3D34)
    val WarmSand = Color(0xFFE8DFC8)
    val BrandEmeraldStatusText = Color(0xFFE8DFC8).copy(alpha = 0.72f)

    // Gece Siyahı (Dark / AMOLED Mode)
    val NightBlack = Color(0xFF111214)
    val OffWhite = Color(0xFFF4F1EA)
    val NightBlackStatusText = Color(0xFFF4F1EA).copy(alpha = 0.65f)

    // Saf Beyaz (Light Mode)
    val PureWhite = Color(0xFFFFFFFF)
    val PureWhiteStatusText = Color(0xFF141414).copy(alpha = 0.58f)

    // Editoryal Taş (Warm Light)
    val EditorialStone = Color(0xFFEBE8E2)
    val CharcoalInk = Color(0xFF141414)
    val EditorialStoneStatusText = Color(0xFF141414).copy(alpha = 0.60f)
}

/**
 * Approved color theme pair for logo morphing and splash stages.
 */
data class LogoStageTheme(
    val background: Color,
    val iconFill: Color,
    val statusText: Color,
    val primaryButtonContainer: Color,
    val primaryButtonContent: Color
) {
    companion object {
        val BrandEmerald = LogoStageTheme(
            background = LogoMorphPalette.BrandEmerald,
            iconFill = LogoMorphPalette.WarmSand,
            statusText = LogoMorphPalette.BrandEmeraldStatusText,
            primaryButtonContainer = LogoMorphPalette.WarmSand,
            primaryButtonContent = LogoMorphPalette.BrandEmerald
        )

        val NightBlack = LogoStageTheme(
            background = LogoMorphPalette.NightBlack,
            iconFill = LogoMorphPalette.OffWhite,
            statusText = LogoMorphPalette.NightBlackStatusText,
            primaryButtonContainer = LogoMorphPalette.OffWhite,
            primaryButtonContent = LogoMorphPalette.NightBlack
        )

        val PureWhite = LogoStageTheme(
            background = LogoMorphPalette.PureWhite,
            iconFill = LogoMorphPalette.BrandEmerald,
            statusText = LogoMorphPalette.PureWhiteStatusText,
            primaryButtonContainer = LogoMorphPalette.BrandEmerald,
            primaryButtonContent = LogoMorphPalette.PureWhite
        )

        val EditorialStone = LogoStageTheme(
            background = LogoMorphPalette.EditorialStone,
            iconFill = LogoMorphPalette.CharcoalInk,
            statusText = LogoMorphPalette.EditorialStoneStatusText,
            primaryButtonContainer = LogoMorphPalette.CharcoalInk,
            primaryButtonContent = LogoMorphPalette.EditorialStone
        )
    }
}

/**
 * Single icon specification in the 8-icon architectural morphing choreography.
 * All paths use viewBox="0 0 100 100" with flat solid fill only (no stroke, no shadows).
 */
data class LogoIconSpec(
    val id: String,
    val stepNumber: Int,
    val title: String,
    val slotAPathData: String,
    val slotBPathData: String,
    val slotCPathData: String? = null,
    val opticalDx: Float = 0f,
    val opticalDy: Float = 0f
) {
    val partCount: Int get() = if (slotCPathData != null) 3 else 2
}

/**
 * Verbatim SVG path inventory in exact transition order:
 * #09 -> #27 -> #16 -> #01 -> #29 -> #03 -> #13 -> #26
 */
object LogoPaths {
    const val VIEWBOX_SIZE = 100f
    const val OFFICIAL_ICON_SCALE = 0.73f

    val STEP_1_MIHRAP = LogoIconSpec(
        id = "#09",
        stepNumber = 1,
        title = "İç İçe Mihrap",
        slotAPathData = "M16 86 V56 C16 33 30 19 50 14 C70 19 84 33 84 56 V86 H70 V56 C70 40 61 30 50 25 C39 30 30 40 30 56 V86 Z",
        slotBPathData = "M35 86 V59 C35 46 41 38 50 33 C59 38 65 46 65 59 V86 H55 V60 C55 52 53 47 50 44 C47 47 45 52 45 60 V86 Z",
        opticalDx = 0f,
        opticalDy = 0f
    )

    val STEP_2_HILAL_KUBBE_SADE = LogoIconSpec(
        id = "#27",
        stepNumber = 2,
        title = "Hilal & Kubbe Sade",
        slotAPathData = "M16 84 C16 60 31 46 50 46 C69 46 84 60 84 84 Z",
        slotBPathData = "M52 14 C38 16 32 28 38 38 C43 44 53 45 61 40 C51 40 45 34 45 26 C45 20 48 16 52 14 Z",
        opticalDx = 0f,
        opticalDy = 1f
    )

    val STEP_3_VAKIT_KUBBESI = LogoIconSpec(
        id = "#16",
        stepNumber = 3,
        title = "Vakit Kubbesi",
        slotAPathData = "M18 84 V56 C18 32 32 18 50 14 V50 L28 84 Z",
        slotBPathData = "M55 16 C72 21 82 35 82 56 V84 H36 L55 54 Z",
        opticalDx = 0f,
        opticalDy = 1f
    )

    val STEP_4_SUTUN_KUBBE = LogoIconSpec(
        id = "#01",
        stepNumber = 4,
        title = "Sütun & Kubbe",
        slotAPathData = "M18 14 H36 V48 C36 67 45 77 58 82 C33 85 18 70 18 47 Z",
        slotBPathData = "M40 20 C66 20 82 36 82 58 V86 H64 V56 C64 38 55 27 40 20 Z",
        opticalDx = 0f,
        opticalDy = 0f
    )

    val STEP_5_IKIZ_KAVIS = LogoIconSpec(
        id = "#29",
        stepNumber = 5,
        title = "İkiz Kavis",
        slotAPathData = "M20 84 V44 C20 26 32 16 50 14 C40 26 37 38 37 52 V84 Z",
        slotBPathData = "M44 34 C66 34 80 48 80 68 V84 H63 V66 C63 52 55 42 44 34 Z",
        opticalDx = 0f,
        opticalDy = 1f
    )

    val STEP_6_YUKSELEN_MINARE = LogoIconSpec(
        id = "#03",
        stepNumber = 6,
        title = "Yükselen Minare",
        slotAPathData = "M26 12 C29 22 33 28 36 33 V86 H18 V33 C21 28 24 22 26 12 Z",
        slotBPathData = "M41 26 C67 27 83 44 83 68 V86 H63 V66 C63 48 54 35 41 26 Z",
        opticalDx = -0.5f,
        opticalDy = 1f
    )

    val STEP_7_HILAL_KUBBE_CORE = LogoIconSpec(
        id = "#13",
        stepNumber = 7,
        title = "Hilal & Kubbe",
        // CRITICAL slot ordering: Slot A = Inner Minaret, Slot B = Inner Quarter Dome, Slot C = Outer Crescent
        slotAPathData = "M46 22 H56 V66 H46 Z",
        slotBPathData = "M60 36 C74 38 83 49 83 66 H60 Z",
        slotCPathData = "M48 14 C25 18 14 37 16 58 C18 76 34 86 55 86 C68 86 78 81 84 74 C72 77 58 75 46 68 C31 58 27 37 40 22 C43 18 45 16 48 14 Z",
        opticalDx = 0f,
        opticalDy = 0f
    )

    val STEP_8_OFFICIAL_LOGO = LogoIconSpec(
        id = "#26",
        stepNumber = 8,
        title = "Minare & Çeyrek Kubbe",
        slotAPathData = "M20 16 H34 V84 H20 Z",
        slotBPathData = "M40 36 C65 36 82 54 82 84 H40 Z",
        opticalDx = -1f,
        opticalDy = 0f
    )

    /** Ordered choreography of all 8 icons. */
    val orderedSequence: List<LogoIconSpec> = listOf(
        STEP_1_MIHRAP,           // index 0 (#09)
        STEP_2_HILAL_KUBBE_SADE, // index 1 (#27)
        STEP_3_VAKIT_KUBBESI,    // index 2 (#16)
        STEP_4_SUTUN_KUBBE,      // index 3 (#01)
        STEP_5_IKIZ_KAVIS,       // index 4 (#29)
        STEP_6_YUKSELEN_MINARE,  // index 5 (#03)
        STEP_7_HILAL_KUBBE_CORE, // index 6 (#13)
        STEP_8_OFFICIAL_LOGO     // index 7 (#26)
    )

    const val INDEX_MIHRAP = 0
    const val INDEX_YUKSELEN_MINARE = 5
    const val INDEX_HILAL_CORE = 6
    const val INDEX_OFFICIAL_LOGO = 7
}
