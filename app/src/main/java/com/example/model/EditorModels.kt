package com.example.model

import com.squareup.moshi.JsonClass

enum class ProjectType { VIDEO, PHOTO, COLLAGE }

enum class AspectRatioOption(val label: String, val widthRatio: Int, val heightRatio: Int) {
    RATIO_9_16("9:16", 9, 16),
    RATIO_1_1("1:1", 1, 1),
    RATIO_16_9("16:9", 16, 9),
    RATIO_4_5("4:5", 4, 5),
    RATIO_3_4("3:4", 3, 4),
    CUSTOM("Custom", 9, 16)
}

enum class CanvasBackgroundType { SOLID, GRADIENT, BLUR, IMAGE }

@JsonClass(generateAdapter = true)
data class CanvasBackgroundConfig(
    val type: CanvasBackgroundType = CanvasBackgroundType.SOLID,
    val primaryColorHex: Long = 0xFF0D0F18,
    val secondaryColorHex: Long = 0xFF1F1638,
    val blurRadius: Float = 24f,
    val imageUri: String? = null
)

enum class TransitionType(val displayName: String) {
    NONE("Cut"),
    FADE("Fade"),
    DISSOLVE("Dissolve"),
    SLIDE_LEFT("Slide"),
    ZOOM_IN("Zoom")
}

enum class SpeedRampPreset(val displayName: String) {
    NORMAL("Normal"),
    PULSE("Pulse"),
    HERO("Hero Moment"),
    MONTAGE("Montage"),
    BULLET("Bullet")
}

@JsonClass(generateAdapter = true)
data class VideoClipItem(
    val id: String,
    val uri: String,
    val displayName: String,
    val isImage: Boolean = false,
    val originalDurationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = originalDurationMs,
    val speed: Float = 1f,
    val speedRamp: SpeedRampPreset = SpeedRampPreset.NORMAL,
    val isReversed: Boolean = false,
    val reversedUri: String? = null,
    val isStopMotion: Boolean = false,
    val rotationDegrees: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val zoomScale: Float = 1f,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val volume: Float = 1f,
    val isMuted: Boolean = false,
    val transitionAfter: TransitionType = TransitionType.NONE,
    val transitionDurationMs: Long = 500L,
    val thumbnailPaths: List<String> = emptyList()
) {
    val effectiveDurationMs: Long
        get() = (((trimEndMs - trimStartMs).coerceAtLeast(250L)) / speed.coerceIn(0.25f, 4f)).toLong()
}

enum class AudioSourceType { BUILTIN_MUSIC, BUILTIN_SFX, DEVICE_IMPORT, EXTRACTED, VOICEOVER, AI_TTS }

enum class VoiceEffectPreset(val displayName: String, val pitch: Float, val speed: Float) {
    NATURAL("Natural", 1.0f, 1.0f),
    DEEP("Deep Studio", 0.78f, 0.96f),
    CHIPMUNK("High / Fun", 1.38f, 1.08f),
    ROBOT("Radio / Synth", 0.90f, 1.0f),
    ECHO_NARRATOR("Narrator", 0.92f, 0.95f)
}

@JsonClass(generateAdapter = true)
data class AudioTrackItem(
    val id: String,
    val title: String,
    val uri: String,
    val sourceType: AudioSourceType,
    val startTimeMs: Long = 0L,
    val originalDurationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = originalDurationMs,
    val volume: Float = 0.85f,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    val voiceEffect: VoiceEffectPreset = VoiceEffectPreset.NATURAL,
    val waveformSamples: List<Float> = emptyList()
) {
    val effectiveDurationMs: Long
        get() = (trimEndMs - trimStartMs).coerceAtLeast(200L)
}

enum class VideoEffectType(val displayName: String, val category: String) {
    NONE("Original", "Basic"),
    GLITCH("Glitch", "FX"),
    VHS("VHS", "FX"),
    RGB_SPLIT("RGB", "FX"),
    RETRO("Retro", "Vintage"),
    NOISE("Noise", "Texture"),
    FADE("Fade", "Tone"),
    BLUR("Blur", "Focus"),
    BG_BLUR("BG Blur", "Focus"),
    OLD_TV("Old TV", "Vintage"),
    STOP_MOTION("Stop Motion", "Motion"),
    LIGHT_LEAK("Light Leak", "Light"),
    CINEMATIC("Cinematic", "Cinema"),
    WEATHER_RAIN("Weather", "Atmosphere"),
    COLOR_POP("Color Pop", "Color"),
    BEAT_PULSE("Beat Pulse", "Rhythm")
}

