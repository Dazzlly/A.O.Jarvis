package com.example.localmodels

enum class LocalModelTier(val label: String, val subtitle: String) {
    RECOMMENDED_MULTIMODAL(
        label = "Recomendados (Multimodal Live)",
        subtitle = "Áudio, visão, texto e vídeo offline em tempo real"
    ),
    LOW_RAM_COMPACT(
        label = "Compactos (Pouca RAM · até ~2 GB)",
        subtitle = "Otimizados para celulares com pouca memória RAM"
    ),
    HIGH_RAM_STRONG(
        label = "Acima de 2 GB (Celulares Fortes)",
        subtitle = "Maior precisão para aparelhos com 6–8 GB+ de RAM"
    ),
    CUSTOM(
        label = "Personalizados",
        subtitle = "Modelos adicionados por você (tag Ollama ou URL direta)"
    )
}

enum class LocalModelCapability(val label: String) {
    AUDIO("Áudio/Voz"),
    VISION("Visão/Tela"),
    VIDEO("Vídeo"),
    TEXT("Texto")
}

enum class LocalDownloadMethod(val label: String) {
    OLLAMA_PULL("Baixar via Ollama (Local/LAN)"),
    DIRECT_FILE("Baixar Peso Offline (.gguf)")
}

data class LocalModelSpec(
    val id: String,
    val displayName: String,
    val ollamaTag: String,
    val sizeLabel: String,
    val approxSizeGb: Float,
    val minRamGb: Int,
    val tier: LocalModelTier,
    val recommended: Boolean = false,
    val capabilities: Set<LocalModelCapability>,
    val capabilityNote: String,
    val directDownloadUrl: String = "",
    val isCustom: Boolean = false
)

data class DownloadedLocalModelFile(
    val modelId: String,
    val displayName: String,
    val ollamaTag: String,
    val fileName: String,
    val filePath: String,
    val sizeBytes: Long,
    val downloadedAt: Long
)

data class DeviceRamSnapshot(
    val totalRamGb: Float = 0f,
    val availableRamGb: Float = 0f,
    val isLowRamDevice: Boolean = false
)

data class ActiveLocalModelDownload(
    val modelId: String,
    val displayName: String,
    val ollamaTag: String,
    val method: LocalDownloadMethod,
    val statusText: String,
    val progressFraction: Float = -1f, // -1f = indeterminate
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L
)

/**
 * Catálogo curado de modelos locais/offline do A.O.Jarvis com foco em
 * dispositivos móveis com pouca RAM, opções acima de 2 GB para aparelhos fortes
 * e suporte completo aos modelos multimodais recomendados (Gemma 3n / Gemma 4).
 */
object LocalModelCatalog {

