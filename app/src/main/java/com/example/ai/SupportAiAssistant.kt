package com.example.ai

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

data class SupportChatMessage(
    val id: String,
    val fromUser: Boolean,
    val text: String,
    val showDirectContactCard: Boolean = false,
    val escalationTopic: String = ""
)

data class SupportReplyResult(
    val reply: String,
    val canResolve: Boolean,
    val escalationReason: String
)

sealed interface SupportInferenceState {
    data object Idle : SupportInferenceState
    data object Loading : SupportInferenceState
    data class Success(val result: SupportReplyResult) : SupportInferenceState
    data class Error(val message: String) : SupportInferenceState
}

data class SupportUiState(
    val messages: List<SupportChatMessage> = emptyList(),
    val inferenceState: SupportInferenceState = SupportInferenceState.Idle,
    val directContactSuggested: Boolean = false,
    val escalationTopic: String = ""
)

object SupportAssistantHelper {
    const val SUPPORT_MODEL_NAME = "gemini-3.8-flash"
    const val SUPPORT_FALLBACK_MODEL_NAME = "gemini-3.5-flash-lite"
    const val DEVELOPER_EMAIL = "darwinz9234@gmail.com"
    const val PAYPAL_URL = "https://paypal.me/SantiagoZanabria"

    const val STRICT_PRIVACY_NOTICE =
        "POLÍTICA DE PRIVACIDAD ESTRICTA Y AVISO LEGAL DE PROTECCIÓN DE DATOS:\n" +
            "1. Cero Recopilación de Datos Personales: Este sistema opera bajo un principio estricto de minimización y privacidad desde el diseño. No solicitamos, registramos, almacenamos ni compartimos datos personales identificables (PII), direcciones IP, historiales privados ni metadatos del usuario.\n" +
            "2. Prohibición de Procesamiento de Información Confidencial: Queda estrictamente prohibido introducir datos sensibles, documentos privados, información financiera, médica o de terceros en este entorno. Cualquier entrada que contenga información personal será bloqueada y descartada automáticamente sin ser procesada.\n" +
            "3. Ausencia de Cesión y Perfilamiento: No se realizan perfiles de usuario, seguimiento conductual, venta de información ni transferencia de datos a terceros bajo ninguna circunstancia.\n" +
            "4. Cumplimiento Estricto de Propiedad Intelectual: Este asistente procesa exclusivamente obras pertenecientes al Dominio Público o bajo licencias abiertas verificadas. Se bloquea de forma automática la reproducción o adaptación de material protegido por derechos de autor vigentes.\n" +
            "5. Responsabilidad del Usuario: El usuario es el único responsable de garantizar que sus consultas estén libres de información privada o confidencial antes de enviarlas."

    private val EMAIL_REGEX = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val PHONE_CANDIDATE_REGEX = Regex("(?:\\+?\\d{1,3}[\\s.-]?)?(?:\\(?\\d{2,4}\\)?[\\s.-]?)?\\d{3,4}[\\s.-]?\\d{3,4}(?:[\\s.-]?\\d{3,4})?")
    private val CARD_OR_ID_REGEX = Regex("(?:\\d[\\s-]?){13,19}")
    private val EXPLICIT_PRIVATE_MARKER_REGEX = Regex(
        "(?:mi nombre es|me llamo|mi correo es|mi email es|mi tel[eé]fono es|mi n[uú]mero es|mi direcci[oó]n es|contrase[nñ]a\\s*[:=]|password\\s*[:=]|dni\\s*[:=]|rfc\\s*[:=]|curp\\s*[:=]|iban\\s*[:=]|tarjeta\\s*[:=]|texto privado|documento confidencial)",
        RegexOption.IGNORE_CASE
    )

    fun isPrivacyPolicyQuery(query: String): Boolean {
        val clean = query.trim()
            .lowercase()
            .replace("á", "a")
            .replace("é", "e")
            .replace("í", "i")
            .replace("ó", "o")
            .replace("ú", "u")
        if (clean.isEmpty()) return false
        return clean == "privacidad" ||
            clean == "seguridad" ||
            clean == "terminos" ||
            clean == "ver terminos" ||
            clean == "politica de privacidad" ||
            clean == "privacy policy" ||
            clean.contains("politica de privacidad") ||
            clean.contains("aviso de privacidad") ||
            clean.contains("privacy policy") ||
            clean.contains("terminos y condiciones") ||
            clean.contains("terminos de uso") ||
            clean.contains("uso de mis datos") ||
            clean.contains("uso de datos") ||
            (clean.contains("privacidad") && (clean.contains("seguridad") || clean.contains("datos")))
    }

