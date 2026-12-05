package com.example.localmodels

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import com.example.engine.ExternalAiEndpointResolver
import com.example.engine.NetworkEngineManager
import com.example.engine.OllamaInferenceEngine
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "LocalModelDownloadMgr"
private const val PREFS_LOCAL_MODELS = "jarvis_local_models_prefs"
private const val KEY_CUSTOM_MODELS = "custom_models_json"
private const val KEY_DOWNLOADED_FILES = "downloaded_files_json"
private const val MODELS_DIR_NAME = "local_models"

/**
 * Gerenciador real de modelos locais/offline:
 * 1) Baixa modelos diretamente no servidor Ollama (Local no aparelho ou PC LAN) via `POST /api/pull`.
 * 2) Baixa arquivos de peso offline (`.gguf` / `.litertlm` / `.task`) via HTTPS para armazenamento privado do app.
 * 3) Permite cadastrar modelos personalizados (tag Ollama ou URL direta) e oferece definir como padrão após o download.
 * 4) Lê a RAM real do dispositivo (`ActivityManager.MemoryInfo`) para indicar compatibilidade.
 */
class LocalModelDownloadManager(
    context: Context,
    private val ollamaEngine: OllamaInferenceEngine,
    private val networkEngineManager: NetworkEngineManager
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_LOCAL_MODELS, Context.MODE_PRIVATE)
    private val modelsDir = File(appContext.filesDir, MODELS_DIR_NAME).apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val moshi = Moshi.Builder().build()
    private val mapListAdapter = moshi.adapter<List<Map<String, Any?>>>(
        Types.newParameterizedType(
            List::class.java,
            Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        )
    )

    private val downloadClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val _customModels = MutableStateFlow<List<LocalModelSpec>>(emptyList())
    val customModels: StateFlow<List<LocalModelSpec>> = _customModels.asStateFlow()

    private val _downloadedFiles = MutableStateFlow<List<DownloadedLocalModelFile>>(emptyList())
    val downloadedFiles: StateFlow<List<DownloadedLocalModelFile>> = _downloadedFiles.asStateFlow()

    private val _activeDownload = MutableStateFlow<ActiveLocalModelDownload?>(null)
    val activeDownload: StateFlow<ActiveLocalModelDownload?> = _activeDownload.asStateFlow()

    private val _pendingDefaultModelPrompt = MutableStateFlow<LocalModelSpec?>(null)
    val pendingDefaultModelPrompt: StateFlow<LocalModelSpec?> = _pendingDefaultModelPrompt.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _deviceRam = MutableStateFlow(readDeviceRamSnapshot())
    val deviceRam: StateFlow<DeviceRamSnapshot> = _deviceRam.asStateFlow()

    private var activeDownloadJob: Job? = null

    init {
        loadCustomModels()
        loadDownloadedFiles()
    }

    fun refreshDeviceRam() {
        _deviceRam.value = readDeviceRamSnapshot()
    }

    fun dismissStatusBanner() {
        _statusBanner.value = null
    }

    fun dismissDefaultPrompt() {
        _pendingDefaultModelPrompt.value = null
    }

    fun addCustomModel(
        displayName: String,
        ollamaTag: String,
        directDownloadUrl: String,
        sizeLabel: String,
        supportsAudio: Boolean,
        supportsVision: Boolean,
        supportsVideo: Boolean
    ): LocalModelSpec {
        val cleanTag = ollamaTag.trim()
        val cleanName = displayName.trim().ifBlank { cleanTag.ifBlank { "Modelo Personalizado" } }
        val caps = buildSet {
            add(LocalModelCapability.TEXT)
            if (supportsAudio) add(LocalModelCapability.AUDIO)
            if (supportsVision) add(LocalModelCapability.VISION)
            if (supportsVideo) add(LocalModelCapability.VIDEO)
        }
        val spec = LocalModelSpec(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            displayName = cleanName,
            ollamaTag = cleanTag.ifBlank { LocalModelCatalogHelper.sanitizeFileName(cleanName).lowercase() },
            sizeLabel = sizeLabel.trim().ifBlank { "Personalizado" },
            approxSizeGb = 2.0f,
            minRamGb = 4,
            tier = LocalModelTier.CUSTOM,
            recommended = false,
            capabilities = caps,
            capabilityNote = "Modelo personalizado adicionado por você.",
            directDownloadUrl = directDownloadUrl.trim(),
            isCustom = true
        )
        val updated = listOf(spec) + _customModels.value
        persistCustomModels(updated)
        _statusBanner.value = "Modelo personalizado '${spec.displayName}' adicionado ao catálogo."
        return spec
    }

    fun deleteCustomModel(modelId: String) {
        persistCustomModels(_customModels.value.filterNot { it.id == modelId })
    }

    fun startOllamaPull(model: LocalModelSpec, ollamaBaseUrl: String) {
        cancelActiveDownload()
        activeDownloadJob = scope.launch {
            try {
                _activeDownload.value = ActiveLocalModelDownload(
                    modelId = model.id,
                    displayName = model.displayName,
                    ollamaTag = model.ollamaTag,
                    method = LocalDownloadMethod.OLLAMA_PULL,
                    statusText = "Solicitando pull de ${model.ollamaTag} no Ollama…"
                )
                ollamaEngine.pullModel(ollamaBaseUrl, model.ollamaTag).collect { progress ->
                    _activeDownload.value = ActiveLocalModelDownload(
                        modelId = model.id,
                        displayName = model.displayName,
                        ollamaTag = model.ollamaTag,
                        method = LocalDownloadMethod.OLLAMA_PULL,
                        statusText = progress.status,
                        progressFraction = progress.progressFraction,
                        downloadedBytes = progress.completedBytes,
                        totalBytes = progress.totalBytes
                    )
                }
                _activeDownload.value = null
                _statusBanner.value = "Modelo '${model.displayName}' (${model.ollamaTag}) baixado no Ollama!"
                _pendingDefaultModelPrompt.value = model
                // Refresh installed Ollama model list immediately
                networkEngineManager.probeOllama(ollamaBaseUrl)
            } catch (e: CancellationException) {
                _activeDownload.value = null
                _statusBanner.value = "Download de '${model.displayName}' cancelado."
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Ollama pull failed for ${model.ollamaTag}: ${e.message}")
                _activeDownload.value = null
                _statusBanner.value = "Falha ao baixar '${model.ollamaTag}' no Ollama: ${e.localizedMessage ?: "verifique se o Ollama está rodando em $ollamaBaseUrl"}"
            }
        }
    }

    fun startDirectFileDownload(model: LocalModelSpec, overrideUrl: String? = null) {
        val rawUrl = (overrideUrl ?: model.directDownloadUrl).trim()
        val validUrl = ExternalAiEndpointResolver.validateBaseUrl(rawUrl).getOrElse { err ->
            _statusBanner.value = err.message ?: "URL de download inválida. Use HTTPS ou servidor local."
            return
        }
        cancelActiveDownload()
        activeDownloadJob = scope.launch {
            val safeName = LocalModelCatalogHelper.sanitizeFileName(
                rawUrl.substringAfterLast('/').substringBefore('?').ifBlank { "${model.id}.gguf" }
            )
            val targetFile = File(modelsDir, safeName)
            val tempFile = File(modelsDir, "$safeName.part")
            try {
                _activeDownload.value = ActiveLocalModelDownload(
                    modelId = model.id,
                    displayName = model.displayName,
                    ollamaTag = model.ollamaTag,
                    method = LocalDownloadMethod.DIRECT_FILE,
                    statusText = "Conectando ao servidor de pesos…"
                )
                val req = Request.Builder().url(validUrl).get().build()
                downloadClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("HTTP ${resp.code}: ${resp.message}")
                    }
                    val body = resp.body ?: throw IllegalStateException("Resposta vazia do servidor.")
                    val total = body.contentLength()
                    var downloaded = 0L
                    var lastEmit = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buf = ByteArray(32 * 1024)
                            while (isActive) {
                                val read = input.read(buf)
                                if (read == -1) break
                                output.write(buf, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= 200L) {
                                    lastEmit = now
                                    val fraction = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else -1f
                                    _activeDownload.value = ActiveLocalModelDownload(
                                        modelId = model.id,
                                        displayName = model.displayName,
                                        ollamaTag = model.ollamaTag,
                                        method = LocalDownloadMethod.DIRECT_FILE,
                                        statusText = "Baixando para o aparelho (${LocalModelCatalogHelper.formatBytes(downloaded)})…",
                                        progressFraction = fraction,
                                        downloadedBytes = downloaded,
                                        totalBytes = total.coerceAtLeast(0L)
                                    )
                                }
                            }
                        }
                    }

                    if (!isActive) {
                        tempFile.delete()
                        return@launch
                    }
                    if (targetFile.exists()) targetFile.delete()
                    tempFile.renameTo(targetFile)

                    val entry = DownloadedLocalModelFile(
                        modelId = model.id,
                        displayName = model.displayName,
                        ollamaTag = model.ollamaTag,
                        fileName = safeName,
                        filePath = targetFile.absolutePath,
                        sizeBytes = targetFile.length(),
                        downloadedAt = System.currentTimeMillis()
                    )
                    val updated = listOf(entry) + _downloadedFiles.value.filterNot { it.modelId == model.id }
                    persistDownloadedFiles(updated)

                    _activeDownload.value = null
                    _statusBanner.value = "Arquivo '${model.displayName}' salvo offline (${LocalModelCatalogHelper.formatBytes(entry.sizeBytes)})."
                    _pendingDefaultModelPrompt.value = model
                }
            } catch (e: CancellationException) {
                tempFile.delete()
                _activeDownload.value = null
                _statusBanner.value = "Download cancelado."
                throw e
            } catch (e: Exception) {
                tempFile.delete()
                _activeDownload.value = null
                _statusBanner.value = "Erro ao baixar arquivo offline: ${e.localizedMessage ?: "falha de rede"}"
            }
        }
    }

    fun cancelActiveDownload() {
        activeDownloadJob?.cancel()
        activeDownloadJob = null
        _activeDownload.value = null
    }

    fun deleteDownloadedFile(modelId: String) {
        val existing = _downloadedFiles.value.firstOrNull { it.modelId == modelId }
        if (existing != null) {
            runCatching { File(existing.filePath).delete() }
            persistDownloadedFiles(_downloadedFiles.value.filterNot { it.modelId == modelId })
            _statusBanner.value = "Arquivo local '${existing.displayName}' removido do armazenamento."
        }
    }

    suspend fun deleteFromOllama(ollamaBaseUrl: String, modelTag: String) {
        val res = ollamaEngine.deleteModel(ollamaBaseUrl, modelTag)
        _statusBanner.value = res.fold(
            onSuccess = { it },
            onFailure = { it.localizedMessage ?: "Falha ao remover '$modelTag' do Ollama." }
        )
        networkEngineManager.probeOllama(ollamaBaseUrl)
    }

    fun totalOfflineStorageBytes(): Long = _downloadedFiles.value.sumOf { it.sizeBytes }

    private fun readDeviceRamSnapshot(): DeviceRamSnapshot {
        return runCatching {
            val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return DeviceRamSnapshot()
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            val totalGb = info.totalMem / (1024f * 1024f * 1024f)
            val availGb = info.availMem / (1024f * 1024f * 1024f)
            DeviceRamSnapshot(
                totalRamGb = totalGb,
                availableRamGb = availGb,
                isLowRamDevice = am.isLowRamDevice || totalGb <= 4.5f
            )
        }.getOrDefault(DeviceRamSnapshot())
    }

    @Suppress("UNCHECKED_CAST")
    private fun loadCustomModels() {
        val raw = prefs.getString(KEY_CUSTOM_MODELS, null) ?: return
        val list = runCatching { mapListAdapter.fromJson(raw) }.getOrNull() ?: return
        _customModels.value = list.mapNotNull { m ->
            val id = m["id"]?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val capNames = (m["capabilities"] as? List<String>) ?: listOf(LocalModelCapability.TEXT.name)
            val caps = capNames.mapNotNull { name ->
                runCatching { LocalModelCapability.valueOf(name) }.getOrNull()
            }.toSet().ifEmpty { setOf(LocalModelCapability.TEXT) }
            LocalModelSpec(
                id = id,
                displayName = m["displayName"]?.toString().orEmpty().ifBlank { "Personalizado" },
                ollamaTag = m["ollamaTag"]?.toString().orEmpty(),
                sizeLabel = m["sizeLabel"]?.toString().orEmpty().ifBlank { "Personalizado" },
                approxSizeGb = (m["approxSizeGb"] as? Number)?.toFloat() ?: 2.0f,
                minRamGb = (m["minRamGb"] as? Number)?.toInt() ?: 4,
                tier = LocalModelTier.CUSTOM,
                recommended = false,
                capabilities = caps,
                capabilityNote = m["capabilityNote"]?.toString().orEmpty(),
                directDownloadUrl = m["directDownloadUrl"]?.toString().orEmpty(),
                isCustom = true
            )
        }
    }

    private fun persistCustomModels(list: List<LocalModelSpec>) {
        val encoded = list.map { m ->
            mapOf(
                "id" to m.id,
                "displayName" to m.displayName,
                "ollamaTag" to m.ollamaTag,
                "sizeLabel" to m.sizeLabel,
                "approxSizeGb" to m.approxSizeGb,
                "minRamGb" to m.minRamGb,
                "capabilities" to m.capabilities.map { it.name },
                "capabilityNote" to m.capabilityNote,
                "directDownloadUrl" to m.directDownloadUrl
            )
        }
        prefs.edit().putString(KEY_CUSTOM_MODELS, mapListAdapter.toJson(encoded)).apply()
        _customModels.value = list
    }

    private fun loadDownloadedFiles() {
        val raw = prefs.getString(KEY_DOWNLOADED_FILES, null) ?: return
        val list = runCatching { mapListAdapter.fromJson(raw) }.getOrNull() ?: return
        _downloadedFiles.value = list.mapNotNull { m ->
            val path = m["filePath"]?.toString().orEmpty()
            val file = File(path)
            if (!file.exists()) return@mapNotNull null
            DownloadedLocalModelFile(
                modelId = m["modelId"]?.toString().orEmpty(),
                displayName = m["displayName"]?.toString().orEmpty(),
                ollamaTag = m["ollamaTag"]?.toString().orEmpty(),
                fileName = m["fileName"]?.toString().orEmpty(),
                filePath = path,
                sizeBytes = file.length(),
                downloadedAt = (m["downloadedAt"] as? Number)?.toLong() ?: 0L
            )
        }
    }

    private fun persistDownloadedFiles(list: List<DownloadedLocalModelFile>) {
        val encoded = list.map { f ->
            mapOf(
                "modelId" to f.modelId,
                "displayName" to f.displayName,
                "ollamaTag" to f.ollamaTag,
                "fileName" to f.fileName,
                "filePath" to f.filePath,
                "sizeBytes" to f.sizeBytes,
                "downloadedAt" to f.downloadedAt
            )
        }
        prefs.edit().putString(KEY_DOWNLOADED_FILES, mapListAdapter.toJson(encoded)).apply()
        _downloadedFiles.value = list
    }
}
