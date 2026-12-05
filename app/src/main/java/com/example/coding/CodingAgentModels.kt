package com.example.coding

enum class CodingWorkspaceMode(val label: String) {
    LOCAL("Workspace Local"),
    GITHUB("Repositório GitHub")
}

enum class CodingEngineChoice(val label: String) {
    ACTIVE_EXTERNAL("API Externa"),
    GEMINI("Gemini Cloud"),
    OLLAMA("Ollama Local")
}

enum class CodingStepKind {
    THINKING,
    TOOL_CALL,
    TOOL_RESULT,
    DIFF_PROPOSED,
    APPLIED,
    COMPLETED,
    ERROR
}

data class CodingStep(
    val id: String,
    val kind: CodingStepKind,
    val title: String,
    val detail: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class ProposedFilePatch(
    val path: String,
    val summary: String,
    val originalContent: String,
    val updatedContent: String,
    val unifiedDiff: String,
    val addedLines: Int,
    val removedLines: Int,
    val isNewFile: Boolean,
    val applied: Boolean = false
)

data class CodingSessionState(
    val workspaceMode: CodingWorkspaceMode = CodingWorkspaceMode.LOCAL,
    val engineChoice: CodingEngineChoice = CodingEngineChoice.GEMINI,
    val projectName: String = "jarvis-sandbox",
    val availableProjects: List<String> = listOf("jarvis-sandbox"),
    val files: List<String> = emptyList(),
    val selectedFilePath: String? = null,
    val selectedFileContent: String = "",
    val isRunning: Boolean = false,
    val activeStatus: String = "Pronto para codar",
    val autoApply: Boolean = false,
    val steps: List<CodingStep> = emptyList(),
    val pendingPatches: List<ProposedFilePatch> = emptyList(),
    val canUndoLastApply: Boolean = false,
    val lastPrUrl: String? = null,
    val errorMessage: String? = null
)
