package com.example.extensions

import android.content.Context
import android.util.Log
import com.example.data.RoutingMode
import com.example.engine.ExternalAiEndpointResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit

private const val TAG = "ExtensionsRepository"
private const val PREFS_NAME = "jarvis_extensions_store"
private const val KEY_SKILLS = "skills_json"
private const val KEY_PLUGINS = "plugins_json"
private const val KEY_AGENTS = "agents_json"
private const val KEY_SEEDED = "seeded_v1"
private const val KEY_PLUGIN_TOKEN_PREFIX = "plugin_token_"
private const val MAX_PLUGIN_RESPONSE_CHARS = 3500

/**
 * Gerenciador local persistente de Skills, Plugins (webhooks/APIs HTTP) e Agentes
 * personalizados para o A.O.Jarvis.
 */
class ExtensionsRepository(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val _skills = MutableStateFlow<List<JarvisSkill>>(emptyList())
    val skills: StateFlow<List<JarvisSkill>> = _skills.asStateFlow()

    private val _plugins = MutableStateFlow<List<JarvisPlugin>>(emptyList())
    val plugins: StateFlow<List<JarvisPlugin>> = _plugins.asStateFlow()

    private val _agents = MutableStateFlow<List<JarvisAgent>>(emptyList())
    val agents: StateFlow<List<JarvisAgent>> = _agents.asStateFlow()

    init {
        loadOrSeed()
    }

    fun getAgentById(id: String?): JarvisAgent? {
        if (id.isNullOrBlank()) return _agents.value.firstOrNull()
        return _agents.value.firstOrNull { it.id == id } ?: _agents.value.firstOrNull()
    }

    // --- Skills CRUD ---
    fun saveSkill(
        id: String?,
        name: String,
        description: String,
        triggerCommand: String,
        instructions: String,
        category: String,
        enabled: Boolean = true
    ): JarvisSkill {
        val resolvedId = id?.takeIf { it.isNotBlank() } ?: "skill_${UUID.randomUUID().toString().take(8)}"
        val normalizedTrigger = triggerCommand.trim().let { raw ->
            if (raw.isBlank()) "" else if (raw.startsWith("/")) raw.lowercase() else "/${raw.lowercase()}"
        }
        val skill = JarvisSkill(
            id = resolvedId,
            name = name.trim().ifBlank { "Nova Skill" },
            description = description.trim(),
            triggerCommand = normalizedTrigger,
            instructions = instructions.trim(),
            category = category.trim().ifBlank { "Geral" },
            enabled = enabled
        )
        val updated = _skills.value.toMutableList()
        val idx = updated.indexOfFirst { it.id == resolvedId }
        if (idx >= 0) updated[idx] = skill else updated.add(skill)
        persistSkills(updated)
        return skill
    }

    fun toggleSkill(skillId: String) {
        persistSkills(_skills.value.map { if (it.id == skillId) it.copy(enabled = !it.enabled) else it })
    }

    fun deleteSkill(skillId: String) {
        persistSkills(_skills.value.filterNot { it.id == skillId })
    }

    // --- Plugins CRUD ---
    fun savePlugin(
        id: String?,
        name: String,
        description: String,
        triggerKey: String,
        endpointUrl: String,
        httpMethod: PluginHttpMethod,
        authHeaderName: String,
        authTokenInput: String?,
        bodyTemplate: String,
        enabled: Boolean = true
    ): JarvisPlugin {
        val resolvedId = id?.takeIf { it.isNotBlank() } ?: "plugin_${UUID.randomUUID().toString().take(8)}"
        val cleanTrigger = triggerKey.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "_")
            .ifBlank { "tool_${resolvedId.takeLast(4)}" }

        if (!authTokenInput.isNullOrBlank()) {
            prefs.edit().putString("$KEY_PLUGIN_TOKEN_PREFIX$resolvedId", authTokenInput.trim()).apply()
        }
        val savedToken = prefs.getString("$KEY_PLUGIN_TOKEN_PREFIX$resolvedId", null)?.takeIf { it.isNotBlank() }

        val plugin = JarvisPlugin(
            id = resolvedId,
            name = name.trim().ifBlank { "Novo Plugin" },
            description = description.trim(),
            triggerKey = cleanTrigger,
            endpointUrl = endpointUrl.trim(),
            httpMethod = httpMethod,
            authHeaderName = authHeaderName.trim().ifBlank { "Authorization" },
            hasAuthToken = savedToken != null,
            maskedAuthToken = ExternalAiEndpointResolver.maskApiKey(savedToken),
            bodyTemplate = bodyTemplate.trim().ifBlank { """{"input":"{{input}}"}""" },
            enabled = enabled
        )
        val updated = _plugins.value.toMutableList()
        val idx = updated.indexOfFirst { it.id == resolvedId }
        if (idx >= 0) updated[idx] = plugin else updated.add(plugin)
        persistPlugins(updated)
        return plugin
    }

    fun togglePlugin(pluginId: String) {
        persistPlugins(_plugins.value.map { if (it.id == pluginId) it.copy(enabled = !it.enabled) else it })
    }

    fun deletePlugin(pluginId: String) {
        prefs.edit().remove("$KEY_PLUGIN_TOKEN_PREFIX$pluginId").apply()
        persistPlugins(_plugins.value.filterNot { it.id == pluginId })
    }

    // --- Agents CRUD ---
    fun saveAgent(
        id: String?,
        name: String,
        role: String,
        systemPrompt: String,
        preferredRoutingMode: RoutingMode?,
        preferredExternalProviderId: String?,
        preferredModel: String,
        temperature: Float,
        skillIds: List<String>,
        pluginIds: List<String>,
        isCodingAgent: Boolean
    ): JarvisAgent {
        val resolvedId = id?.takeIf { it.isNotBlank() } ?: "agent_${UUID.randomUUID().toString().take(8)}"
        val existingBuiltIn = _agents.value.firstOrNull { it.id == resolvedId }?.isBuiltIn == true
        val agent = JarvisAgent(
            id = resolvedId,
            name = name.trim().ifBlank { "Agente Personalizado" },
            role = role.trim().ifBlank { "Especialista" },
            systemPrompt = systemPrompt.trim(),
            preferredRoutingMode = preferredRoutingMode,
            preferredExternalProviderId = preferredExternalProviderId?.takeIf { it.isNotBlank() },
            preferredModel = preferredModel.trim(),
            temperature = temperature.coerceIn(0f, 1.3f),
            skillIds = skillIds.distinct(),
            pluginIds = pluginIds.distinct(),
            isCodingAgent = isCodingAgent,
            isBuiltIn = existingBuiltIn
        )
        val updated = _agents.value.toMutableList()
        val idx = updated.indexOfFirst { it.id == resolvedId }
        if (idx >= 0) updated[idx] = agent else updated.add(agent)
        persistAgents(updated)
        return agent
    }

    fun deleteAgent(agentId: String) {
        if (agentId == DEFAULT_AGENT_ID) return
        persistAgents(_agents.value.filterNot { it.id == agentId })
    }

    fun clearAllCustomData(): Int {
        val removed = _skills.value.size + _plugins.value.size + _agents.value.count { !it.isBuiltIn }
        prefs.edit().clear().apply()
        _skills.value = emptyList()
        _plugins.value = emptyList()
        _agents.value = _agents.value.filter { it.isBuiltIn }
        return removed
    }

    /**
     * Executa uma chamada HTTP real de um plugin validando esquema/URL e substituindo `{{input}}`.
     */
    suspend fun executePlugin(
        triggerOrId: String,
        input: String
    ): PluginExecutionResult = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val plugin = _plugins.value.firstOrNull {
            it.id == triggerOrId || it.triggerKey.equals(triggerOrId.trim(), ignoreCase = true)
        }
        if (plugin == null) {
            return@withContext PluginExecutionResult(
                pluginName = triggerOrId,
                triggerKey = triggerOrId,
                success = false,
                statusCode = 0,
                output = "Plugin \"$triggerOrId\" não encontrado.",
                latencyMs = 1L
            )
        }
        val validatedUrl = ExternalAiEndpointResolver.validateBaseUrl(plugin.endpointUrl).getOrElse { err ->
            return@withContext PluginExecutionResult(
                pluginName = plugin.name,
                triggerKey = plugin.triggerKey,
                success = false,
                statusCode = 0,
                output = err.message ?: "URL de plugin inválida.",
                latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            )
        }

        val finalUrl = if (validatedUrl.contains("{{input}}")) {
            val encoded = URLEncoder.encode(input, "UTF-8")
            validatedUrl.replace("{{input}}", encoded)
        } else {
            validatedUrl
        }

        val token = prefs.getString("$KEY_PLUGIN_TOKEN_PREFIX${plugin.id}", null)?.takeIf { it.isNotBlank() }

        runCatching {
            val reqBuilder = Request.Builder()
                .url(finalUrl)
                .header("Accept", "application/json, text/plain")
                .header("User-Agent", "A.O.Jarvis-Plugin/1.5")

            if (token != null && plugin.authHeaderName.isNotBlank()) {
                reqBuilder.header(plugin.authHeaderName, token)
            }

            when (plugin.httpMethod) {
                PluginHttpMethod.GET -> reqBuilder.get()
                PluginHttpMethod.POST -> {
                    val bodyStr = renderBodyTemplate(plugin.bodyTemplate, input)
                    reqBuilder.post(bodyStr.toRequestBody(jsonMediaType))
                }

                PluginHttpMethod.PUT -> {
                    val bodyStr = renderBodyTemplate(plugin.bodyTemplate, input)
                    reqBuilder.put(bodyStr.toRequestBody(jsonMediaType))
                }
            }

            httpClient.newCall(reqBuilder.build()).execute().use { response ->
                val raw = response.body?.string().orEmpty().take(MAX_PLUGIN_RESPONSE_CHARS)
                val elapsed = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                PluginExecutionResult(
                    pluginName = plugin.name,
                    triggerKey = plugin.triggerKey,
                    success = response.isSuccessful,
                    statusCode = response.code,
                    output = raw.ifBlank { "HTTP ${response.code} (sem corpo)" },
                    latencyMs = elapsed
                )
            }
        }.getOrElse { err ->
            PluginExecutionResult(
                pluginName = plugin.name,
                triggerKey = plugin.triggerKey,
                success = false,
                statusCode = 0,
                output = err.localizedMessage ?: "Falha na chamada do plugin.",
                latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            )
        }
    }

    /**
     * Compõe o contexto extra de Agente + Skills + Plugins disponíveis para injetar
     * no prompt de sistema de qualquer provedor (Gemini, Claude, OpenAI, Ollama).
     */
    fun buildExtensionsSystemAddendum(
        activeAgentId: String,
        userPrompt: String
    ): String {
        val agent = getAgentById(activeAgentId)
        val activeSkills = resolveActiveSkills(agent, userPrompt)
        val activePlugins = resolveActivePlugins(agent)
        return composeExtensionsAddendum(agent, activeSkills, activePlugins)
    }

    private fun resolveActiveSkills(agent: JarvisAgent?, userPrompt: String): List<JarvisSkill> {
        val lowerPrompt = userPrompt.trim().lowercase()
        val agentSkillSet = agent?.skillIds?.toSet().orEmpty()
        return _skills.value.filter { skill ->
            val explicitTrigger = skill.triggerCommand.isNotBlank() && lowerPrompt.startsWith(skill.triggerCommand.lowercase())
            val enabledGloballyOrByAgent = skill.enabled && (agentSkillSet.isEmpty() || skill.id in agentSkillSet)
            explicitTrigger || enabledGloballyOrByAgent
        }
    }

    private fun resolveActivePlugins(agent: JarvisAgent?): List<JarvisPlugin> {
        val agentPluginSet = agent?.pluginIds?.toSet().orEmpty()
        return _plugins.value.filter { plugin ->
            plugin.enabled && plugin.endpointUrl.isNotBlank() &&
                (agentPluginSet.isEmpty() || plugin.id in agentPluginSet)
        }
    }

    private fun loadOrSeed() {
        val alreadySeeded = prefs.getBoolean(KEY_SEEDED, false)
        if (!alreadySeeded) {
            persistSkills(defaultSkills())
            persistPlugins(emptyList())
            persistAgents(defaultAgents())
            prefs.edit().putBoolean(KEY_SEEDED, true).apply()
            return
        }
        _skills.value = parseSkillsJson(prefs.getString(KEY_SKILLS, null)).ifEmpty { defaultSkills() }
        _plugins.value = parsePluginsJson(prefs.getString(KEY_PLUGINS, null))
        _agents.value = parseAgentsJson(prefs.getString(KEY_AGENTS, null)).ifEmpty { defaultAgents() }
    }

    private fun persistSkills(list: List<JarvisSkill>) {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("name", s.name)
                    .put("description", s.description)
                    .put("triggerCommand", s.triggerCommand)
                    .put("instructions", s.instructions)
                    .put("category", s.category)
                    .put("enabled", s.enabled)
            )
        }
        prefs.edit().putString(KEY_SKILLS, arr.toString()).apply()
        _skills.value = list
    }

    private fun persistPlugins(list: List<JarvisPlugin>) {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("description", p.description)
                    .put("triggerKey", p.triggerKey)
                    .put("endpointUrl", p.endpointUrl)
                    .put("httpMethod", p.httpMethod.name)
                    .put("authHeaderName", p.authHeaderName)
                    .put("bodyTemplate", p.bodyTemplate)
                    .put("enabled", p.enabled)
            )
        }
        prefs.edit().putString(KEY_PLUGINS, arr.toString()).apply()
        _plugins.value = list
    }

    private fun persistAgents(list: List<JarvisAgent>) {
        val arr = JSONArray()
        list.forEach { a ->
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("name", a.name)
                    .put("role", a.role)
                    .put("systemPrompt", a.systemPrompt)
                    .put("preferredRoutingMode", a.preferredRoutingMode?.name ?: "")
                    .put("preferredExternalProviderId", a.preferredExternalProviderId ?: "")
                    .put("preferredModel", a.preferredModel)
                    .put("temperature", a.temperature.toDouble())
                    .put("skillIds", JSONArray(a.skillIds))
                    .put("pluginIds", JSONArray(a.pluginIds))
                    .put("isCodingAgent", a.isCodingAgent)
                    .put("isBuiltIn", a.isBuiltIn)
            )
        }
        prefs.edit().putString(KEY_AGENTS, arr.toString()).apply()
        _agents.value = list
    }

    private fun parseSkillsJson(raw: String?): List<JarvisSkill> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                JarvisSkill(
                    id = obj.optString("id").ifBlank { return@mapNotNull null },
                    name = obj.optString("name", "Skill"),
                    description = obj.optString("description", ""),
                    triggerCommand = obj.optString("triggerCommand", ""),
                    instructions = obj.optString("instructions", ""),
                    category = obj.optString("category", "Geral"),
                    enabled = obj.optBoolean("enabled", true)
                )
            }
        }.onFailure { Log.w(TAG, "Failed parsing skills: ${it.message}") }.getOrDefault(emptyList())
    }

    private fun parsePluginsJson(raw: String?): List<JarvisPlugin> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = obj.optString("id").ifBlank { return@mapNotNull null }
                val token = prefs.getString("$KEY_PLUGIN_TOKEN_PREFIX$id", null)?.takeIf { it.isNotBlank() }
                JarvisPlugin(
                    id = id,
                    name = obj.optString("name", "Plugin"),
                    description = obj.optString("description", ""),
                    triggerKey = obj.optString("triggerKey", "plugin"),
                    endpointUrl = obj.optString("endpointUrl", ""),
                    httpMethod = runCatching {
                        PluginHttpMethod.valueOf(obj.optString("httpMethod", PluginHttpMethod.POST.name))
                    }.getOrDefault(PluginHttpMethod.POST),
                    authHeaderName = obj.optString("authHeaderName", "Authorization"),
                    hasAuthToken = token != null,
                    maskedAuthToken = ExternalAiEndpointResolver.maskApiKey(token),
                    bodyTemplate = obj.optString("bodyTemplate", """{"input":"{{input}}"}"""),
                    enabled = obj.optBoolean("enabled", true)
                )
            }
        }.onFailure { Log.w(TAG, "Failed parsing plugins: ${it.message}") }.getOrDefault(emptyList())
    }

    private fun parseAgentsJson(raw: String?): List<JarvisAgent> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val routingRaw = obj.optString("preferredRoutingMode", "")
                val routing = routingRaw.takeIf { it.isNotBlank() }?.let {
                    runCatching { RoutingMode.valueOf(it) }.getOrNull()
                }
                val skillArr = obj.optJSONArray("skillIds") ?: JSONArray()
                val pluginArr = obj.optJSONArray("pluginIds") ?: JSONArray()
                JarvisAgent(
                    id = obj.optString("id").ifBlank { return@mapNotNull null },
                    name = obj.optString("name", "Agente"),
                    role = obj.optString("role", "Assistente"),
                    systemPrompt = obj.optString("systemPrompt", ""),
                    preferredRoutingMode = routing,
                    preferredExternalProviderId = obj.optString("preferredExternalProviderId", "").ifBlank { null },
                    preferredModel = obj.optString("preferredModel", ""),
                    temperature = obj.optDouble("temperature", 0.6).toFloat(),
                    skillIds = (0 until skillArr.length()).mapNotNull { idx -> skillArr.optString(idx).takeIf { it.isNotBlank() } },
                    pluginIds = (0 until pluginArr.length()).mapNotNull { idx -> pluginArr.optString(idx).takeIf { it.isNotBlank() } },
                    isCodingAgent = obj.optBoolean("isCodingAgent", false),
                    isBuiltIn = obj.optBoolean("isBuiltIn", false)
                )
            }
        }.onFailure { Log.w(TAG, "Failed parsing agents: ${it.message}") }.getOrDefault(emptyList())
    }

    companion object {
        const val DEFAULT_AGENT_ID = "agent_default"
        private val PLUGIN_TAG_REGEX = Regex("""\[\[PLUGIN:([a-zA-Z0-9_-]+)\|(.*?)]]""")

        fun renderBodyTemplate(template: String, input: String): String {
            val escaped = JSONObject.quote(input).removeSurrounding("\"")
            return template.replace("{{input}}", escaped)
        }

        fun parsePluginInvocations(text: String): ParsedPluginResponse {
            val invocations = mutableListOf<ParsedPluginInvocation>()
            PLUGIN_TAG_REGEX.findAll(text).forEach { match ->
                val key = match.groupValues[1].trim()
                val arg = match.groupValues[2].trim()
                if (key.isNotBlank()) {
                    invocations.add(ParsedPluginInvocation(triggerKey = key, input = arg))
                }
            }
            val cleaned = PLUGIN_TAG_REGEX.replace(text, "").trim()
            return ParsedPluginResponse(cleanText = cleaned, invocations = invocations)
        }

        fun composeExtensionsAddendum(
            agent: JarvisAgent?,
            skills: List<JarvisSkill>,
            plugins: List<JarvisPlugin>
        ): String = buildString {
            if (agent != null && agent.id != DEFAULT_AGENT_ID) {
                append("\n[Agente Ativo: ${agent.name} — ${agent.role}]\n")
                if (agent.systemPrompt.isNotBlank()) {
                    append(agent.systemPrompt.trim())
                    append("\n")
                }
            }
            if (skills.isNotEmpty()) {
                append("\n[Skills Ativas]\n")
                skills.forEach { s ->
                    val trig = if (s.triggerCommand.isNotBlank()) " (${s.triggerCommand})" else ""
                    append("- ${s.name}$trig: ${s.instructions}\n")
                }
            }
            if (plugins.isNotEmpty()) {
                append("\n[Plugins HTTP Disponíveis]\n")
                append("Quando precisar acionar um plugin externo, inclua a tag [[PLUGIN:chave|entrada]] na resposta:\n")
                plugins.forEach { p ->
                    append("- chave=${p.triggerKey} (${p.name}): ${p.description}\n")
                }
            }
        }.trim()

        private fun defaultSkills(): List<JarvisSkill> = listOf(
            JarvisSkill(
                id = "skill_code_review",
                name = "Code Review Sênior",
                description = "Analisa bugs, segurança, performance e clareza arquitetural.",
                triggerCommand = "/review",
                instructions = "Ao revisar código, liste problemas críticos de segurança/bugs primeiro, depois sugestões práticas com patches objetivos.",
                category = "Engenharia",
                enabled = true
            ),
            JarvisSkill(
                id = "skill_concise_summary",
                name = "Resumo Executivo",
                description = "Transforma textos longos em pontos-chave diretos.",
                triggerCommand = "/resumo",
                instructions = "Resuma de forma objetiva em 3 a 5 tópicos claros, destacando decisões e próximos passos.",
                category = "Produtividade",
                enabled = true
            ),
            JarvisSkill(
                id = "skill_arch_design",
                name = "Arquiteto Clean Code",
                description = "Projeta soluções modulares com foco em manutenibilidade.",
                triggerCommand = "/arquitetura",
                instructions = "Antes de escrever código, defina responsabilidades claras, contratos de dados e trade-offs técnicos.",
                category = "Engenharia",
                enabled = false
            )
        )

        private fun defaultAgents(): List<JarvisAgent> = listOf(
            JarvisAgent(
                id = DEFAULT_AGENT_ID,
                name = "Jarvis Geral",
                role = "Assistente Pessoal",
                systemPrompt = "Você é o A.O.Jarvis, direto, útil e organizado em português do Brasil.",
                preferredRoutingMode = null,
                temperature = 0.6f,
                skillIds = emptyList(),
                pluginIds = emptyList(),
                isCodingAgent = false,
                isBuiltIn = true
            ),
            JarvisAgent(
                id = "agent_coder",
                name = "Jarvis Code",
                role = "Engenheiro Autônomo (ClaudeCode / Codex)",
                systemPrompt = "Você é um engenheiro de software sênior focado em código limpo, patches mínimos precisos, testes e diagnósticos objetivos.",
                preferredRoutingMode = null,
                temperature = 0.2f,
                skillIds = listOf("skill_code_review", "skill_arch_design"),
                pluginIds = emptyList(),
                isCodingAgent = true,
                isBuiltIn = true
            ),
            JarvisAgent(
                id = "agent_researcher",
                name = "Estrategista",
                role = "Síntese & Planejamento",
                systemPrompt = "Organize ideias complexas em planos claros com prioridades, riscos e entregas verificáveis.",
                preferredRoutingMode = null,
                temperature = 0.5f,
                skillIds = listOf("skill_concise_summary"),
                pluginIds = emptyList(),
                isCodingAgent = false,
                isBuiltIn = true
            )
        )
    }
}
