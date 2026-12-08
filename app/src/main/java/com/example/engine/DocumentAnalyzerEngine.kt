package com.example.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.example.cloud.CrashlyticsLogger
import com.example.cloud.FirebaseRuntimeConfig
import com.example.data.DEFAULT_GEMINI_MODEL
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream

private const val DOC_TAG = "DocumentAnalyzerEngine"
private const val MAX_INLINE_PDF_BYTES = 18 * 1024 * 1024 // < 20 MB inline limit
private const val MAX_OFFICE_ZIP_BYTES = 24 * 1024 * 1024
private const val MAX_EXTRACTED_TEXT_CHARS = 38_000
private const val DOC_PRIMARY_TIMEOUT_MS = 28_000L
private const val DOC_FALLBACK_TIMEOUT_MS = 35_000L
private const val DOC_FALLBACK_MODEL = "gemini-3.5-flash-lite"

enum class DocumentKind(val label: String) {
    PDF("PDF"),
    DOCX("Word (.docx)"),
    XLSX("Excel (.xlsx)"),
    PPTX("PowerPoint (.pptx)"),
    TEXT("Texto / Código"),
    UNKNOWN("Arquivo")
}

data class AttachedDocumentPayload(
    val displayName: String,
    val mimeType: String,
    val kind: DocumentKind,
    val sizeBytes: Long,
    val inlinePdfBytes: ByteArray? = null,
    val extractedText: String = ""
) {
    val isReady: Boolean
        get() = (inlinePdfBytes != null && inlinePdfBytes.isNotEmpty()) || extractedText.isNotBlank()

    fun summarySubtitle(): String {
        val kb = (sizeBytes / 1024L).coerceAtLeast(1L)
        val sizeText = if (kb >= 1024L) {
            String.format(java.util.Locale.US, "%.1f MB", kb / 1024.0)
        } else {
            "$kb KB"
        }
        return "${kind.label} · $sizeText"
    }
}

enum class DocumentAnalysisMode(val label: String, val instruction: String) {
    SUMMARY(
        label = "Resumir",
        instruction = "Faça um resumo executivo claro e estruturado deste documento em português do Brasil, destacando objetivo, pontos principais e conclusões."
    ),
    KEY_POINTS(
        label = "Ações & Pontos",
        instruction = "Extraia os pontos-chave, prazos, valores, riscos e itens de ação (lista objetiva) contidos neste documento em português do Brasil."
    ),
    EXTRACT_DATA(
        label = "Extrair Dados",
        instruction = "Extraia os dados estruturados principais (tabelas, métricas, nomes, datas, valores) em formato limpo e organizado em português do Brasil."
    ),
    CUSTOM_QA(
        label = "Perguntar",
        instruction = "Responda com precisão à pergunta do usuário baseando-se estritamente no conteúdo do documento anexado, citando seções/slides/planilhas quando possível."
    )
}

data class DocumentAnalysisResult(
    val isSuccess: Boolean,
    val documentName: String,
    val modelUsed: String,
    val answerText: String,
    val latencyMs: Long,
    val errorMessage: String? = null
)

/**
 * Motor real de leitura e análise de documentos (PDF, DOCX, XLSX, PPTX, TXT/CSV/JSON/MD)
 * usando Android Storage Access Framework (zero permissões amplas de armazenamento)
 * + Firebase AI Logic (`gemini-4-hydrogen` com failover para `gemini-3.5-flash-lite`).
 */
class DocumentAnalyzerEngine(private val appContext: Context) {

