package com.example.vision

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.projection.MediaProjectionManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicReference

data class ScreenShareState(
    val isSharing: Boolean = false,
    val hasFrame: Boolean = false,
    val isAnalyzing: Boolean = false,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    val captureCount: Int = 0,
    val lastCaptureTimestamp: Long = 0L,
    val lastVisualSummary: String = "",
    val lastAnalyzedEngine: String = "",
    val assistWindowTitle: String = "",
    val assistWebUri: String = "",
    val assistTextContext: String = "",
    val assistCapturedAt: Long = 0L,
    val statusText: String = "Compartilhamento de tela inativo",
    val errorMessage: String? = null
)

/**
 * Gerenciador central de visão de tela em tempo real do A.O.Jarvis.
 * Mantém o último quadro capturado via MediaProjection (ou captura pontual / AssistStructure do
 * Assistente Padrão), envia para o motor de IA ativo (Gemini Cloud, Gemini Live ou Ollama local)
 * e preserva o resumo visual para consciência de contexto contínua.
 */
class ScreenVisionManager {

    private val _state = MutableStateFlow(ScreenShareState())
    val state: StateFlow<ScreenShareState> = _state.asStateFlow()

    private val latestBitmapRef = AtomicReference<Bitmap?>(null)

    fun createScreenCaptureIntent(context: Context): Intent {
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        return mpm.createScreenCaptureIntent()
    }

    fun startScreenShareService(context: Context, resultCode: Int, data: Intent) {
        val serviceIntent = Intent(context, ScreenShareService::class.java).apply {
            action = ScreenShareService.ACTION_START
            putExtra(ScreenShareService.EXTRA_RESULT_CODE, resultCode)
            putExtra(ScreenShareService.EXTRA_RESULT_DATA, data)
        }
        ContextCompat.startForegroundService(context, serviceIntent)
    }

    fun stopScreenShareService(context: Context) {
        val serviceIntent = Intent(context, ScreenShareService::class.java).apply {
            action = ScreenShareService.ACTION_STOP
        }
        context.startService(serviceIntent)
    }

    fun requestOnDemandScreenAnalysis(
        context: Context,
        prompt: String = "Descreva objetivamente o que está sendo exibido na minha tela agora e ofereça ajuda contextual."
    ) {
        val serviceIntent = Intent(context, ScreenShareService::class.java).apply {
            action = ScreenShareService.ACTION_CAPTURE_AND_ANALYZE
            putExtra(ScreenShareService.EXTRA_ANALYSIS_PROMPT, prompt)
        }
        context.startService(serviceIntent)
    }

    fun updateFrame(bitmap: Bitmap) {
        latestBitmapRef.set(bitmap)
        _state.update {
            it.copy(
                isSharing = true,
                hasFrame = true,
                frameWidth = bitmap.width,
                frameHeight = bitmap.height,
                captureCount = it.captureCount + 1,
                lastCaptureTimestamp = System.currentTimeMillis(),
                statusText = if (it.isAnalyzing) {
                    "Analisando captura de tela com IA…"
                } else {
                    "Tela compartilhada ao vivo (${bitmap.width}×${bitmap.height})"
                },
                errorMessage = null
            )
        }
    }

    fun updateAssistTextContext(
        windowTitle: String?,
        webUri: String?,
        visibleText: String
    ) {
        val cleanTitle = windowTitle.orEmpty().trim().take(140)
        val cleanUri = webUri.orEmpty().trim().take(240)
        val cleanText = visibleText.replace(Regex("\\s+"), " ").trim().take(2_500)
        if (cleanTitle.isBlank() && cleanUri.isBlank() && cleanText.isBlank()) return
        _state.update {
            it.copy(
                assistWindowTitle = cleanTitle,
                assistWebUri = cleanUri,
                assistTextContext = cleanText,
                assistCapturedAt = System.currentTimeMillis()
            )
        }
    }

    fun getFreshAssistContextSummary(maxAgeMs: Long = 180_000L): String {
        val current = _state.value
        if (current.assistCapturedAt == 0L) return ""
        if (System.currentTimeMillis() - current.assistCapturedAt > maxAgeMs) return ""
        return buildString {
            if (current.assistWindowTitle.isNotBlank()) {
                append("Janela atual: ${current.assistWindowTitle}\n")
            }
            if (current.assistWebUri.isNotBlank()) {
                append("URL visível: ${current.assistWebUri}\n")
            }
            if (current.assistTextContext.isNotBlank()) {
                append("Textos lidos da tela:\n${current.assistTextContext}")
            }
        }.trim()
    }