@JsonClass(generateAdapter = true)
data class ColorAdjustments(
    val brightness: Float = 0f,      // -1f..1f
    val contrast: Float = 1f,        // 0.5f..2f
    val saturation: Float = 1f,      // 0f..2f
    val exposure: Float = 0f,        // -1f..1f
    val temperature: Float = 0f,     // -1f..1f (cool..warm)
    val tint: Float = 0f,            // -1f..1f (green..magenta)
    val highlights: Float = 0f,      // -1f..1f
    val shadows: Float = 0f,         // -1f..1f
    val sharpness: Float = 0f,       // 0f..1f
    val vignette: Float = 0f         // 0f..1f
)

enum class TextFontStyle(val displayName: String) {
    MODERN_SANS("Jakarta Sans"),
    STUDIO_DISPLAY("Space Grotesk"),
    EDITORIAL_SERIF("Playfair"),
    SCRIPT_BRUSH("Pacifico"),
    BOLD_CONDENSED("Oswald"),
    TECH_MONO("JetBrains Mono")
}

enum class TextAnimationType(val displayName: String) {
    NONE("Static"),
    FADE("Fade"),
    POP("Pop"),
    SLIDE_UP("Slide Up"),
    TYPEWRITER("Typewriter"),
    KARAOKE("Word Highlight")
}

enum class TextAlignMode { LEFT, CENTER, RIGHT }

@JsonClass(generateAdapter = true)
data class TextLayerItem(
    val id: String,
    val text: String,
    val startTimeMs: Long = 0L,
    val durationMs: Long = 3000L,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.78f,
    val scale: Float = 1f,
    val rotationDegrees: Float = 0f,
    val fontSizeSp: Float = 26f,
    val fontStyle: TextFontStyle = TextFontStyle.STUDIO_DISPLAY,
    val textColorHex: Long = 0xFFFFFFFF,
    val backgroundColorHex: Long = 0x00000000,
    val outlineColorHex: Long = 0xFF000000,
    val outlineWidth: Float = 2f,
    val hasShadow: Boolean = true,
    val alignMode: TextAlignMode = TextAlignMode.CENTER,
    val animation: TextAnimationType = TextAnimationType.POP,
    val isCaption: Boolean = false,
    val highlightWordIndex: Int = -1
)

enum class StickerKind { EMOJI, STUDIO_BADGE, CUSTOM_IMAGE }

@JsonClass(generateAdapter = true)
data class StickerLayerItem(
    val id: String,
    val kind: StickerKind,
    val content: String, // emoji char, badge id, or content:// / file:// uri (supports GIF!)
    val startTimeMs: Long = 0L,
    val durationMs: Long = 3000L,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.45f,
    val scale: Float = 1f,
    val rotationDegrees: Float = 0f,
    val opacity: Float = 1f
)

enum class OverlayBlendMode(val displayName: String) {
    NORMAL("Normal"),
    SCREEN("Screen"),
    MULTIPLY("Multiply"),
    OVERLAY("Overlay"),
    LIGHTEN("Lighten")
}

enum class OverlayMaskShape(val displayName: String) {
    NONE("Rectangle"),
    ROUNDED("Rounded"),
    CIRCLE("Circle"),
    HEART("Heart"),
    DIAMOND("Diamond")
}

@JsonClass(generateAdapter = true)
data class PipOverlayItem(
    val id: String,
    val uri: String,
    val isVideo: Boolean,
    val startTimeMs: Long = 0L,
    val durationMs: Long = 4000L,
    val xFraction: Float = 0.72f,
    val yFraction: Float = 0.24f,
    val widthFraction: Float = 0.32f,
    val rotationDegrees: Float = 0f,
    val opacity: Float = 1f,
    val blendMode: OverlayBlendMode = OverlayBlendMode.NORMAL,
    val maskShape: OverlayMaskShape = OverlayMaskShape.ROUNDED,
    val chromaKeyEnabled: Boolean = false,
    val chromaKeyColorHex: Long = 0xFF00C853,
    val chromaKeyTolerance: Float = 0.25f,
    val keyframeEndEnabled: Boolean = false,
    val endXFraction: Float = 0.28f,
    val endYFraction: Float = 0.72f,
    val endScale: Float = 1.2f
)