    suspend fun loadDocumentFromUri(uri: Uri): Result<AttachedDocumentPayload> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = appContext.contentResolver
            var displayName = "documento"
            var reportedSize = -1L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) {
                        displayName = cursor.getString(nameIdx)?.trim().orEmpty().ifBlank { displayName }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        reportedSize = cursor.getLong(sizeIdx)
                    }
                }
            }

            val rawMime = resolver.getType(uri).orEmpty().lowercase()
            val kind = DocumentParserHelper.detectKind(displayName, rawMime)
            val maxBytes = if (kind == DocumentKind.PDF) MAX_INLINE_PDF_BYTES else MAX_OFFICE_ZIP_BYTES

            if (reportedSize > maxBytes) {
                val limitMb = maxBytes / (1024 * 1024)
                error("O arquivo '$displayName' excede o limite seguro de ${limitMb} MB para análise direta.")
            }

            val bytes = resolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(16 * 1024)
                val out = ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    total += read
                    if (total > maxBytes) {
                        val limitMb = maxBytes / (1024 * 1024)
                        error("O arquivo '$displayName' excede o limite de ${limitMb} MB.")
                    }
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            } ?: error("Não foi possível abrir o arquivo selecionado.")

            if (bytes.isEmpty()) {
                error("O arquivo '$displayName' está vazio.")
            }

            when (kind) {
                DocumentKind.PDF -> AttachedDocumentPayload(
                    displayName = displayName,
                    mimeType = "application/pdf",
                    kind = DocumentKind.PDF,
                    sizeBytes = bytes.size.toLong(),
                    inlinePdfBytes = bytes
                )

                DocumentKind.DOCX -> {
                    val text = DocumentParserHelper.extractDocxText(bytes)
                    require(text.isNotBlank()) { "Não foi possível extrair texto legível deste arquivo .docx." }
                    AttachedDocumentPayload(
                        displayName = displayName,
                        mimeType = rawMime.ifBlank { "application/vnd.openxmlformats-officedocument.wordprocessingml.document" },
                        kind = DocumentKind.DOCX,
                        sizeBytes = bytes.size.toLong(),
                        extractedText = text.take(MAX_EXTRACTED_TEXT_CHARS)
                    )
                }

                DocumentKind.XLSX -> {
                    val text = DocumentParserHelper.extractXlsxText(bytes)
                    require(text.isNotBlank()) { "Não foi possível extrair dados legíveis desta planilha .xlsx." }
                    AttachedDocumentPayload(
                        displayName = displayName,
                        mimeType = rawMime.ifBlank { "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" },
                        kind = DocumentKind.XLSX,
                        sizeBytes = bytes.size.toLong(),
                        extractedText = text.take(MAX_EXTRACTED_TEXT_CHARS)
                    )
                }

                DocumentKind.PPTX -> {
                    val text = DocumentParserHelper.extractPptxText(bytes)
                    require(text.isNotBlank()) { "Não foi possível extrair texto dos slides deste arquivo .pptx." }
                    AttachedDocumentPayload(
                        displayName = displayName,
                        mimeType = rawMime.ifBlank { "application/vnd.openxmlformats-officedocument.presentationml.presentation" },
                        kind = DocumentKind.PPTX,
                        sizeBytes = bytes.size.toLong(),
                        extractedText = text.take(MAX_EXTRACTED_TEXT_CHARS)
                    )
                }

                DocumentKind.TEXT, DocumentKind.UNKNOWN -> {
                    val text = String(bytes, StandardCharsets.UTF_8)
                        .replace("\u0000", "")
                        .trim()
                    require(text.isNotBlank()) {
                        "Formato não suportado ou arquivo binário sem texto legível. Use PDF, DOCX, XLSX, PPTX, TXT, CSV, JSON ou MD."
                    }
                    AttachedDocumentPayload(
                        displayName = displayName,
                        mimeType = rawMime.ifBlank { "text/plain" },
                        kind = DocumentKind.TEXT,
                        sizeBytes = bytes.size.toLong(),
                        extractedText = text.take(MAX_EXTRACTED_TEXT_CHARS)
                    )
                }
            }
        }
    }

    suspend fun analyzeDocument(
        document: AttachedDocumentPayload,
        mode: DocumentAnalysisMode,
        userQuestion: String = "",
        preferredModel: String = DEFAULT_GEMINI_MODEL
    ): DocumentAnalysisResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val primaryModel = com.example.data.normalizeSupportedGeminiModel(preferredModel)

        if (!FirebaseRuntimeConfig.ensureFirebaseInitialized(appContext)) {
            return@withContext DocumentAnalysisResult(
                isSuccess = false,
                documentName = document.displayName,
                modelUsed = primaryModel,
                answerText = "",
                latencyMs = 0L,
                errorMessage = "Firebase não inicializado neste APK. Importe google-services.json em Motores."
            )
        }

        val promptText = buildString {
            append(mode.instruction)
            if (userQuestion.isNotBlank()) {
                append("\n\nPergunta ou foco do usuário:\n")
                append(userQuestion.trim())
            }
            if (document.inlinePdfBytes == null) {
                append("\n\n--- CONTEÚDO DO DOCUMENTO (${document.displayName} · ${document.kind.label}) ---\n")
                append(document.extractedText)
            }
        }

        suspend fun runOnce(modelName: String, timeoutMs: Long): String {
            val thinking = if (modelName.contains("flash-lite", ignoreCase = true)) {
                ThinkingLevel.MINIMAL
            } else {
                ThinkingLevel.LOW
            }
            val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                modelName = modelName,
                generationConfig = generationConfig {
                    temperature = 0.25f
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = thinking
                    }
                },
                systemInstruction = content {
                    text("Você é o A.O.Jarvis, especialista em análise precisa de documentos (PDF, Word, Excel, PowerPoint e texto). Nunca invente dados ausentes do arquivo. Responda sempre em português do Brasil.")
                }
            )
            val requestContent = content(role = "user") {
                val pdfBytes = document.inlinePdfBytes
                if (pdfBytes != null && pdfBytes.isNotEmpty()) {
                    inlineData(pdfBytes, "application/pdf")
                }
                text(promptText)
            }
            val response = withTimeout(timeoutMs) {
                model.generateContent(requestContent)
            }
            return response.text.orEmpty().trim()
        }

        var usedModel = primaryModel
        try {
            val reply = try {
                runOnce(primaryModel, DOC_PRIMARY_TIMEOUT_MS)
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(DOC_TAG, "Primary document analysis timed out on $primaryModel, failing over to $DOC_FALLBACK_MODEL")
                usedModel = DOC_FALLBACK_MODEL
                runOnce(DOC_FALLBACK_MODEL, DOC_FALLBACK_TIMEOUT_MS)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!primaryModel.equals(DOC_FALLBACK_MODEL, ignoreCase = true)) {
                    Log.w(DOC_TAG, "Document analysis failed on $primaryModel (${e.message}), retrying on $DOC_FALLBACK_MODEL")
                    usedModel = DOC_FALLBACK_MODEL
                    runOnce(DOC_FALLBACK_MODEL, DOC_FALLBACK_TIMEOUT_MS)
                } else {
                    throw e
                }
            }

            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            if (reply.isBlank()) {
                DocumentAnalysisResult(
                    isSuccess = false,
                    documentName = document.displayName,
                    modelUsed = usedModel,
                    answerText = "",
                    latencyMs = elapsed,
                    errorMessage = "O modelo não retornou análise para este documento."
                )
            } else {
                DocumentAnalysisResult(
                    isSuccess = true,
                    documentName = document.displayName,
                    modelUsed = usedModel,
                    answerText = reply,
                    latencyMs = elapsed
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            Log.e(DOC_TAG, "Document analysis failed", e)
            CrashlyticsLogger.recordNonFatal("DocumentAnalyzer", e, mapOf("kind" to document.kind.name))
            DocumentAnalysisResult(
                isSuccess = false,
                documentName = document.displayName,
                modelUsed = usedModel,
                answerText = "",
                latencyMs = elapsed,
                errorMessage = e.localizedMessage ?: "Erro ao analisar o documento."
            )
        }
    }
}

