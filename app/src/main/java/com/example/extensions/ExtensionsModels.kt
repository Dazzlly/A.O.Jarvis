package com.example.extensions

import com.example.data.RoutingMode

data class JarvisSkill(
    val id: String,
    val name: String,
    val description: String,
    val triggerCommand: String,
    val instructions: String,
    val category: String = "Geral",
    val enabled: Boolean = true
)

enum class PluginHttpMethod {
    GET,
    POST,
    PUT
}

data class JarvisPlugin(
    val id: String,
    val name: String,
    val description: String,
    val triggerKey: String,
    val endpointUrl: String,
    val httpMethod: PluginHttpMethod = PluginHttpMethod.POST,
    val authHeaderName: String = "Authorization",
    val hasAuthToken: Boolean = false,
    val maskedAuthToken: String = "",
    val bodyTemplate: String = """{"input":"{{input}}"}""",
    val enabled: Boolean = true
)

data class PluginExecutionResult(
    val pluginName: String,
    val triggerKey: String,
    val success: Boolean,
    val statusCode: Int,
    val output: String,
    val latencyMs: Long
)

data class JarvisAgent(
    val id: String,
    val name: String,
    val role: String,
    val systemPrompt: String,
    val preferredRoutingMode: RoutingMode? = null,
    val preferredExternalProviderId: String? = null,
    val preferredModel: String = "",
    val temperature: Float = 0.6f,
    val skillIds: List<String> = emptyList(),
    val pluginIds: List<String> = emptyList(),
    val isCodingAgent: Boolean = false,
    val isBuiltIn: Boolean = false
)

data class ParsedPluginInvocation(
    val triggerKey: String,
    val input: String
)

data class ParsedPluginResponse(
    val cleanText: String,
    val invocations: List<ParsedPluginInvocation>
)