    fun containsSensitivePiiOrPrivateText(text: String): Boolean {
        if (text.isBlank()) return false
        if (EMAIL_REGEX.containsMatchIn(text)) return true
        if (CARD_OR_ID_REGEX.containsMatchIn(text)) return true
        if (PHONE_CANDIDATE_REGEX.findAll(text).any { match ->
                match.value.count { it.isDigit() } >= 9
            }
        ) {
            return true
        }
        return EXPLICIT_PRIVATE_MARKER_REGEX.containsMatchIn(text)
    }

    fun parseStructuredReply(jsonString: String): SupportReplyResult {
        val fields = parseTopLevelJsonObject(jsonString)
        val reply = (fields["reply"] as? String).orEmpty().trim()
        val canResolve = (fields["canResolve"] as? Boolean) ?: true
        val reason = (fields["escalationReason"] as? String).orEmpty().trim()
        return SupportReplyResult(
            reply = reply,
            canResolve = canResolve,
            escalationReason = reason
        )
    }

    private fun parseTopLevelJsonObject(input: String): Map<String, Any?> {
        val src = input.trim()
        var idx = src.indexOf('{')
        if (idx < 0) return emptyMap()
        idx++
        val result = mutableMapOf<String, Any?>()

        fun skipWs() {
            while (idx < src.length && src[idx].isWhitespace()) idx++
        }

        fun readString(): String {
            if (idx >= src.length || src[idx] != '"') return ""
            idx++
            val sb = StringBuilder()
            while (idx < src.length) {
                val c = src[idx++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (idx >= src.length) break
                        when (val esc = src[idx++]) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (idx + 4 <= src.length) {
                                    val code = src.substring(idx, idx + 4).toIntOrNull(16)
                                    if (code != null) {
                                        sb.append(code.toChar())
                                        idx += 4
                                    }
                                }
                            }
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            return sb.toString()
        }

        fun skipNested(openChar: Char, closeChar: Char) {
            var depth = 0
            while (idx < src.length) {
                when (val c = src[idx++]) {
                    '"' -> {
                        idx--
                        readString()
                    }
                    openChar -> depth++
                    closeChar -> {
                        depth--
                        if (depth <= 0) return
                    }
                }
            }
        }

        while (idx < src.length) {
            skipWs()
            if (idx >= src.length || src[idx] == '}') break
            if (src[idx] == ',') {
                idx++
                continue
            }
            if (src[idx] != '"') {
                idx++
                continue
            }
            val key = readString()
            skipWs()
            if (idx < src.length && src[idx] == ':') idx++
            skipWs()
            if (idx >= src.length) break

            val value: Any? = when (src[idx]) {
                '"' -> readString()
                '{' -> {
                    skipNested('{', '}')
                    null
                }
                '[' -> {
                    skipNested('[', ']')
                    null
                }
                else -> {
                    val start = idx
                    while (idx < src.length && src[idx] != ',' && src[idx] != '}' && !src[idx].isWhitespace()) {
                        idx++
                    }
                    when (src.substring(start, idx)) {
                        "true" -> true
                        "false" -> false
                        "null" -> null
                        else -> src.substring(start, idx)
                    }
                }
            }
            result[key] = value
        }
        return result
    }

    fun buildEscalationBody(topic: String, lastUserQuery: String): String {
        val cleanTopic = topic.trim().take(120)
        val cleanQuery = lastUserQuery.trim().take(280)
        return buildString {
            if (cleanTopic.isNotBlank()) {
                append("Tema: ").append(cleanTopic).append("\n")
            }
            if (cleanQuery.isNotBlank()) {
                append("Consulta: ").append(cleanQuery).append("\n\n")
            }
            append("(Por favor no incluyas contraseñas ni datos bancarios en este mensaje.)")
        }
    }
}

class SupportAiViewModel : ViewModel() {