/**
 * Pure Kotlin/JVM parser utilities for OOXML (.docx, .xlsx, .pptx) and document detection.
 */
object DocumentParserHelper {

    val SUPPORTED_OPEN_DOCUMENT_MIMES: Array<String> = arrayOf(
        "application/pdf",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "text/plain",
        "text/csv",
        "text/markdown",
        "application/json",
        "*/*"
    )

    fun detectKind(fileName: String, mimeType: String): DocumentKind {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val mime = mimeType.lowercase()
        return when {
            ext == "pdf" || mime == "application/pdf" -> DocumentKind.PDF
            ext == "docx" || mime.contains("wordprocessingml") -> DocumentKind.DOCX
            ext == "xlsx" || mime.contains("spreadsheetml") -> DocumentKind.XLSX
            ext == "pptx" || mime.contains("presentationml") -> DocumentKind.PPTX
            ext in setOf("txt", "md", "csv", "json", "xml", "log", "kt", "java", "py", "js", "ts", "html", "yaml", "yml") ||
                mime.startsWith("text/") || mime == "application/json" -> DocumentKind.TEXT
            else -> DocumentKind.UNKNOWN
        }
    }

    fun extractDocxText(zipBytes: ByteArray): String {
        val xmlEntries = readZipEntries(zipBytes) { name ->
            name == "word/document.xml" || name.startsWith("word/header") || name.startsWith("word/footer")
        }
        val mainXml = xmlEntries["word/document.xml"] ?: return ""
        return parseXmlParagraphs(mainXml, paragraphTags = setOf("p"), textTags = setOf("t"), lineBreakTags = setOf("br", "cr"))
    }

