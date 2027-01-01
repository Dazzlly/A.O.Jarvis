package com.example.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Migração de dados da versão antiga (applicationId legado do Google AI Studio)
 * para o app com a identidade do Lucas.
 *
 * Decisão do Lucas (2026-12-31, ponto 2 das regras): o app passa a usar
 * `com.dazzlly.aojarvis`; para não perder histórico/configurações, esta
 * ferramenta importa os dados do caminho antigo.
 *
 * Caminhos reais de importação (sem fingir):
 * 1. Arquivo de backup JSON exportado por este app (SAF) — funciona sempre,
 *    sem root. É o caminho recomendado: exporte na versão antiga (ou nesta)
 *    e importe aqui.
 * 2. Leitura direta da pasta privada do pacote antigo — o Android NÃO deixa
 *    um app ler `/data/data/<outro pacote>` sem root, mesmo com
 *    MANAGE_EXTERNAL_STORAGE. Com root (su), copiamos banco/DataStore/prefs
 *    do pacote antigo e importamos. Sem root, a tela explica e indica o
 *    caminho 1.
 *
 * O que o backup cobre: tabelas do Room (conversas, mensagens, memórias,
 * comandos de voz, traces, logs), configurações do DataStore e
 * SharedPreferences. Segredos cifrados com chave do Keystore do app antigo
 * (ex.: tokens em SecureTokenStore) NÃO são migráveis entre pacotes — a
 * chave não sai do Keystore; esses itens precisam ser recadastrados.
 */
object LegacyDataMigration {

    const val LEGACY_PACKAGE = "com.aistudio.openjarvis.vkmqrx"
    const val CURRENT_PACKAGE = "com.dazzlly.aojarvis"
    private const val BACKUP_FORMAT = "aojarvis-backup"
    private const val BACKUP_VERSION = 1
    private const val DB_NAME = "openjarvis_local.db"

    data class MigrationReport(
        val ok: Boolean,
        val message: String,
        val tableRows: Map<String, Int> = emptyMap(),
        val settingsKeys: Int = 0,
        val sharedPrefsFiles: Int = 0
    )

    // ---------------------------------------------------------------- export