    private val responseSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(
                description = "Clear, warm, concise support answer in the user's language, accessible for all ages."
            ),
            "canResolve" to Schema.boolean(
                description = "True if the assistant fully answered the question using VozLibro app knowledge; false if the user needs direct developer contact (technical errors, crashes, account issues, payment/donation questions, missing features, or user requests human support)."
            ),
            "escalationReason" to Schema.string(
                description = "Brief non-PII topic summary when canResolve is false, or empty string when resolved.",
                nullable = true
            )
        ),
        optionalProperties = listOf("escalationReason")
    )

    private val systemPrompt = """
        Eres el asistente oficial de ayuda y soporte de VozLibro, una aplicación gratuita y accesible de audiolibros de dominio público y escáner OCR.
        Responde siempre en el mismo idioma que use la persona, con frases claras, breves y amigables para usuarios de todas las edades.
        No solicites ni repitas datos personales (nombres reales, teléfonos, direcciones, contraseñas ni datos bancarios) y recuerda que la app procesa exclusivamente obras de dominio público.

        Capacidades reales de VozLibro:
        1. Biblioteca y Catálogo Gratuito: Todos los audiolibros de dominio público son 100% gratuitos, sin anuncios ni bloqueos. Se pueden buscar por título, autor, categoría o etiquetas, ordenar y marcar como favoritos o con marcadores por párrafo.
        2. Escáner OCR: En la pestaña Escáner se puede tomar una foto con la cámara o elegir una imagen de la galería (Selector de Fotos sin permisos amplios) para convertir páginas en texto escuchable y guardarlo como capítulo.
        3. Reproductor en segundo plano y Audio completo Offline: Reproduce audio en segundo plano con controles Media3 en notificaciones y pantalla bloqueada. Permite descargar capítulos completos largos en WAV sin conexión (con barra de progreso y cancelación), usar la barra deslizante interactiva de tiempo, ajustar velocidad (0.75x a 2.0x), tono de voz y temporizador de apagado (o al final del capítulo).
        4. Visión HD, Descanso Visual y Accesibilidad: En Accesibilidad y Cuenta se puede activar Visión HD nítida y filtro cálido antirreflejo, cambiar entre tema Noche, Papel y Alto Contraste, escalar el texto hasta 180%, activar vibración háptica, confirmaciones habladas y elegir entre 12 idiomas más idioma del sistema.
        5. Privacidad y Seguridad Automática: Autenticación con Google aislada por cuenta en Firebase, limpieza automática cada 30 días y verificación de actualizaciones oficiales en Google Play sin venta ni compartición de datos.
        6. Apoyo voluntario: La app es 100% gratuita. Quien desee apoyar de forma opcional puede hacerlo desde el menú superior (Ajustes / Acerca de -> Apoyar al desarrollador) mediante PayPal o con aportes voluntarios desde $1 USD en Google Play.

        Regla estricta de escalado al desarrollador:
        - Pon "canResolve": false cuando:
          a) No estés completamente seguro de la respuesta o falte información específica.
          b) El usuario reporte un fallo persistente, error de sincronización, crash, error de Google Sign-In, problema con PayPal/Google Play o solicite una nueva función.
          c) El usuario pida hablar directamente con el desarrollador, soporte humano o el creador de la app.
        - Cuando "canResolve" sea false, explica amablemente en "reply" que puede ponerse en contacto directo con el desarrollador usando el botón que aparece debajo.
    """.trimIndent()

    private val model by lazy {
        Firebase.ai.generativeModel(
            modelName = SupportAssistantHelper.SUPPORT_MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = this@SupportAiViewModel.responseSchema
            },
            systemInstruction = content { text(systemPrompt) }
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = SupportAssistantHelper.SUPPORT_FALLBACK_MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = this@SupportAiViewModel.responseSchema
            },
            systemInstruction = content { text(systemPrompt) }
        )
    }

    private val _uiState = MutableStateFlow(SupportUiState())
    val uiState: StateFlow<SupportUiState> = _uiState.asStateFlow()

    private var messageCounter = 0

    fun sendQuestion(
        question: String,
        emptyResponseFallback: String,
        timeoutErrorMessage: String,
        genericErrorPrefix: String,
        piiBlockedMessage: String = "Por seguridad y privacidad, evita enviar datos personales o confidenciales."
    ) {
        val trimmed = question.trim()
        if (trimmed.isBlank()) return
        if (_uiState.value.inferenceState is SupportInferenceState.Loading) return

        if (SupportAssistantHelper.isPrivacyPolicyQuery(trimmed)) {
            val userMsg = SupportChatMessage(
                id = "u_${++messageCounter}",
                fromUser = true,
                text = trimmed
            )
            val replyMsg = SupportChatMessage(
                id = "a_${++messageCounter}",
                fromUser = false,
                text = SupportAssistantHelper.STRICT_PRIVACY_NOTICE,
                showDirectContactCard = false
            )
            _uiState.update {
                it.copy(
                    messages = it.messages + userMsg + replyMsg,
                    inferenceState = SupportInferenceState.Success(
                        SupportReplyResult(
                            reply = SupportAssistantHelper.STRICT_PRIVACY_NOTICE,
                            canResolve = true,
                            escalationReason = ""
                        )
                    )
                )
            }
            return
        }

        if (SupportAssistantHelper.containsSensitivePiiOrPrivateText(trimmed)) {
            val blockedReply = SupportChatMessage(
                id = "a_${++messageCounter}",
                fromUser = false,
                text = piiBlockedMessage,
                showDirectContactCard = false
            )
            _uiState.update {
                it.copy(
                    messages = it.messages + blockedReply,
                    inferenceState = SupportInferenceState.Success(
                        SupportReplyResult(
                            reply = piiBlockedMessage,
                            canResolve = true,
                            escalationReason = ""
                        )
                    )
                )
            }
            return
        }

        val userMessage = SupportChatMessage(
            id = "u_${++messageCounter}",
            fromUser = true,
            text = trimmed
        )

        val priorHistory: List<Content> = _uiState.value.messages
            .takeLast(8)
            .map { msg ->
                content(role = if (msg.fromUser) "user" else "model") {
                    text(msg.text)
                }
            }

        _uiState.update {
            it.copy(
                messages = it.messages + userMessage,
                inferenceState = SupportInferenceState.Loading
            )
        }

        viewModelScope.launch {
            try {
                val response = withTimeout(TIMEOUT_MILLIS) {
                    try {
                        model.startChat(history = priorHistory).sendMessage(trimmed)
                    } catch (primaryError: CancellationException) {
                        throw primaryError
                    } catch (primaryError: Exception) {
                        Log.w(TAG, "Primary support model failed, retrying fallback model", primaryError)
                        fallbackModel.startChat(history = priorHistory).sendMessage(trimmed)
                    }
                }
                val rawText = response.text
                if (rawText.isNullOrBlank()) {
                    Log.e(TAG, "Firebase AI support returned empty response")
                    _uiState.update {
                        it.copy(
                            inferenceState = SupportInferenceState.Error(emptyResponseFallback),
                            directContactSuggested = true,
                            escalationTopic = trimmed
                        )
                    }
                    return@launch
                }

                val parsed = SupportAssistantHelper.parseStructuredReply(rawText)
                val finalReply = parsed.reply.ifBlank { emptyResponseFallback }
                val shouldEscalate = !parsed.canResolve
                val topic = parsed.escalationReason.ifBlank { trimmed }

                val aiMessage = SupportChatMessage(
                    id = "a_${++messageCounter}",
                    fromUser = false,
                    text = finalReply,
                    showDirectContactCard = shouldEscalate,
                    escalationTopic = if (shouldEscalate) topic else ""
                )
                _uiState.update {
                    it.copy(
                        messages = it.messages + aiMessage,
                        inferenceState = SupportInferenceState.Success(parsed),
                        directContactSuggested = it.directContactSuggested || shouldEscalate,
                        escalationTopic = if (shouldEscalate) topic else it.escalationTopic
                    )
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Support AI generation timed out", e)
                _uiState.update {
                    it.copy(
                        inferenceState = SupportInferenceState.Error(timeoutErrorMessage),
                        directContactSuggested = true,
                        escalationTopic = trimmed
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Support AI generation failed", e)
                val detail = e.localizedMessage?.takeIf { it.isNotBlank() }
                val msg = if (detail != null) "$genericErrorPrefix ($detail)" else genericErrorPrefix
                _uiState.update {
                    it.copy(
                        inferenceState = SupportInferenceState.Error(msg),
                        directContactSuggested = true,
                        escalationTopic = trimmed
                    )
                }
            }
        }
    }

    fun resetConversation() {
        _uiState.value = SupportUiState()
    }

    private companion object {
        const val TAG = "SupportAiViewModel"
        const val TIMEOUT_MILLIS = 60_000L
    }
}
