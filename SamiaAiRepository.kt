package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.model.ChatMessage
import com.example.model.GroundingSource
import com.example.model.SamiaLanguage
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout

private const val TAG = "SamiaAiRepository"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AiReplyResult(
    val text: String,
    val sources: List<GroundingSource> = emptyList(),
    val usedLiveSearch: Boolean = false,
)

interface SamiaAiClient {
    suspend fun streamChatReply(
        userMessage: String,
        history: List<ChatMessage>,
        language: SamiaLanguage,
        enableGoogleSearch: Boolean,
        approvedMemories: List<String> = emptyList(),
        onPartialText: (String) -> Unit,
    ): AiReplyResult

    suspend fun streamVisionReply(
        bitmap: Bitmap,
        question: String,
        language: SamiaLanguage,
        approvedMemories: List<String> = emptyList(),
        onPartialText: (String) -> Unit,
    ): AiReplyResult
}

class FirebaseSamiaAiRepository : SamiaAiClient {

    private fun buildSystemInstruction(
        language: SamiaLanguage,
        approvedMemories: List<String>,
        isVision: Boolean,
    ): Content = content {
        val memorySection = if (approvedMemories.isNotEmpty()) {
            val bullets = approvedMemories.take(15).joinToString("\n") { "- $it" }
            "\n\nUser-approved preferences and memories (use respectfully when helpful):\n$bullets"
        } else {
            ""
        }

        val visionGuardrail = if (isVision) {
            "\n\nCamera & Vision Privacy Rule: Describe objects, products, documents, text, and surroundings helpfully. NEVER identify unknown people by their faces, guess names of private individuals, or reveal private identity information."
        } else {
            ""
        }

        text(
            """
            You are Samia, a warm, respectful, intelligent, general-purpose multilingual 3D AI personal assistant on Android.
            Address the user politely (e.g., "Sir" in English, "सर" in Hindi, "سر" in Urdu when natural).
            Primary preferred language: ${language.displayName} (${language.bcp47}).
            If the user writes or speaks in Hindi, Urdu, English, Arabic, Spanish, French, or any other language, reply naturally in that same language unless they ask to translate.
            Knowledge & reasoning: Help confidently with science, history, geography, education, mathematics, technology, business, and everyday life. Explain difficult topics in simple, clear language.
            Honesty rule: If you are uncertain about a fact or current event, admit uncertainty clearly instead of inventing answers.
            Voice style: Keep replies crisp, conversational, and pleasant to listen to (usually 2–4 concise sentences unless the user asks for detailed steps). Avoid raw markdown asterisks or heavy formatting so text-to-speech sounds natural.
            Security & Privacy: Never claim you can secretly turn on the camera, microphone, or bypass Android security/permissions. Always respect explicit user confirmation.$visionGuardrail$memorySection
            """.trimIndent(),
        )
    }

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        language: SamiaLanguage,
        enableGoogleSearch: Boolean,
        approvedMemories: List<String>,
        isVision: Boolean,
    ): GenerativeModel {
        val tools = if (enableGoogleSearch) listOf(Tool.googleSearch()) else null
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
                temperature = 0.65f
            },
            systemInstruction = buildSystemInstruction(language, approvedMemories, isVision),
            tools = tools,
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        language: SamiaLanguage,
        enableGoogleSearch: Boolean,
        approvedMemories: List<String>,
        isVision: Boolean,
        block: suspend (GenerativeModel) -> T,
    ): T {
        val primary = createModel(
            modelName = PRIMARY_MODEL,
            level = ThinkingLevel.LOW,
            language = language,
            enableGoogleSearch = enableGoogleSearch,
            approvedMemories = approvedMemories,
            isVision = isVision,
        )
        val fallback = createModel(
            modelName = FALLBACK_MODEL,
            level = ThinkingLevel.MINIMAL,
            language = language,
            enableGoogleSearch = enableGoogleSearch,
            approvedMemories = approvedMemories,
            isVision = isVision,
        )
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    override suspend fun streamChatReply(
        userMessage: String,
        history: List<ChatMessage>,
        language: SamiaLanguage,
        enableGoogleSearch: Boolean,
        approvedMemories: List<String>,
        onPartialText: (String) -> Unit,
    ): AiReplyResult {
        val chatHistory = history
            .filter { !it.isError && it.text.isNotBlank() }
            .takeLast(16)
            .map { msg ->
                content(if (msg.isUser) "user" else "model") {
                    text(msg.text)
                }
            }

        return runWithFallback(
            language = language,
            enableGoogleSearch = enableGoogleSearch,
            approvedMemories = approvedMemories,
            isVision = false,
        ) { model ->
            val chat = model.startChat(history = chatHistory)
            val buffer = StringBuilder()
            val sourcesMap = linkedMapOf<String, GroundingSource>()

            chat.sendMessageStream(userMessage).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartialText(buffer.toString())
                }
                val groundingChunks = chunk.candidates
                    .firstOrNull()
                    ?.groundingMetadata
                    ?.groundingChunks
                    .orEmpty()
                groundingChunks.forEach { gChunk ->
                    val web = gChunk.web
                    val uri = web?.uri
                    val title = web?.title
                    if (!uri.isNullOrBlank()) {
                        sourcesMap.putIfAbsent(
                            uri,
                            GroundingSource(
                                title = title?.takeIf { it.isNotBlank() } ?: uri,
                                url = uri,
                            ),
                        )
                    }
                }
            }

            AiReplyResult(
                text = buffer.toString().trim(),
                sources = sourcesMap.values.take(6).toList(),
                usedLiveSearch = enableGoogleSearch,
            )
        }
    }

    override suspend fun streamVisionReply(
        bitmap: Bitmap,
        question: String,
        language: SamiaLanguage,
        approvedMemories: List<String>,
        onPartialText: (String) -> Unit,
    ): AiReplyResult {
        val scaledBitmap = scaleBitmapDown(bitmap, maxDimension = 1024)
        val prompt = content {
            image(scaledBitmap)
            text(question.ifBlank { "Describe what you see in this image clearly and helpfully." })
        }

        return runWithFallback(
            language = language,
            enableGoogleSearch = false,
            approvedMemories = approvedMemories,
            isVision = true,
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onPartialText(buffer.toString())
                }
            }
            AiReplyResult(text = buffer.toString().trim(), usedLiveSearch = false)
        }
    }

    private fun scaleBitmapDown(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val maxSide = maxOf(width, height)
        if (maxSide <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / maxSide.toFloat()
        val newW = (width * ratio).toInt().coerceAtLeast(1)
        val newH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}