    val BUILTIN_MODELS: List<LocalModelSpec> = listOf(
        // --- Recomendados (Multimodal: Áudio, Visão, Texto e Vídeo Offline) ---
        LocalModelSpec(
            id = "gemma3n_e2b",
            displayName = "Gemma 3n E2B",
            ollamaTag = "gemma3n:e2b",
            sizeLabel = "~1,6 GB",
            approxSizeGb = 1.6f,
            minRamGb = 4,
            tier = LocalModelTier.RECOMMENDED_MULTIMODAL,
            recommended = true,
            capabilities = setOf(
                LocalModelCapability.AUDIO,
                LocalModelCapability.VISION,
                LocalModelCapability.VIDEO,
                LocalModelCapability.TEXT
            ),
            capabilityNote = "Recomendado para pouca RAM: lida com áudio/voz, visão de tela, texto e vídeo offline em tempo real."
        ),
        LocalModelSpec(
            id = "gemma4_e2b",
            displayName = "Gemma 4 E2B",
            ollamaTag = "gemma4:e2b",
            sizeLabel = "~1,7 GB",
            approxSizeGb = 1.7f,
            minRamGb = 4,
            tier = LocalModelTier.RECOMMENDED_MULTIMODAL,
            recommended = true,
            capabilities = setOf(
                LocalModelCapability.AUDIO,
                LocalModelCapability.VISION,
                LocalModelCapability.VIDEO,
                LocalModelCapability.TEXT
            ),
            capabilityNote = "Recomendado: geração mais recente multimodal (áudio, visão, texto e vídeo) otimizada para rodar offline."
        ),
        LocalModelSpec(
            id = "gemma3n_e4b",
            displayName = "Gemma 3n E4B",
            ollamaTag = "gemma3n:e4b",
            sizeLabel = "~2,8 GB",
            approxSizeGb = 2.8f,
            minRamGb = 6,
            tier = LocalModelTier.RECOMMENDED_MULTIMODAL,
            recommended = true,
            capabilities = setOf(
                LocalModelCapability.AUDIO,
                LocalModelCapability.VISION,
                LocalModelCapability.VIDEO,
                LocalModelCapability.TEXT
            ),
            capabilityNote = "Recomendado (celulares fortes): maior precisão em áudio, visão de tela, vídeo ao vivo e texto offline."
        ),
        LocalModelSpec(
            id = "gemma4_e4b",
            displayName = "Gemma 4 E4B",
            ollamaTag = "gemma4:e4b",
            sizeLabel = "~3,0 GB",
            approxSizeGb = 3.0f,
            minRamGb = 6,
            tier = LocalModelTier.RECOMMENDED_MULTIMODAL,
            recommended = true,
            capabilities = setOf(
                LocalModelCapability.AUDIO,
                LocalModelCapability.VISION,
                LocalModelCapability.VIDEO,
                LocalModelCapability.TEXT
            ),
            capabilityNote = "Recomendado (celulares fortes): multimodal completo de alta qualidade com áudio, visão, vídeo e texto."
        ),

        // --- Compactos (Pouca RAM — até ~2 GB) ---
        LocalModelSpec(
            id = "qwen3_5_0_8b",
            displayName = "Qwen3.5 0.8B",
            ollamaTag = "qwen3.5:0.8b",
            sizeLabel = "~0,6 GB",
            approxSizeGb = 0.6f,
            minRamGb = 3,
            tier = LocalModelTier.LOW_RAM_COMPACT,
            capabilities = setOf(
                LocalModelCapability.VISION,
                LocalModelCapability.VIDEO,
                LocalModelCapability.TEXT
            ),
            capabilityNote = "Ultra leve para pouca RAM: lê imagens e vídeo (olhar e responder), sem entrada de áudio nativa."
        ),
        LocalModelSpec(
            id = "gemma3_1b",
            displayName = "Gemma 3 1B",
            ollamaTag = "gemma3:1b",
            sizeLabel = "~0,8 GB",
            approxSizeGb = 0.8f,
            minRamGb = 3,
            tier = LocalModelTier.LOW_RAM_COMPACT,
            capabilities = setOf(LocalModelCapability.TEXT),
            capabilityNote = "Somente texto. Muito rápido em celulares básicos com pouca RAM."
        ),
        LocalModelSpec(
            id = "llama3_2_1b",
            displayName = "Llama 3.2 1B",
            ollamaTag = "llama3.2:1b",
            sizeLabel = "~0,8 GB",
            approxSizeGb = 0.8f,
            minRamGb = 3,
            tier = LocalModelTier.LOW_RAM_COMPACT,
            capabilities = setOf(LocalModelCapability.TEXT),
            capabilityNote = "Somente texto. Excelente fluidez e baixo consumo de memória."
        ),
        LocalModelSpec(
            id = "qwen3_1_7b",
            displayName = "Qwen3 1.7B",
            ollamaTag = "qwen3:1.7b",
            sizeLabel = "~1,1 GB",
            approxSizeGb = 1.1f,
            minRamGb = 4,
            tier = LocalModelTier.LOW_RAM_COMPACT,
            capabilities = setOf(LocalModelCapability.TEXT),
            capabilityNote = "Somente texto. Bom raciocínio lógico e tarefas cotidianas em aparelhos modestos."
        ),
        LocalModelSpec(
            id = "qwen3_5_2b",
            displayName = "Qwen3.5 2B",
            ollamaTag = "qwen3.5:2b",
            sizeLabel = "~1,4 GB",
            approxSizeGb = 1.4f,
            minRamGb = 4,
            tier = LocalModelTier.LOW_RAM_COMPACT,
            capabilities = setOf(
                LocalModelCapability.VISION,
                LocalModelCapability.VIDEO,
                LocalModelCapability.TEXT
            ),
            capabilityNote = "Lê imagens, capturas de tela e vídeo ('olhar e responder'), mas sem áudio nativo."
        ),
        LocalModelSpec(
            id = "gemma2_2b",
            displayName = "Gemma 2 2B",
            ollamaTag = "gemma2:2b",
            sizeLabel = "~1,6 GB",
            approxSizeGb = 1.6f,
            minRamGb = 4,
            tier = LocalModelTier.LOW_RAM_COMPACT,
            capabilities = setOf(LocalModelCapability.TEXT),
            capabilityNote = "Somente texto. Respostas naturais em português e ótimo equilíbrio de velocidade."
        ),
        LocalModelSpec(
            id = "moondream2",
            displayName = "Moondream 2",
            ollamaTag = "moondream:latest",
            sizeLabel = "~1,7 GB",
            approxSizeGb = 1.7f,
            minRamGb = 4,
            tier = LocalModelTier.LOW_RAM_COMPACT,
            capabilities = setOf(LocalModelCapability.VISION),
            capabilityNote = "Especializado em visão: só lê imagens e descreve capturas de tela offline."
        ),

        // --- Um pouco acima de 2 GB (Só para celulares fortes) ---
        LocalModelSpec(
            id = "llama3_2_3b",
            displayName = "Llama 3.2 3B",
            ollamaTag = "llama3.2:3b",
            sizeLabel = "~2,0 GB",
            approxSizeGb = 2.0f,
            minRamGb = 6,
            tier = LocalModelTier.HIGH_RAM_STRONG,
            capabilities = setOf(LocalModelCapability.TEXT),
            capabilityNote = "Somente texto. Só para celulares fortes (6 GB+ RAM); boa qualidade geral."
        ),
        LocalModelSpec(
            id = "smollm3_3b",
            displayName = "SmolLM3 3B",
            ollamaTag = "smollm3:3b",
            sizeLabel = "~2,1 GB",
            approxSizeGb = 2.1f,
            minRamGb = 6,
            tier = LocalModelTier.HIGH_RAM_STRONG,
            capabilities = setOf(LocalModelCapability.TEXT),
            capabilityNote = "Somente texto. Compacto de 3B com forte desempenho em instruções; exige celular forte."
        ),
        LocalModelSpec(
            id = "phi4_mini",
            displayName = "Phi-4 Mini",
            ollamaTag = "phi4-mini:latest",
            sizeLabel = "~2,5 GB",
            approxSizeGb = 2.5f,
            minRamGb = 6,
            tier = LocalModelTier.HIGH_RAM_STRONG,
            capabilities = setOf(LocalModelCapability.TEXT),
            capabilityNote = "Somente texto. Ótimo em raciocínio, matemática e código; exige celular forte."
        ),
        LocalModelSpec(
            id = "gemma3_4b",
            displayName = "Gemma 3 4B",
            ollamaTag = "gemma3:4b",
            sizeLabel = "~3,3 GB",
            approxSizeGb = 3.3f,
            minRamGb = 8,
            tier = LocalModelTier.HIGH_RAM_STRONG,
            capabilities = setOf(LocalModelCapability.TEXT),
            capabilityNote = "Somente texto (3,3 GB). Alta qualidade local, indicado apenas para celulares fortes (8 GB+ RAM)."
        )
    )
}

