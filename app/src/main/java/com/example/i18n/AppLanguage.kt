package com.example.i18n

enum class AppLanguage(
    val code: String,
    val nativeName: String,
    val englishName: String,
    val flagBadge: String,
    val isRtl: Boolean = false
) {
    ENGLISH("en", "English", "English", "EN", false),
    URDU("ur", "اردو", "Urdu", "UR", true),
    HINDI("hi", "हिन्दी", "Hindi", "HI", false),
    ARABIC("ar", "العربية", "Arabic", "AR", true),
    SPANISH("es", "Español", "Spanish", "ES", false),
    FRENCH("fr", "Français", "French", "FR", false),
    PORTUGUESE("pt", "Português", "Portuguese", "PT", false),
    INDONESIAN("id", "Bahasa Indonesia", "Indonesian", "ID", false),
    TURKISH("tr", "Türkçe", "Turkish", "TR", false),
    BENGALI("bn", "বাংলা", "Bengali", "BN", false),
    CHINESE("zh", "中文", "Chinese", "ZH", false);

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}
