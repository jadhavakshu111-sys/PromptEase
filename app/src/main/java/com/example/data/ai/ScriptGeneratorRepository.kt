package com.example.data.ai

import com.example.data.model.ScriptLanguage
import kotlinx.coroutines.delay

enum class AiTone(val label: String) {
    CONVERSATIONAL("Conversational"),
    ENERGETIC("Energetic"),
    EDUCATIONAL("Educational"),
    STORYTELLING("Storytelling"),
    PROFESSIONAL("Professional"),
}

data class AiScriptRequest(
    val topic: String,
    val audience: String,
    val tone: AiTone,
    val durationMinutes: Float,
    val language: ScriptLanguage,
)

data class AiScriptResult(
    val title: String,
    val content: String,
    val isPlaceholder: Boolean,
    val notice: String? = null,
)

interface ScriptGeneratorRepository {
    suspend fun generateScript(request: AiScriptRequest): AiScriptResult
}

/**
 * Fallback placeholder generator used when Firebase AI Logic is not enabled.
 * All AI script requests are routed through [ScriptGeneratorRepository] so live
 * Gemini generation can be swapped in cleanly when Firebase is enabled.
 */
class PlaceholderScriptGeneratorRepository : ScriptGeneratorRepository {
    override suspend fun generateScript(request: AiScriptRequest): AiScriptResult {
        delay(450)
        val cleanTopic = request.topic.trim().ifBlank { "Your Topic" }
        val cleanAudience = request.audience.trim().ifBlank { "creators and viewers" }
        val targetWords = (request.durationMinutes * 150f).toInt().coerceIn(60, 750)
        val notice = "Sample script preview — enable Firebase in AI Studio to connect live Gemini generation."

        val body = when (request.language) {
            ScriptLanguage.HINDI -> buildHindiSample(cleanTopic, cleanAudience, request.tone, targetWords)
            ScriptLanguage.MARATHI -> buildMarathiSample(cleanTopic, cleanAudience, request.tone, targetWords)
            ScriptLanguage.ENGLISH -> buildEnglishSample(cleanTopic, cleanAudience, request.tone, targetWords)
        }

        return AiScriptResult(
            title = "$cleanTopic (${request.tone.label})",
            content = body,
            isPlaceholder = true,
            notice = notice,
        )
    }

    private fun buildEnglishSample(
        topic: String,
        audience: String,
        tone: AiTone,
        targetWords: Int,
    ): String {
        val hook = when (tone) {
            AiTone.ENERGETIC -> "Hey $audience! Ready to level up with $topic today? Let's jump right in."
            AiTone.STORYTELLING -> "A few months ago, I ran into a challenge with $topic that changed how I work."
            AiTone.PROFESSIONAL -> "Welcome. Today we are breaking down $topic with clear takeaways for $audience."
            AiTone.EDUCATIONAL -> "In the next minute, you will learn the three essential ideas behind $topic."
            AiTone.CONVERSATIONAL -> "Hey everyone, let's talk honestly about $topic and why it matters for $audience."
        }
        val paragraphs = mutableListOf(
            "[SAMPLE SCRIPT PREVIEW]",
            hook,
            "First, focus on the single biggest bottleneck around $topic. Most people overcomplicate the setup when clarity is what actually wins attention.",
            "Second, build a simple repeatable workflow. When $audience apply one small habit consistently, the results compound faster than expected.",
            "Third, test and refine based on real feedback. Keep every step short, intentional, and easy to follow.",
        )
        if (targetWords >= 160) {
            paragraphs += "Let's walk through a quick real-world example of $topic in action so you can try it immediately after watching."
            paragraphs += "Start with one clear goal, remove distractions from your frame, and measure your progress over the next seven days."
        }
        if (targetWords >= 280) {
            paragraphs += "Before wrapping up, remember that consistency beats perfection every single time when mastering $topic."
        }
        paragraphs += "If this breakdown of $topic helped you today, hit follow and drop your questions below so we can cover them next."
        return paragraphs.joinToString("\n\n")
    }

    private fun buildHindiSample(
        topic: String,
        audience: String,
        tone: AiTone,
        targetWords: Int,
    ): String {
        val paragraphs = mutableListOf(
            "[नमूना स्क्रिप्ट पूर्वावलोकन]",
            "नमस्ते दोस्तों! आज हम $topic के बारे में बहुत आसान और व्यावहारिक तरीके से बात करने वाले हैं।",
            "यह वीडियो खास तौर पर $audience के लिए है, ताकि आप बिना किसी उलझन के इसे तुरंत अपना सकें।",
            "सबसे पहली बात: $topic की शुरुआत हमेशा एक छोटे और स्पष्ट कदम से करें। जटिल चीज़ों को सरल रखना ही सफलता की कुंजी है।",
            "दूसरी महत्वपूर्ण बात: हर दिन थोड़ा अभ्यास करें और अपने काम पर नज़र रखें। (${tone.label} अंदाज़ में पढ़ें)",
        )
        if (targetWords >= 160) {
            paragraphs += "जब आप इसे नियमित रूप से अपनाते हैं, तो कुछ ही दिनों में आपको साफ अंतर दिखाई देने लगता है।"
        }
        paragraphs += "अगर आपको $topic पर यह जानकारी उपयोगी लगी, तो वीडियो को लाइक करें और कमेंट में अपने सवाल ज़रूर पूछें।"
        return paragraphs.joinToString("\n\n")
    }

    private fun buildMarathiSample(
        topic: String,
        audience: String,
        tone: AiTone,
        targetWords: Int,
    ): String {
        val paragraphs = mutableListOf(
            "[नमुना स्क्रिप्ट पूर्वावलोकन]",
            "नमस्कार मित्रांनो! आज आपण $topic या विषयावर सोप्या आणि थेट भाषेत बोलणार आहोत.",
            "हा व्हिडिओ खास $audience यांच्यासाठी आहे, जेणेकरून तुम्हाला प्रत्येक मुद्दा लगेच वापरता येईल.",
            "पहिली महत्त्वाची गोष्ट म्हणजे $topic ची सुरुवात नेहमी एका स्पष्ट ध्येयाने करा. गुंतागुंत टाळली तर काम सोपे होते.",
            "दुसरी गोष्ट म्हणजे सातत्य ठेवा आणि दररोज लहान सुधारणा करा. (${tone.label} शैलीत वाचा)",
        )
        if (targetWords >= 160) {
            paragraphs += "योग्य सराव आणि स्पष्ट विचार यामुळे तुमच्या कामाचा दर्जा झपाट्याने वाढतो."
        }
        paragraphs += "तुम्हाला $topic बद्दलचा हा व्हिडिओ आवडला असेल तर नक्की लाईक करा आणि कमेंटमध्ये तुमचे मत कळवा."
        return paragraphs.joinToString("\n\n")
    }
}