object LocalModelCatalogHelper {

    fun isRamCompatible(model: LocalModelSpec, deviceRamGb: Float): Boolean {
        if (deviceRamGb <= 0f) return true
        return deviceRamGb >= (model.minRamGb - 0.5f)
    }

    fun ramCompatibilityLabel(model: LocalModelSpec, deviceRamGb: Float): String {
        if (deviceRamGb <= 0f) return "Req. ${model.minRamGb} GB+ RAM"
        return if (isRamCompatible(model, deviceRamGb)) {
            "Compatível (${model.minRamGb} GB+ RAM)"
        } else {
            "Pesado p/ este aparelho (req. ${model.minRamGb} GB RAM)"
        }
    }

    fun sanitizeFileName(rawName: String): String {
        val cleaned = rawName.trim()
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .replace(Regex("\\.{2,}"), ".")
            .trim('.', '_')
            .take(80)
        return if (cleaned.isBlank()) "custom_model.gguf" else cleaned
    }

    fun matchesActiveOllamaModel(spec: LocalModelSpec, activeModelTag: String): Boolean {
        val active = activeModelTag.trim().lowercase()
        val tag = spec.ollamaTag.trim().lowercase()
        if (active.isBlank() || tag.isBlank()) return false
        return active == tag ||
            active == tag.removeSuffix(":latest") ||
            active.removeSuffix(":latest") == tag
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val mb = bytes / (1024.0 * 1024.0)
        return if (mb >= 1024.0) {
            String.format(java.util.Locale.US, "%.2f GB", mb / 1024.0)
        } else {
            String.format(java.util.Locale.US, "%.1f MB", mb)
        }
    }
}
