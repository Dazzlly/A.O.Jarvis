package com.example.coding

sealed interface CodingToolAction {
    data object ListFiles : CodingToolAction
    data class ReadFile(val path: String) : CodingToolAction
    data class SearchCode(val query: String) : CodingToolAction
    data class WriteFile(val path: String, val summary: String, val content: String) : CodingToolAction
    data class Finish(val summary: String) : CodingToolAction
}

data class UnifiedDiffResult(
    val diffText: String,
    val addedLines: Int,
    val removedLines: Int
)

/**
 * Utilitários puros de diff unificado e parser de comandos agênticos (estilo ClaudeCode / Codex).
 */
object CodingDiffUtil {

    private val LIST_REGEX = Regex("""\[\[TOOL:LIST_FILES]]""")
    private val READ_REGEX = Regex("""\[\[TOOL:READ_FILE\|([^\]]+)]]""")
    private val SEARCH_REGEX = Regex("""\[\[TOOL:SEARCH\|([^\]]+)]]""")
    private val DONE_REGEX = Regex("""\[\[TOOL:DONE\|([^\]]*)]]""")
    private val WRITE_REGEX = Regex(
        """\[\[TOOL:WRITE_FILE\|([^|\]]+)(?:\|([^\]]*))?]]\s*\n?(.*?)\n?\[\[END_FILE]]""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )

    fun parseToolActions(modelOutput: String): List<CodingToolAction> {
        val actions = mutableListOf<CodingToolAction>()
        if (LIST_REGEX.containsMatchIn(modelOutput)) {
            actions.add(CodingToolAction.ListFiles)
        }
        READ_REGEX.findAll(modelOutput).forEach { m ->
            val path = m.groupValues[1].trim()
            if (path.isNotBlank()) actions.add(CodingToolAction.ReadFile(path))
        }
        SEARCH_REGEX.findAll(modelOutput).forEach { m ->
            val q = m.groupValues[1].trim()
            if (q.isNotBlank()) actions.add(CodingToolAction.SearchCode(q))
        }
        WRITE_REGEX.findAll(modelOutput).forEach { m ->
            val path = m.groupValues[1].trim()
            val summary = m.groupValues[2].trim().ifBlank { "Atualização proposta pelo agente" }
            val rawContent = stripMarkdownCodeFence(m.groupValues[3])
            if (path.isNotBlank()) {
                actions.add(CodingToolAction.WriteFile(path = path, summary = summary, content = rawContent))
            }
        }
        DONE_REGEX.find(modelOutput)?.let { m ->
            actions.add(CodingToolAction.Finish(m.groupValues[1].trim()))
        }
        return actions
    }

    fun stripMarkdownCodeFence(raw: String): String {
        val trimmed = raw.trim('\n', '\r')
        if (!trimmed.startsWith("```")) return trimmed
        val lines = trimmed.lines()
        if (lines.size >= 2 && lines.last().trim() == "```") {
            return lines.drop(1).dropLast(1).joinToString("\n")
        }
        return trimmed
    }

    /**
     * Gera um diff unificado legível linha-a-linha usando LCS (Longest Common Subsequence)
     * com fallback para diff simples caso os arquivos sejam muito longos.
     */
    fun generateUnifiedDiff(
        path: String,
        original: String,
        updated: String
    ): UnifiedDiffResult {
        val oldLines = if (original.isEmpty()) emptyList() else original.lines()
        val newLines = if (updated.isEmpty()) emptyList() else updated.lines()

        val sb = StringBuilder()
        sb.append("--- a/$path\n")
        sb.append("+++ b/$path\n")

        var added = 0
        var removed = 0

        if (oldLines.size * newLines.size > 160_000) {
            // Fast fallback for very large files
            oldLines.forEach {
                sb.append("-").append(it).append("\n")
                removed++
            }
            newLines.forEach {
                sb.append("+").append(it).append("\n")
                added++
            }
            return UnifiedDiffResult(sb.toString().trimEnd(), added, removed)
        }

        val m = oldLines.size
        val n = newLines.size
        val dp = Array(m + 1) { IntArray(n + 1) }
        for (i in m - 1 downTo 0) {
            for (j in n - 1 downTo 0) {
                dp[i][j] = if (oldLines[i] == newLines[j]) {
                    dp[i + 1][j + 1] + 1
                } else {
                    maxOf(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }

        val rawDiff = mutableListOf<Pair<Char, String>>()
        var i = 0
        var j = 0
        while (i < m && j < n) {
            when {
                oldLines[i] == newLines[j] -> {
                    rawDiff.add(' ' to oldLines[i])
                    i++
                    j++
                }

                dp[i + 1][j] >= dp[i][j + 1] -> {
                    rawDiff.add('-' to oldLines[i])
                    removed++
                    i++
                }

                else -> {
                    rawDiff.add('+' to newLines[j])
                    added++
                    j++
                }
            }
        }
        while (i < m) {
            rawDiff.add('-' to oldLines[i++])
            removed++
        }
        while (j < n) {
            rawDiff.add('+' to newLines[j++])
            added++
        }

        // Keep up to 2 lines of surrounding context around changed hunks
        val include = BooleanArray(rawDiff.size)
        rawDiff.forEachIndexed { idx, (op, _) ->
            if (op != ' ') {
                val start = (idx - 2).coerceAtLeast(0)
                val end = (idx + 2).coerceAtMost(rawDiff.lastIndex)
                for (k in start..end) include[k] = true
            }
        }

        var lastPrinted = -1
        rawDiff.forEachIndexed { idx, (op, line) ->
            if (include[idx]) {
                if (lastPrinted != -1 && idx > lastPrinted + 1) {
                    sb.append("@@ ... @@\n")
                }
                sb.append(op).append(line).append("\n")
                lastPrinted = idx
            }
        }

        if (added == 0 && removed == 0) {
            sb.append(" (sem alterações)\n")
        }

        return UnifiedDiffResult(
            diffText = sb.toString().trimEnd(),
            addedLines = added,
            removedLines = removed
        )
    }
}
