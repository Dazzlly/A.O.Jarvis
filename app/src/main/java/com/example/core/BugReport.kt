package com.example.core

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.BuildConfig
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Report de bug direto no GitHub (DECIDIDO 6).
 *
 * Privacidade: nada sai do aparelho sem o Lucas revisar o texto exato e
 * confirmar. Com token GitHub dele, cria a issue via API; sem token, abre
 * a página de nova issue pré-preenchida no navegador. A API do GitHub não
 * anexa imagem em issue: o print é salvo em Pictures/A.O.Jarvis e
 * compartilhável; a issue registra o nome do arquivo para ele anexar.
 */
object BugReport {

    const val REPO = "Dazzlly/A.O.Jarvis"

    /** Caminho da tela atual, atualizado pelas telas principais. */
    @Volatile var currentScreenPath: String = "Configurações"

    data class Draft(
        val title: String,
        val body: String,
        val screenshotFile: File?
    )

    fun captureScreenshot(activity: Activity): File? = runCatching {
        val decor = activity.window.decorView
        val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bitmap))
        val dir = File(activity.cacheDir, "bug-reports").apply { mkdirs() }
        val file = File(dir, "bug-${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        file
    }.getOrNull()

    fun saveScreenshotToPictures(context: Context, source: File): String? = runCatching {
        val name = source.name
        val values = android.content.ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/A.O.Jarvis")
            }
        }
        val uri = context.contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
        ) ?: return null
        context.contentResolver.openOutputStream(uri)?.use { out ->
            source.inputStream().use { it.copyTo(out) }
        }
        "Pictures/A.O.Jarvis/$name"
    }.getOrNull()

    fun buildDraft(userText: String, screenPath: String, screenshot: File?): Draft {
        val title = "[Bug] " + userText.lineSequence().firstOrNull()
            ?.take(80)?.ifBlank { "Relato do app" } ?: "Relato do app"
        val body = buildString {
            appendLine("## Relato")
            appendLine(userText.ifBlank { "(sem texto)" })
            appendLine()
            appendLine("## Contexto automático")
            appendLine("- Tela: $screenPath")
            appendLine("- App: A.O.Jarvis ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})")
            appendLine("- Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("- Aparelho: ${Build.MANUFACTURER} ${Build.MODEL}")
            if (screenshot != null) {
                appendLine("- Print: ${screenshot.name} (salvo em Pictures/A.O.Jarvis; anexar nesta issue)")
            }
            appendLine()
            appendLine("_Report gerado pelo botão Reportar bug do app, revisado e confirmado pelo usuário._")
        }
        return Draft(title, body, screenshot)
    }

    /** Cria a issue via API com o token do usuário. Retorna a URL da issue. */
    fun createIssueWithToken(token: String, draft: Draft): String {
        val conn = (URL("https://api.github.com/repos/$REPO/issues")
            .openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
        }
        val payload = JSONObject()
            .put("title", draft.title)
            .put("body", draft.body)
            .put("labels", org.json.JSONArray().put("bug"))
        conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()?.readText().orEmpty()
        check(code in 200..299) { "GitHub respondeu $code: ${text.take(200)}" }
        return JSONObject(text).optString("html_url")
    }

    /** Fallback sem token: nova issue pré-preenchida no navegador. */
    fun openPrefilledIssue(context: Context, draft: Draft) {
        val url = "https://github.com/$REPO/issues/new" +
            "?title=" + URLEncoder.encode(draft.title, "UTF-8") +
            "&body=" + URLEncoder.encode(draft.body, "UTF-8") +
            "&labels=bug"
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun shareScreenshot(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(
            context, "${context.packageName}.fileprovider", file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(
            Intent.createChooser(intent, "Compartilhar print do bug")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