    fun extractPptxText(zipBytes: ByteArray): String {
        val slideEntries = readZipEntries(zipBytes) { name ->
            name.startsWith("ppt/slides/slide") && name.endsWith(".xml")
        }
        if (slideEntries.isEmpty()) return ""
        val sortedSlides = slideEntries.entries.sortedBy { (name, _) ->
            Regex("slide(\\d+)\\.xml").find(name)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: Int.MAX_VALUE
        }
        return buildString {
            sortedSlides.forEachIndexed { idx, (_, xmlBytes) ->
                val text = parseXmlParagraphs(xmlBytes, paragraphTags = setOf("p"), textTags = setOf("t"), lineBreakTags = setOf("br"))
                if (text.isNotBlank()) {
                    append("### Slide ${idx + 1}\n")
                    append(text)
                    append("\n\n")
                }
            }
        }.trim()
    }

    fun extractXlsxText(zipBytes: ByteArray): String {
        val entries = readZipEntries(zipBytes) { name ->
            name == "xl/sharedStrings.xml" || (name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml"))
        }
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseXlsxSharedStrings(it) } ?: emptyList()
        val sheets = entries.entries
            .filter { it.key.startsWith("xl/worksheets/sheet") }
            .sortedBy { (name, _) ->
                Regex("sheet(\\d+)\\.xml").find(name)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: Int.MAX_VALUE
            }
        if (sheets.isEmpty()) return ""

        return buildString {
            sheets.forEachIndexed { idx, (_, sheetXml) ->
                val rows = parseXlsxSheetRows(sheetXml, sharedStrings)
                if (rows.isNotEmpty()) {
                    append("### Planilha ${idx + 1}\n")
                    rows.take(250).forEach { row ->
                        append(row.joinToString(" | "))
                        append("\n")
                    }
                    append("\n")
                }
            }
        }.trim()
    }

    private fun readZipEntries(zipBytes: ByteArray, filter: (String) -> Boolean): Map<String, ByteArray> {
        val result = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            var totalDecompressed = 0
            while (entry != null) {
                val name = entry.name
                if (!entry.isDirectory && filter(name)) {
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8 * 1024)
                    while (true) {
                        val read = zis.read(buf)
                        if (read == -1) break
                        totalDecompressed += read
                        if (totalDecompressed > 16 * 1024 * 1024) break // zip-bomb guard
                        out.write(buf, 0, read)
                    }
                    result[name] = out.toByteArray()
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return result
    }

    private fun newSafeXmlDocument(xmlBytes: ByteArray): org.w3c.dom.Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
            isXIncludeAware = false
            runCatching { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(xmlBytes))
    }