@JsonClass(generateAdapter = true)
data class VideoProjectState(
    val projectId: String,
    val title: String = "Untitled Video",
    val clips: List<VideoClipItem> = emptyList(),
    val audioTracks: List<AudioTrackItem> = emptyList(),
    val textLayers: List<TextLayerItem> = emptyList(),
    val stickerLayers: List<StickerLayerItem> = emptyList(),
    val pipOverlays: List<PipOverlayItem> = emptyList(),
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_9_16,
    val customWidth: Int = 1080,
    val customHeight: Int = 1920,
    val canvasBackground: CanvasBackgroundConfig = CanvasBackgroundConfig(),
    val activeEffect: VideoEffectType = VideoEffectType.NONE,
    val effectIntensity: Float = 0.65f,
    val colorAdjustments: ColorAdjustments = ColorAdjustments(),
    val activeFilterPreset: String = "Original"
) {
    val totalDurationMs: Long
        get() = clips.sumOf { it.effectiveDurationMs }.coerceAtLeast(0L)
}

@JsonClass(generateAdapter = true)
data class HslAdjustments(
    val hueShift: Float = 0f,        // -180f..180f
    val saturationBoost: Float = 0f, // -1f..1f
    val lightnessBoost: Float = 0f   // -1f..1f
)

@JsonClass(generateAdapter = true)
data class PhotoProjectState(
    val projectId: String,
    val title: String = "Untitled Photo",
    val sourceUri: String? = null,
    val processedFilePath: String? = null, // Updated if AI edit produces a new bitmap
    val rotationDegrees: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    val targetResizeWidth: Int = 0,
    val targetResizeHeight: Int = 0,
    val activeFilterName: String = "Original",
    val colorAdjustments: ColorAdjustments = ColorAdjustments(),
    val hslAdjustments: HslAdjustments = HslAdjustments(),
    val blurRadius: Float = 0f,
    val backgroundBlurRadius: Float = 0f,
    val backgroundReplacementHex: Long? = null,
    val textLayers: List<TextLayerItem> = emptyList(),
    val stickerLayers: List<StickerLayerItem> = emptyList()
)

@JsonClass(generateAdapter = true)
data class CollageCellItem(
    val id: String,
    val imageUri: String? = null,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val zoom: Float = 1f,
    val rotationDegrees: Float = 0f,
    // Used in Freestyle mode:
    val freeX: Float = 0.5f,
    val freeY: Float = 0.5f,
    val freeWidthFraction: Float = 0.42f,
    val freeHeightFraction: Float = 0.42f
)

@JsonClass(generateAdapter = true)
data class CollageProjectState(
    val projectId: String,
    val title: String = "Untitled Collage",
    val layoutId: String = "grid_2_split_v_0",
    val isFreestyle: Boolean = false,
    val aspectRatio: AspectRatioOption = AspectRatioOption.RATIO_1_1,
    val customWidth: Int = 1080,
    val customHeight: Int = 1080,
    val outerBorderDp: Float = 12f,
    val innerSpacingDp: Float = 8f,
    val cornerRadiusDp: Float = 12f,
    val backgroundColorHex: Long = 0xFF141824,
    val backgroundGradientHex: Long? = null,
    val cells: List<CollageCellItem> = emptyList()
)

enum class ExportResolution(val label: String, val shortEdge: Int) {
    P480("480p", 480),
    P720("720p", 720),
    P1080("1080p", 1080),
    QHD_2K("2K", 1440),
    UHD_4K("4K", 2160)
}

enum class ExportFps(val fps: Int) {
    FPS_24(24),
    FPS_30(30),
    FPS_60(60)
}

enum class ExportQuality(val label: String, val bitrateMbps: Int) {
    LOW("Low", 4),
    MEDIUM("Medium", 10),
    HIGH("High", 20),
    CUSTOM("Custom", 14)
}
