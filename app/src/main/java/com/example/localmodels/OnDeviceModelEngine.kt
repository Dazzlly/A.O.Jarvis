package com.example.localmodels

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.ProgressListener
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.resume

/**
 * Modelo offline DE VERDADE no aparelho (missão Upd-Friday).
 *
 * Antes, o "offline" dependia de um Ollama rodando fora do celular — por isso
 * nunca funcionou no aparelho sozinho. Agora:
 *  - baixa um modelo `.task` (MediaPipe LLM Inference) com progresso,
 *    retomada simples via arquivo `.part` e verificação SHA-256 opcional;
 *  - guarda em `filesDir/ondevice_models/`;
 *  - carrega com a biblioteca empacotada no APK (nada de .so baixado —
 *    Dynamic Code Loading continua proibido);
 *  - conversa 100% offline, com streaming.
 *
 * O caminho Ollama/GGUF existente continua como opção separada (LAN/PC).
 */
data class OnDeviceModelSpec(
    val id: String,
    val displayName: String,
    val fileName: String,
    val downloadUrl: String,
    val approxSizeLabel: String,
    val minRamGb: Int,
    val note: String,
    /** SHA-256 esperado (hex). Vazio = sem verificação de integridade. */
    val sha256: String = ""
)

sealed interface OnDeviceDownloadState {
    data class Progress(val fraction: Float, val downloadedBytes: Long, val totalBytes: Long) :
        OnDeviceDownloadState

    data class Completed(val file: File) : OnDeviceDownloadState
    data class Failed(val message: String) : OnDeviceDownloadState
}

sealed interface OnDeviceEngineState {
    data object NoModel : OnDeviceEngineState
    data class ModelReady(val spec: OnDeviceModelSpec, val file: File) : OnDeviceEngineState
    data class Loading(val spec: OnDeviceModelSpec) : OnDeviceEngineState
    data class Loaded(val spec: OnDeviceModelSpec) : OnDeviceEngineState
    data class Error(val message: String) : OnDeviceEngineState
}

object OnDeviceModelCatalog {
    val MODELS: List<OnDeviceModelSpec> = listOf(
        OnDeviceModelSpec(
            id = "gemma3-1b-it-int4",
            displayName = "Gemma 3 1B IT (int4)",
            fileName = "gemma3-1b-it-int4.task",
            downloadUrl = "https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/gemma3-1b-it-int4.task",
            approxSizeLabel = "~620 MB",
            minRamGb = 4,
            note = "Recomendado para começar. Repositório gated no Hugging Face: aceite a licença e, se pedir, informe um token HF de leitura no download."
        ),
        OnDeviceModelSpec(
            id = "gemma3n-e2b-it-int4",
            displayName = "Gemma 3n E2B IT (int4)",
            fileName = "gemma-3n-E2B-it-int4.task",
            downloadUrl = "https://huggingface.co/google/gemma-3n-E2B-it-litert-preview/resolve/main/gemma-3n-E2B-it-int4.task",
            approxSizeLabel = "~3,1 GB",
            minRamGb = 6,
            note = "Multimodal e mais capaz; exige aparelho forte. Também gated no Hugging Face."
        )
    )
}

class OnDeviceModelEngine(private val context: Context) {

    private val modelsDir: File
        get() = File(context.filesDir, "ondevice_models").apply { mkdirs() }

    private val _state = MutableStateFlow<OnDeviceEngineState>(OnDeviceEngineState.NoModel)
    val state: StateFlow<OnDeviceEngineState> = _state.asStateFlow()

    @Volatile
    private var llmInference: LlmInference? = null

    @Volatile
    private var loadedSpec: OnDeviceModelSpec? = null

    init {
        refreshState()
    }

    fun modelFile(spec: OnDeviceModelSpec): File = File(modelsDir, spec.fileName)

    fun isDownloaded(spec: OnDeviceModelSpec): Boolean {
        val file = modelFile(spec)
        return file.exists() && file.length() > 1_000_000L
    }

    fun downloadedSpecs(): List<OnDeviceModelSpec> =
        OnDeviceModelCatalog.MODELS.filter { isDownloaded(it) }

    fun refreshState() {
        if (llmInference != null && loadedSpec != null) {
            _state.value = OnDeviceEngineState.Loaded(loadedSpec!!)
            return
        }
        val ready = downloadedSpecs().firstOrNull()
        _state.value = if (ready != null) {
            OnDeviceEngineState.ModelReady(ready, modelFile(ready))
        } else {
            OnDeviceEngineState.NoModel
        }
    }

    /**
     * Baixa o modelo com progresso. Segue redirects manualmente para não
     * perder o header de autorização (Hugging Face redireciona para CDN).
     * [bearerToken] opcional, para repositórios gated — nunca é salvo.
     */
    fun download(
        spec: OnDeviceModelSpec,
        customUrl: String = "",
        bearerToken: String = ""
    ): Flow<OnDeviceDownloadState> = flow {
        val url = customUrl.ifBlank { spec.downloadUrl }
        val target = modelFile(spec)
        val part = File(modelsDir, spec.fileName + ".part")
        try {
            var currentUrl = url
            var connection: HttpURLConnection
            var redirects = 0
            while (true) {
                connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 30_000
                    readTimeout = 60_000
                    if (bearerToken.isNotBlank()) {
                        setRequestProperty("Authorization", "Bearer $bearerToken")
                    }
                    if (part.exists() && part.length() > 0) {
                        setRequestProperty("Range", "bytes=${part.length()}-")
                    }
                }
                connection.connect()
                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: error("Redirect sem Location (HTTP $code).")
                    connection.disconnect()
                    currentUrl = location
                    if (++redirects > 10) error("Redirects demais ao baixar o modelo.")
                    continue
                }
                if (code == 401 || code == 403) {
                    error(
                        "HTTP $code: modelo gated. Aceite a licença no Hugging Face e informe um token HF de leitura, " +
                            "ou use uma URL própria de um arquivo .task."
                    )
                }
                if (code != 200 && code != 206) error("HTTP $code ao baixar o modelo.")
                break
            }

