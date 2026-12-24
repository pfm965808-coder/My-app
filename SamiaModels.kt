package com.example.model

import androidx.compose.ui.graphics.vector.ImageVector
import java.util.Calendar
import java.util.Locale
import java.util.UUID

enum class SamiaTab(val label: String) {
    HOME("Samia"),
    VISION("Vision"),
    MAPS("Maps"),
    TOOLS("Tools"),
    REMINDERS("Reminders"),
}

enum class AvatarState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
}

enum class MapTravelMode(val label: String, val navFlag: String, val webMode: String) {
    DRIVE("Drive", "d", "driving"),
    WALK("Walk", "w", "walking"),
    TRANSIT("Transit", "r", "transit"),
    TWO_WHEELER("Bike", "l", "bicycling"),
}

enum class SamiaLanguage(
    val code: String,
    val displayName: String,
    val nativeLabel: String,
    val bcp47: String,
    val ttsLocale: Locale,
) {
    ENGLISH("en", "English", "English", "en-IN", Locale.Builder().setLanguage("en").setRegion("IN").build()),
    HINDI("hi", "Hindi", "हिन्दी", "hi-IN", Locale.Builder().setLanguage("hi").setRegion("IN").build()),
    URDU("ur", "Urdu", "اردو", "ur-PK", Locale.Builder().setLanguage("ur").setRegion("PK").build()),
    ARABIC("ar", "Arabic", "العربية", "ar-SA", Locale.Builder().setLanguage("ar").setRegion("SA").build()),
    SPANISH("es", "Spanish", "Español", "es-ES", Locale.Builder().setLanguage("es").setRegion("ES").build()),
    FRENCH("fr", "French", "Français", "fr-FR", Locale.Builder().setLanguage("fr").setRegion("FR").build());

    companion object {
        fun fromCode(code: String): SamiaLanguage =
            entries.firstOrNull { it.code == code } ?: ENGLISH
    }
}

data class GroundingSource(
    val title: String,
    val url: String,
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val hasImage: Boolean = false,
    val isError: Boolean = false,
    val isLiveSearch: Boolean = false,
    val sources: List<GroundingSource> = emptyList(),
)

data class SamiaGreeting(
    val title: String,
    val spokenText: String,
    val subtitle: String,
)

object GreetingProvider {
    fun greetingFor(
        language: SamiaLanguage,
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
    ): SamiaGreeting {
        return when (language) {
            SamiaLanguage.HINDI -> when (hourOfDay) {
                in 4..11 -> SamiaGreeting(
                    title = "सुप्रभात, सर!",
                    spokenText = "सुप्रभात, सर। आज आप कैसे हैं? मैं समिया हूँ, आपकी क्या मदद करूँ?",
                    subtitle = "आज आप कैसे हैं?",
                )
                in 12..16 -> SamiaGreeting(
                    title = "नमस्कार, सर!",
                    spokenText = "नमस्कार, सर। आपकी दोपहर कैसी चल रही है? मैं आपकी क्या मदद करूँ?",
                    subtitle = "आपकी दोपहर कैसी चल रही है?",
                )
                else -> SamiaGreeting(
                    title = "शुभ संध्या, सर!",
                    spokenText = "शुभ संध्या, सर। आज का दिन कैसा रहा? बताइए मैं क्या मदद करूँ?",
                    subtitle = "आज का दिन कैसा रहा?",
                )
            }
            SamiaLanguage.URDU -> when (hourOfDay) {
                in 4..11 -> SamiaGreeting(
                    title = "صبح بخیر، سر!",
                    spokenText = "صبح بخیر، سر۔ آج آپ کیسے ہیں؟ میں سامیہ ہوں، آپ کی کیا مدد کروں؟",
                    subtitle = "آج آپ کیسے ہیں؟",
                )
                in 12..16 -> SamiaGreeting(
                    title = "آداب، سر!",
                    spokenText = "آداب، سر۔ آپ کا دن کیسا گزر رہا ہے؟ بتائیے میں کیا مدد کروں؟",
                    subtitle = "آپ کا دن کیسا گزر رہا ہے؟",
                )
                else -> SamiaGreeting(
                    title = "شام بخیر، سر!",
                    spokenText = "شام بخیر، سر۔ آج کا دن کیسا رہا؟ میں آپ کے لیے حاضر ہوں۔",
                    subtitle = "آج کا دن کیسا رہا؟",
                )
            }
            SamiaLanguage.ARABIC -> SamiaGreeting(
                title = "صباح الخير، سيدي!",
                spokenText = "صباح الخير سيدي، كيف حالك اليوم؟ أنا سامية، كيف يمكنني مساعدتك؟",
                subtitle = "كيف حالك اليوم؟",
            )
            SamiaLanguage.SPANISH -> SamiaGreeting(
                title = "¡Buenos días, señor!",
                spokenText = "Buenos días, señor. ¿Cómo está hoy? Soy Samia, ¿en qué puedo ayudarle?",
                subtitle = "¿Cómo está hoy?",
            )
            SamiaLanguage.FRENCH -> SamiaGreeting(
                title = "Bonjour, Monsieur !",
                spokenText = "Bonjour, Monsieur. Comment allez-vous aujourd'hui ? Je suis Samia.",
                subtitle = "Comment allez-vous aujourd'hui ?",
            )
            SamiaLanguage.ENGLISH -> when (hourOfDay) {
                in 4..11 -> SamiaGreeting(
                    title = "Good morning, Sir.",
                    spokenText = "Good morning, Sir. How are you today? I am Samia, ready whenever you need me.",
                    subtitle = "How are you today?",
                )
                in 12..16 -> SamiaGreeting(
                    title = "Good afternoon, Sir.",
                    spokenText = "Good afternoon, Sir. How is your day going? How may I help you?",
                    subtitle = "How is your day going?",
                )
                else -> SamiaGreeting(
                    title = "Good evening, Sir.",
                    spokenText = "Good evening, Sir. How was your day today? I am here to help.",
                    subtitle = "How was your day today?",
                )
            }
        }
    }
}

data class QuickControlItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val isActive: Boolean = false,
)