    /** Gera o JSON de backup completo deste app (para salvar via SAF). */
    suspend fun buildBackupJson(context: Context): String = withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("format", BACKUP_FORMAT)
        root.put("version", BACKUP_VERSION)
        root.put("sourcePackage", context.packageName)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("database", exportDatabase(context))
        root.put("settings", JSONObject(SettingsDataStore(context).exportRawPreferences()))
        root.put("sharedPreferences", exportSharedPreferences(context))
        root.toString(2)
    }

    private fun exportDatabase(context: Context): JSONObject {
        val dbFile = context.getDatabasePath(DB_NAME)
        if (!dbFile.exists()) return JSONObject()
        val db = SQLiteDatabase.openDatabase(
            dbFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY
        )
        return try {
            dumpDatabase(db)
        } finally {
            db.close()
        }
    }

    private fun dumpDatabase(db: SQLiteDatabase): JSONObject {
        val tables = JSONObject()
        db.rawQuery(
            "SELECT name FROM sqlite_master WHERE type='table' " +
                "AND name NOT LIKE 'sqlite_%' AND name != 'android_metadata' " +
                "AND name != 'room_master_table'",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val table = cursor.getString(0)
                val rows = JSONArray()
                db.rawQuery("SELECT * FROM \"$table\"", null).use { rowCursor ->
                    while (rowCursor.moveToNext()) {
                        val row = JSONObject()
                        for (i in 0 until rowCursor.columnCount) {
                            val name = rowCursor.getColumnName(i)
                            when (rowCursor.getType(i)) {
                                android.database.Cursor.FIELD_TYPE_NULL ->
                                    row.put(name, JSONObject.NULL)
                                android.database.Cursor.FIELD_TYPE_INTEGER ->
                                    row.put(name, rowCursor.getLong(i))
                                android.database.Cursor.FIELD_TYPE_FLOAT ->
                                    row.put(name, rowCursor.getDouble(i))
                                android.database.Cursor.FIELD_TYPE_BLOB ->
                                    row.put(
                                        name,
                                        android.util.Base64.encodeToString(
                                            rowCursor.getBlob(i), android.util.Base64.NO_WRAP
                                        )
                                    )
                                else -> row.put(name, rowCursor.getString(i))
                            }
                        }
                        rows.put(row)
                    }
                }
                tables.put(table, rows)
            }
        }
        return tables
    }

    private fun exportSharedPreferences(context: Context): JSONObject {
        val result = JSONObject()
        val dir = File(context.applicationInfo.dataDir, "shared_prefs")
        dir.listFiles { f -> f.extension == "xml" }?.forEach { file ->
            val name = file.nameWithoutExtension
            val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
            val entries = JSONObject()
            for ((key, value) in prefs.all) {
                entries.put(key, wrapTyped(value))
            }
            result.put(name, entries)
        }
        return result
    }

    private fun wrapTyped(value: Any?): JSONObject {
        val obj = JSONObject()
        when (value) {
            null -> obj.put("t", "null")
            is Boolean -> { obj.put("t", "boolean"); obj.put("v", value) }
            is Int -> { obj.put("t", "int"); obj.put("v", value) }
            is Long -> { obj.put("t", "long"); obj.put("v", value) }
            is Float -> { obj.put("t", "float"); obj.put("v", value.toDouble()) }
            is Double -> { obj.put("t", "double"); obj.put("v", value) }
            is Set<*> -> {
                obj.put("t", "stringSet")
                obj.put("v", JSONArray(value.map { it.toString() }))
            }
            else -> { obj.put("t", "string"); obj.put("v", value.toString()) }
        }
        return obj
    }

    // ---------------------------------------------------------------- import

    /** Importa um arquivo de backup JSON escolhido pelo usuário (SAF). */
    suspend fun importBackupFromUri(context: Context, uri: Uri): MigrationReport =
        withContext(Dispatchers.IO) {
            val text = context.contentResolver.openInputStream(uri)
                ?.bufferedReader()?.use { it.readText() }
                ?: return@withContext MigrationReport(false, "Não consegui abrir o arquivo escolhido.")
            importBackupJson(context, text)
        }

    suspend fun importBackupJson(context: Context, text: String): MigrationReport {
        val root = runCatching { JSONObject(text) }.getOrNull()
            ?: return MigrationReport(false, "Arquivo inválido: não é um backup JSON do A.O.Jarvis.")
        if (root.optString("format") != BACKUP_FORMAT) {
            return MigrationReport(
                false,
                "Arquivo inválido: formato \"${root.optString("format")}\" não é um backup do A.O.Jarvis."
            )
        }
        val tableRows = importDatabase(context, root.optJSONObject("database") ?: JSONObject())
        val settings = root.optJSONObject("settings") ?: JSONObject()
        val settingsCount = SettingsDataStore(context).importRawPreferences(settings)
        val prefsCount = importSharedPreferences(
            context, root.optJSONObject("sharedPreferences") ?: JSONObject()
        )
        val totalRows = tableRows.values.sum()
        return MigrationReport(
            ok = true,
            message = "Importado: $totalRows registros do histórico, " +
                "$settingsCount configurações e $prefsCount arquivos de preferências. " +
                "Feche e reabra o app para tudo recarregar.",
            tableRows = tableRows,
            settingsKeys = settingsCount,
            sharedPrefsFiles = prefsCount
        )
    }

    private fun importDatabase(context: Context, tables: JSONObject): Map<String, Int> {
        val counts = mutableMapOf<String, Int>()
        val db = JarvisDatabase.getInstance(context).openHelper.writableDatabase
        db.beginTransaction()
        try {
            val names = tables.keys()
            while (names.hasNext()) {
                val table = names.next()
                val rows = tables.optJSONArray(table) ?: continue
                // Só importa tabelas/colunas que existem no schema atual.
                val columns = mutableSetOf<String>()
                db.query("PRAGMA table_info(\"$table\")").use { c ->
                    while (c.moveToNext()) columns.add(c.getString(1))
                }
                if (columns.isEmpty()) continue
                var inserted = 0
                for (i in 0 until rows.length()) {
                    val row = rows.optJSONObject(i) ?: continue
                    val cols = mutableListOf<String>()
                    val values = mutableListOf<Any?>()
                    val keys = row.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        if (key !in columns) continue
                        cols.add("\"$key\"")
                        val v = row.opt(key)
                        values.add(if (v == JSONObject.NULL) null else v)
                    }
                    if (cols.isEmpty()) continue
                    val placeholders = cols.joinToString(",") { "?" }
                    db.execSQL(
                        "INSERT OR REPLACE INTO \"$table\" (${cols.joinToString(",")}) " +
                            "VALUES ($placeholders)",
                        values.toTypedArray()
                    )
                    inserted++
                }
                counts[table] = inserted
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return counts
    }

    private fun importSharedPreferences(context: Context, all: JSONObject): Int {
        var files = 0
        val names = all.keys()
        while (names.hasNext()) {
            val name = names.next()
            val entries = all.optJSONObject(name) ?: continue
            val editor = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit()
            val keys = entries.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val wrapped = entries.optJSONObject(key) ?: continue
                when (wrapped.optString("t")) {
                    "boolean" -> editor.putBoolean(key, wrapped.optBoolean("v"))
                    "int" -> editor.putInt(key, wrapped.optInt("v"))
                    "long" -> editor.putLong(key, wrapped.optLong("v"))
                    "float" -> editor.putFloat(key, wrapped.optDouble("v").toFloat())
                    "stringSet" -> {
                        val arr = wrapped.optJSONArray("v") ?: JSONArray()
                        val set = mutableSetOf<String>()
                        for (i in 0 until arr.length()) set.add(arr.optString(i))
                        editor.putStringSet(key, set)
                    }
                    "string" -> editor.putString(key, wrapped.optString("v"))
                }
            }
            editor.apply()
            files++
        }
        return files
    }

    // ------------------------------------------------- leitura direta (root)

    /**
     * Tenta importar direto da pasta privada do pacote antigo.
     * Sem root o Android bloqueia — nesse caso retorna relatório honesto
     * indicando o caminho do arquivo de backup.
     */
    suspend fun importFromLegacyPackage(context: Context): MigrationReport =
        withContext(Dispatchers.IO) {
            val legacyDb = File("/data/data/$LEGACY_PACKAGE/databases/$DB_NAME")
            val staged = File(context.cacheDir, "legacy_migration")
            staged.mkdirs()
            val stagedDb = File(staged, DB_NAME)

            val copied = when {
                legacyDb.canRead() -> runCatching {
                    legacyDb.copyTo(stagedDb, overwrite = true); true
                }.getOrDefault(false)
                else -> copyWithRoot(legacyDb.absolutePath, stagedDb.absolutePath)
            }

            if (!copied || !stagedDb.exists() || stagedDb.length() == 0L) {
                return@withContext MigrationReport(
                    ok = false,
                    message = "Não consegui ler os dados do app antigo ($LEGACY_PACKAGE): " +
                        "o Android bloqueia a pasta privada de outro app sem root. " +
                        "Caminho que funciona: na versão antiga, use \"Exportar backup\" " +
                        "nesta mesma tela, salve o arquivo e depois importe aqui. " +
                        "Com root liberado para este app, toque de novo neste botão."
                )
            }

            val db = SQLiteDatabase.openDatabase(
                stagedDb.absolutePath, null, SQLiteDatabase.OPEN_READONLY
            )
            val tables = try {
                dumpDatabase(db)
            } finally {
                db.close()
            }
            val counts = importDatabase(context, tables)
            val total = counts.values.sum()
            MigrationReport(
                ok = true,
                message = "Importado direto do app antigo: $total registros do histórico " +
                    "(conversas, memórias, comandos). Configurações do DataStore antigo " +
                    "não vêm por este caminho — use o arquivo de backup para elas. " +
                    "Feche e reabra o app.",
                tableRows = counts
            )
        }

    private fun copyWithRoot(source: String, dest: String): Boolean {
        return runCatching {
            val process = ProcessBuilder("su", "-c", "cp '$source' '$dest' && chmod 644 '$dest'")
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(15, java.util.concurrent.TimeUnit.SECONDS)
            if (!finished) process.destroyForcibly()
            finished && process.exitValue() == 0 && File(dest).exists()
        }.getOrDefault(false)
    }

    /** O app antigo ainda está instalado neste aparelho? */
    fun isLegacyInstalled(context: Context): Boolean = runCatching {
        context.packageManager.getPackageInfo(LEGACY_PACKAGE, 0)
        true
    }.getOrDefault(false)
}
