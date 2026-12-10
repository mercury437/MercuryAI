package com.mercury.ai

import com.intellij.credentialStore.CredentialAttributes
import com.intellij.credentialStore.generateServiceName
import com.intellij.ide.passwordSafe.PasswordSafe
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage

enum class MercuryProvider(
    val id: String,
    val label: String,
    val defaultBaseUrl: String,
    val defaultModel: String
) {
    OPENAI("OPENAI", "OpenAI-compatible", "https://api.openai.com/v1", ""),
    ANTHROPIC("ANTHROPIC", "Anthropic", "https://api.anthropic.com", "claude-sonnet-5-5");

    companion object {
        fun from(id: String): MercuryProvider = values().firstOrNull { it.id == id } ?: OPENAI
    }
}

/** Everything needed to make one request. The key is read from the secure store, never from settings. */
data class ProviderConfig(
    val provider: MercuryProvider,
    val baseUrl: String,
    val model: String,
    val apiKey: String
)

/**
 * Non-secret provider settings, stored at application level (shared by all projects).
 * The API key lives in [MercurySecrets].
 */
@Service(Service.Level.APP)
@State(name = "MercuryAISettings", storages = [Storage("mercury-ai.xml")])
class MercurySettings : PersistentStateComponent<MercurySettings.State> {

    class State {
        @JvmField
        var provider: String = MercuryProvider.OPENAI.id

        @JvmField
        var baseUrl: String = ""

        @JvmField
        var model: String = ""
    }

    private var state = State()

    override fun getState(): State = state

    override fun loadState(state: State) {
        this.state = state
    }

    var provider: MercuryProvider
        get() = MercuryProvider.from(state.provider)
        set(value) {
            state.provider = value.id
        }

    var baseUrl: String
        get() = state.baseUrl.ifBlank { provider.defaultBaseUrl }
        set(value) {
            state.baseUrl = value
        }

    var model: String
        get() = state.model.ifBlank { provider.defaultModel }
        set(value) {
            state.model = value
        }

    companion object {
        fun getInstance(): MercurySettings =
            ApplicationManager.getApplication().getService(MercurySettings::class.java)
    }
}

/** API key storage in the IDE's secure password store. Call from a background thread. */
object MercurySecrets {
    private val attributes = CredentialAttributes(generateServiceName("MercuryAI", "provider-api-key"))

    fun get(): String? = PasswordSafe.instance.getPassword(attributes)

    fun set(key: String?) {
        PasswordSafe.instance.setPassword(attributes, key)
    }
}

/** Returns a user-facing problem description, or null if the config can be used. */
fun validateConfig(config: ProviderConfig, russian: Boolean): String? {
    fun tr(ru: String, en: String) = if (russian) ru else en
    if (config.baseUrl.isBlank()) return tr("Не указан базовый URL.", "Base URL is empty.")
    if (!config.baseUrl.trim().startsWith("http://") && !config.baseUrl.trim().startsWith("https://")) {
        return tr("Базовый URL должен начинаться с http:// или https://.", "Base URL must start with http:// or https://.")
    }
    if (config.model.isBlank()) return tr("Не указана модель.", "Model is empty.")
    if (config.provider == MercuryProvider.ANTHROPIC && config.apiKey.isBlank()) {
        return tr("Не указан API-ключ.", "API key is empty.")
    }
    return null
}