    fun attachManualScreenshot(bitmap: Bitmap) {
        val scaled = scaleBitmapForVision(bitmap, maxDimension = 1080)
        latestBitmapRef.set(scaled)
        _state.update {
            it.copy(
                hasFrame = true,
                frameWidth = scaled.width,
                frameHeight = scaled.height,
                captureCount = it.captureCount + 1,
                lastCaptureTimestamp = System.currentTimeMillis(),
                statusText = if (it.isSharing) it.statusText else "Captura anexada para análise visual",
                errorMessage = null
            )
        }
    }

    fun markAnalyzing(analyzing: Boolean) {
        _state.update {
            it.copy(
                isAnalyzing = analyzing,
                statusText = when {
                    analyzing -> "Interpretando captura de tela com o motor de IA atual…"
                    it.isSharing && it.hasFrame -> "Tela compartilhada ao vivo (${it.frameWidth}×${it.frameHeight})"
                    it.isSharing -> "Aguardando primeiro quadro da tela…"
                    else -> it.statusText
                }
            )
        }
    }

    fun recordVisualInterpretation(summary: String, engineLabel: String) {
        val compact = summary.replace(Regex("\\s+"), " ").trim().take(280)
        _state.update {
            it.copy(
                isAnalyzing = false,
                lastVisualSummary = compact,
                lastAnalyzedEngine = engineLabel,
                statusText = if (it.isSharing) {
                    "Contexto visual atualizado via $engineLabel"
                } else {
                    "Última captura interpretada via $engineLabel"
                }
            )
        }
    }

    fun getLatestFrameCopy(): Bitmap? {
        val current = latestBitmapRef.get() ?: return null
        if (current.isRecycled) return null
        return runCatching {
            current.copy(Bitmap.Config.ARGB_8888, false)
        }.getOrNull()
    }

    /**
     * Aguarda brevemente pela chegada do primeiro quadro quando o compartilhamento
     * acabou de ser iniciado, evitando falhas silenciosas ao analisar a tela.
     */
    suspend fun waitForFreshFrame(timeoutMs: Long = 2_500L): Bitmap? {
        getLatestFrameCopy()?.let { return it }
        if (!_state.value.isSharing) return null
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline && _state.value.isSharing) {
            delay(100L)
            getLatestFrameCopy()?.let { return it }
        }
        return getLatestFrameCopy()
    }

    /**
     * Codifica o quadro mais recente em JPEG compacto para envio em tempo real
     * via `LiveSession.sendVideoRealtime(InlineData(bytes, "image/jpeg"))`.
     */
    fun getLatestFrameJpegBytes(
        maxDimension: Int = 720,
        quality: Int = 72
    ): ByteArray? {
        val copy = getLatestFrameCopy() ?: return null
        var scaled: Bitmap? = null
        return try {
            scaled = scaleBitmapForVision(copy, maxDimension = maxDimension)
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(40, 95), baos)
            baos.toByteArray()
        } catch (_: Exception) {
            null
        } finally {
            if (scaled != null && scaled !== copy && !scaled.isRecycled) {
                runCatching { scaled.recycle() }
            }
            if (!copy.isRecycled) {
                runCatching { copy.recycle() }
            }
        }
    }

    fun markServiceStarted() {
        _state.update {
            it.copy(
                isSharing = true,
                isAnalyzing = false,
                statusText = "Aguardando primeiro quadro da tela…",
                errorMessage = null
            )
        }
    }

    fun markServiceStopped(error: String? = null) {
        latestBitmapRef.set(null)
        _state.value = ScreenShareState(
            isSharing = false,
            hasFrame = false,
            isAnalyzing = false,
            statusText = if (error != null) "Erro na captura de tela" else "Compartilhamento de tela encerrado",
            errorMessage = error
        )
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    companion object {
        fun scaleBitmapForVision(source: Bitmap, maxDimension: Int = 900): Bitmap {
            val w = source.width
            val h = source.height
            if (w <= maxDimension && h <= maxDimension) return source
            val ratio = maxDimension.toFloat() / maxOf(w, h).toFloat()
            val targetW = (w * ratio).toInt().coerceAtLeast(1)
            val targetH = (h * ratio).toInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(source, targetW, targetH, true)
        }
    }
}
