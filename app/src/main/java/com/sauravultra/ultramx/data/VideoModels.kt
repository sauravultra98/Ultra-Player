package com.sauravultra.ultramx.data

import android.graphics.Color
import java.io.Serializable

enum class DesignStyle(val label: String, val subtitle: String) {
    MATERIAL_3("Material 3", "Clean tonal surfaces, crisp cards & Material You"),
    COLOROS_17_FLUID("ColorOS 17 Fluid", "Luminous glass, floating capsules & spring physics"),
    COLORFUL("Colorful", "Vibrant multi-color folders, unique icons & lively accents")
}

enum class FolderShape(val label: String, val cornerDp: Float) {
    SQUIRCLE("Squircle", 22f),
    ROUND("Round", 30f),
    SQUARE("Square", 6f)
}

enum class FolderSurfaceStyle(val label: String) {
    SOLID("Solid"),
    GLASS("Glass"),
    NEUMORPH("Neumorph")
}

enum class BottomBarStyle(val label: String) {
    FLOATING_PILL("Floating Pill"),
    DOCKED_EDGE("Bottom Edge")
}

enum class LogoPillStyle(val label: String) {
    MULTICOLOR("Multicolor Glow"),
    ACCENT_3D("Accent 3D"),
    FOLDER_BORDER("Folder Border"),
    NO_BORDER("No Border")
}

enum class AppFontStyle(val label: String) {
    DEFAULT("System"),
    SANS_MEDIUM("Modern Sans"),
    SERIF("Editorial Serif"),
    MONOSPACE("Tech Mono")
}

enum class IconPackStyle(val label: String) {
    MATERIAL("Material"),
    PLUMPY("Plumpy"),
    PUI("PUI"),
    OUTLINED("Outlined")
}

enum class ThemeBrightness(val label: String) {
    SYSTEM("Follow System"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED Black")
}

enum class AccentPreset(
    val label: String,
    val primaryHex: Int,
    val secondaryHex: Int,
    val containerLightHex: Int,
    val containerDarkHex: Int
) {
    COBALT_BLUE(
        "Cobalt Blue",
        Color.parseColor("#2563EB"),
        Color.parseColor("#60A5FA"),
        Color.parseColor("#DBEAFE"),
        Color.parseColor("#1E3A8A")
    ),
    AQUA_GLASS(
        "Aqua Sky",
        Color.parseColor("#0EA5E9"),
        Color.parseColor("#38BDF8"),
        Color.parseColor("#E0F2FE"),
        Color.parseColor("#0C4A6E")
    ),
    EMERALD_SILK(
        "Emerald Silk",
        Color.parseColor("#10B981"),
        Color.parseColor("#34D399"),
        Color.parseColor("#D1FAE5"),
        Color.parseColor("#064E3B")
    ),
    TEAL_MINT(
        "Teal Mint",
        Color.parseColor("#14B8A6"),
        Color.parseColor("#2DD4BF"),
        Color.parseColor("#CCFBF1"),
        Color.parseColor("#134E4A")
    ),
    VIOLET_MIST(
        "Violet Mist",
        Color.parseColor("#8B5CF6"),
        Color.parseColor("#A78BFA"),
        Color.parseColor("#EDE9FE"),
        Color.parseColor("#3B0764")
    ),
    MAGENTA_ORCHID(
        "Orchid",
        Color.parseColor("#D946EF"),
        Color.parseColor("#E879F9"),
        Color.parseColor("#FAE8FF"),
        Color.parseColor("#701A75")
    ),
    CRIMSON_ROSE(
        "Crimson Rose",
        Color.parseColor("#F43F5E"),
        Color.parseColor("#FB7185"),
        Color.parseColor("#FFE4E6"),
        Color.parseColor("#881337")
    ),
    SUNSET_AMBER(
        "Sunset Amber",
        Color.parseColor("#F59E0B"),
        Color.parseColor("#FBBF24"),
        Color.parseColor("#FEF3C7"),
        Color.parseColor("#78350F")
    )
}

enum class DecoderMode(val badge: String, val title: String) {
    HW_PLUS("HW+", "Hardware+ Video & FFmpeg Audio"),
    HW("HW", "Hardware Standard"),
    SW("SW", "Software Fallback")
}

enum class AspectMode(val label: String) {
    FIT("Fit"),
    FILL("Crop"),
    STRETCH("Stretch"),
    RATIO_16_9("16:9"),
    RATIO_4_3("4:3"),
    ORIGINAL("100%")
}

enum class SortOrder(val label: String) {
    DATE_DESC("Newest First"),
    DATE_ASC("Oldest First"),
    NAME_ASC("Name (A–Z)"),
    NAME_DESC("Name (Z–A)"),
    SIZE_DESC("Largest Size"),
    DURATION_DESC("Longest Duration")
}

enum class FolderCardStyle(val label: String) {
    CARD_BORDER("Card + Border"),
    CARD_BORDERLESS("Card (No Border)"),
    FLAT_ROW("Flat List")
}

data class VideoItem(
    val id: Long,
    val title: String,
    val displayName: String,
    val uriString: String,
    val path: String,
    val folderName: String,
    val bucketId: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val width: Int,
    val height: Int,
    val dateAddedSec: Long,
    val mimeType: String
) : Serializable {
    val resolutionBadge: String
        get() = when {
            height >= 2160 || width >= 3840 -> "4K"
            height >= 1440 || width >= 2560 -> "2K"
            height >= 1080 || width >= 1920 -> "1080p"
            height >= 720 || width >= 1280 -> "720p"
            height > 0 -> "${height}p"
            else -> "HD"
        }
}

data class VideoFolder(
    val bucketId: String,
    val name: String,
    val path: String,
    val videos: List<VideoItem>,
    val totalSizeBytes: Long,
    val latestDateSec: Long
)

data class StreamEntry(
    val title: String,
    val url: String,
    val addedAtMs: Long
)

data class SubtitleStyleConfig(
    val fontSizeSp: Float = 18f,
    val bottomPaddingPercent: Int = 8,
    val bgAlphaPercent: Int = 45,
    val textColorHex: Int = Color.WHITE,
    val bold: Boolean = false
)

data class OtaReleaseInfo(
    val versionCode: Int,
    val versionName: String,
    val apkName: String,
    val apkUrl: String,
    val changelog: String,
    val publishedAt: String
)