    private fun Node.localTagName(): String {
        return (localName ?: nodeName.substringAfter(':')).orEmpty()
    }

    private fun parseXmlParagraphs(
        xmlBytes: ByteArray,
        paragraphTags: Set<String>,
        textTags: Set<String>,
        lineBreakTags: Set<String>
    ): String {
        val doc = newSafeXmlDocument(xmlBytes)
        val out = StringBuilder()

        fun collectParagraphText(node: Node, buf: StringBuilder) {
            when (node.nodeType) {
                Node.ELEMENT_NODE -> {
                    val tag = node.localTagName()
                    when {
                        tag in lineBreakTags -> buf.append('\n')
                        tag == "tab" -> buf.append('\t')
                        tag in textTags -> buf.append(node.textContent.orEmpty())
                        else -> {
                            val children = node.childNodes
                            for (i in 0 until children.length) {
                                collectParagraphText(children.item(i), buf)
                            }
                        }
                    }
                }
            }
        }

        fun walk(node: Node) {
            if (node.nodeType == Node.ELEMENT_NODE && node.localTagName() in paragraphTags) {
                val pBuf = StringBuilder()
                val children = node.childNodes
                for (i in 0 until children.length) {
                    collectParagraphText(children.item(i), pBuf)
                }
                val line = pBuf.toString().trim()
                if (line.isNotEmpty()) {
                    if (out.isNotEmpty()) out.append('\n')
                    out.append(line)
                }
                return
            }
            val children = node.childNodes
            for (i in 0 until children.length) {
                walk(children.item(i))
            }
        }

        walk(doc.documentElement)
        return out.toString().trim()
    }

    private fun parseXlsxSharedStrings(xmlBytes: ByteArray): List<String> {
        val doc = newSafeXmlDocument(xmlBytes)
        val items = mutableListOf<String>()

        fun walk(node: Node) {
            if (node.nodeType == Node.ELEMENT_NODE && node.localTagName() == "si") {
                val buf = StringBuilder()
                fun collectT(n: Node) {
                    if (n.nodeType == Node.ELEMENT_NODE && n.localTagName() == "t") {
                        buf.append(n.textContent.orEmpty())
                    } else {
                        val ch = n.childNodes
                        for (i in 0 until ch.length) collectT(ch.item(i))
                    }
                }
                collectT(node)
                items.add(buf.toString().trim())
                return
            }
            val children = node.childNodes
            for (i in 0 until children.length) walk(children.item(i))
        }

        walk(doc.documentElement)
        return items
    }

    private fun parseXlsxSheetRows(xmlBytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val doc = newSafeXmlDocument(xmlBytes)
        val rows = mutableListOf<List<String>>()

        fun walk(node: Node) {
            if (node.nodeType == Node.ELEMENT_NODE && node.localTagName() == "row") {
                val currentRow = mutableListOf<String>()
                val cells = node.childNodes
                for (i in 0 until cells.length) {
                    val cell = cells.item(i)
                    if (cell.nodeType == Node.ELEMENT_NODE && cell.localTagName() == "c") {
                        val el = cell as Element
                        val cellType = el.getAttribute("t").orEmpty()
                        val rawBuf = StringBuilder()
                        fun collectVal(n: Node) {
                            if (n.nodeType == Node.ELEMENT_NODE && (n.localTagName() == "v" || n.localTagName() == "t")) {
                                rawBuf.append(n.textContent.orEmpty())
                            } else {
                                val ch = n.childNodes
                                for (j in 0 until ch.length) collectVal(ch.item(j))
                            }
                        }
                        collectVal(cell)
                        val raw = rawBuf.toString().trim()
                        val resolved = if (cellType == "s") {
                            raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                        } else {
                            raw
                        }
                        if (resolved.isNotBlank()) currentRow.add(resolved)
                    }
                }
                if (currentRow.isNotEmpty()) rows.add(currentRow)
                return
            }
            val children = node.childNodes
            for (i in 0 until children.length) walk(children.item(i))
        }

        walk(doc.documentElement)
        return rows
    }
}