            val resuming = connection.responseCode == 206 && part.exists()
            if (!resuming && part.exists()) part.delete()
            val alreadyHave = if (resuming) part.length() else 0L
            val remaining = connection.contentLengthLong
            val total = if (remaining > 0) alreadyHave + remaining else -1L

            var downloaded = alreadyHave
            connection.inputStream.use { input ->
                FileOutputStream(part, resuming).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        emit(
                            OnDeviceDownloadState.Progress(
                                fraction = if (total > 0) downloaded.toFloat() / total else -1f,
                                downloadedBytes = downloaded,
                                totalBytes = total
                            )
                        )
                    }
                }
            }
            connection.disconnect()

            if (spec.sha256.isNotBlank()) {
                val actual = sha256Hex(part)
                if (!actual.equals(spec.sha256, ignoreCase = true)) {
                    part.delete()
                    error("SHA-256 não confere (esperado ${spec.sha256}, obtido $actual). Download descartado.")
                }
            }
            if (target.exists()) target.delete()
            check(part.renameTo(target)) { "Não foi possível mover o modelo baixado para o destino." }
            refreshState()
            emit(OnDeviceDownloadState.Completed(target))
        } catch (t: Throwable) {
            emit(OnDeviceDownloadState.Failed(t.message ?: "Falha no download do modelo."))
        }
    }.flowOn(Dispatchers.IO)

    /** Importa um .task já presente no aparelho (cópia para a pasta do app). */
    suspend fun importModelFile(spec: OnDeviceModelSpec, source: File): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(source.exists() && source.length() > 1_000_000L) {
                    "Arquivo de modelo inválido ou pequeno demais."
                }
                val target = modelFile(spec)
                source.inputStream().use { input ->
                    FileOutputStream(target).use { output -> input.copyTo(output) }
                }
                refreshState()
                target
            }
        }

    fun deleteModel(spec: OnDeviceModelSpec): Boolean {
        if (loadedSpec?.id == spec.id) unload()
        val deleted = modelFile(spec).delete()
        File(modelsDir, spec.fileName + ".part").delete()
        refreshState()
        return deleted
    }

    /** Carrega o modelo na memória (segundos). Chamar fora da main thread. */
    suspend fun load(spec: OnDeviceModelSpec): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val file = modelFile(spec)
            require(isDownloaded(spec)) { "Modelo ainda não baixado: ${spec.displayName}." }
            if (llmInference != null && loadedSpec?.id == spec.id) return@runCatching
            unload()
            _state.value = OnDeviceEngineState.Loading(spec)
            val options = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(file.absolutePath)
                .setMaxTokens(1024)
                .setMaxTopK(40)
                .setPreferredBackend(LlmInference.Backend.GPU)
                .build()
            llmInference = LlmInference.createFromOptions(context, options)
            loadedSpec = spec
            _state.value = OnDeviceEngineState.Loaded(spec)
        }.onFailure { error ->
            _state.value = OnDeviceEngineState.Error(
                "Falha ao carregar ${spec.displayName}: ${error.message}"
            )
        }
    }

    fun unload() {
        runCatching { llmInference?.close() }
        llmInference = null
        loadedSpec = null
        refreshState()
    }

    val isLoaded: Boolean get() = llmInference != null

    /**
     * Gera resposta em streaming, 100% offline. Se nenhum modelo estiver
     * carregado, tenta carregar o primeiro baixado; sem modelo, emite erro
     * claro (fallback honesto, sem fingir resposta).
     */
    fun generateStream(prompt: String): Flow<String> = callbackFlow {
        val engine = llmInference
        if (engine == null) {
            close(
                IllegalStateException(
                    "Nenhum modelo offline carregado. Baixe um modelo em Modelos Locais > Modelo no aparelho."
                )
            )
            return@callbackFlow
        }
        val accumulated = StringBuilder()
        runCatching {
            engine.generateResponseAsync(
                prompt,
                ProgressListener<String> { partial, done ->
                    if (!partial.isNullOrEmpty()) {
                        accumulated.append(partial)
                        trySend(accumulated.toString())
                    }
                    if (done) close()
                }
            )
        }.onFailure { close(it) }
        awaitClose()
    }.flowOn(Dispatchers.IO)

    /** Versão simples (resposta completa) para o orquestrador. */
    suspend fun generate(prompt: String): Result<String> {
        if (llmInference == null) {
            val spec = downloadedSpecs().firstOrNull()
                ?: return Result.failure(
                    IllegalStateException(
                        "Nenhum modelo offline baixado. Baixe em Modelos Locais > Modelo no aparelho."
                    )
                )
            load(spec).getOrElse { return Result.failure(it) }
        }
        return runCatching {
            suspendCancellableCoroutine { continuation ->
                val accumulated = StringBuilder()
                llmInference!!.generateResponseAsync(
                    prompt,
                    ProgressListener<String> { partial, done ->
                        if (!partial.isNullOrEmpty()) accumulated.append(partial)
                        if (done && continuation.isActive) {
                            continuation.resume(accumulated.toString())
                        }
                    }
                )
            }
        }
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
