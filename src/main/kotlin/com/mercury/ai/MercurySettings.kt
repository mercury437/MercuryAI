package com.mercury.ai

import com.intellij.credentialStore.CredentialAttributes
import com.intellij.credentialStore.generateServiceName
import com.intellij.ide.passwordSafe.PasswordSafe
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import java.net.URI
import java.security.MessageDigest
import java.util.HexFormat
import java.util.Locale

enum class MercuryProvider(
    val label: String,
    val defaultBaseUrl: String,
    val defaultModel: String
) {
    OPENAI("OpenAI-compatible", "https://api.openai.com/v1", "gpt-4.1-mini"),
    ANTHROPIC("Anthropic", "https://api.anthropic.com", "claude-sonnet-4-6");

    companion object {
        fun from(id: String): MercuryProvider = entries.firstOrNull { it.name == id } ?: OPENAI
    }
}

data class ProviderConfig(
    val provider: MercuryProvider,
    val baseUrl: String,
    val model: String,
    val apiKey: String,
    val temperature: Double? = null,
    val maxTokens: Int = 4096,
    val profileId: String? = null
)

@Service(Service.Level.APP)
@State(name = "MercuryAISettings", storages = [Storage("mercury-ai.xml")])
class MercurySettings : PersistentStateComponent<MercurySettings.State> {
    class Profile {
        var id: String = ""
        var name: String = ""
        var protocol: String = ""
        var baseUrl: String = ""
        var model: String = ""
        var temperature: String = ""
        var maxTokens: Int = 4096
    }

    class State {
        var provider: String = MercuryProvider.OPENAI.name
        var russian: Boolean = true
        var openai: Profile = Profile()
        var anthropic: Profile = Profile()
        var activeProfile: String = ""
        var profiles: MutableList<Profile> = mutableListOf()

        // Migrate the original fields and then the two provider slots from 1.0.
        var baseUrl: String = ""
        var model: String = ""
    }

    private var state = State().also(::migrate)

    override fun getState(): State = state

    override fun loadState(state: State) {
        migrate(state)
        this.state = state
    }

    private fun migrate(saved: State) {
        if (saved.profiles.isNotEmpty()) return
        val oldProvider = MercuryProvider.from(saved.provider)
        val oldProfile = if (oldProvider == MercuryProvider.OPENAI) saved.openai else saved.anthropic
        if (oldProfile.baseUrl.isBlank()) oldProfile.baseUrl = saved.baseUrl
        if (oldProfile.model.isBlank()) oldProfile.model = saved.model
        saved.openai.apply {
            id = defaultId(MercuryProvider.OPENAI)
            name = "OpenAI"
            protocol = MercuryProvider.OPENAI.name
        }
        saved.anthropic.apply {
            id = defaultId(MercuryProvider.ANTHROPIC)
            name = "Anthropic"
            protocol = MercuryProvider.ANTHROPIC.name
        }
        saved.profiles = mutableListOf(saved.openai, saved.anthropic, Profile().apply {
            id = "local-ollama"
            name = "Ollama"
            protocol = MercuryProvider.OPENAI.name
            baseUrl = "http://localhost:11434/v1"
            model = "qwen2.5-coder"
        })
        saved.activeProfile = defaultId(oldProvider)
        saved.openai = Profile()
        saved.anthropic = Profile()
        saved.baseUrl = ""
        saved.model = ""
    }

    val provider: MercuryProvider get() = config().provider

    var russian: Boolean
        get() = state.russian
        set(value) {
            state.russian = value
        }

    internal val activeProfileId: String get() = activeProfile().id

    private fun activeProfile(): Profile = state.profiles.firstOrNull { it.id == state.activeProfile } ?: state.profiles.first()

    internal fun profiles(): List<Pair<String, String>> = state.profiles.map { it.id to it.name }

    internal fun activateProfile(id: String) {
        if (state.profiles.any { it.id == id }) state.activeProfile = id
    }

    fun config(): ProviderConfig = activeProfile().toConfig()

    fun config(provider: MercuryProvider): ProviderConfig =
        state.profiles.firstOrNull { it.id == defaultId(provider) }?.toConfig()
            ?: ProviderConfig(provider, provider.defaultBaseUrl, provider.defaultModel, "")

    internal fun config(id: String): ProviderConfig? =
        state.profiles.firstOrNull { it.id == id }?.toConfig()

    private fun Profile.toConfig(): ProviderConfig {
        val provider = MercuryProvider.from(protocol)
        return ProviderConfig(
            provider,
            baseUrl.ifBlank { provider.defaultBaseUrl },
            model.ifBlank { provider.defaultModel },
            "",
            temperature.toDoubleOrNull(),
            maxTokens,
            id
        )
    }

    fun save(config: ProviderConfig) {
        val id = config.profileId ?: defaultId(config.provider)
        val name = state.profiles.firstOrNull { it.id == id }?.name ?: config.provider.label
        saveProfile(id, name, config)
    }

    internal fun saveProfile(id: String, name: String, config: ProviderConfig) {
        val profile = state.profiles.firstOrNull { it.id == id } ?: Profile().also { state.profiles.add(it) }
        profile.id = id
        profile.name = name
        profile.protocol = config.provider.name
        profile.baseUrl = config.baseUrl
        profile.model = config.model
        profile.temperature = config.temperature?.toString().orEmpty()
        profile.maxTokens = config.maxTokens
        state.activeProfile = id
    }

    private fun defaultId(provider: MercuryProvider): String = "default:${provider.name}"

    companion object {
        fun getInstance(): MercurySettings =
            ApplicationManager.getApplication().getService(MercurySettings::class.java)
    }
}

internal fun normalizedBaseUrl(value: String): String? {
    val uri = runCatching { URI(value.trim()) }.getOrNull() ?: return null
    val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
    val host = uri.host?.lowercase(Locale.ROOT) ?: return null
    val loopback = host in setOf("localhost", "127.0.0.1", "[::1]")
    if (scheme != "https" && !(scheme == "http" && loopback)) return null
    if (uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null) return null
    if (uri.port != -1 && uri.port !in 1..65535) return null
    val port = when {
        uri.port == -1 -> ""
        scheme == "https" && uri.port == 443 -> ""
        scheme == "http" && uri.port == 80 -> ""
        else -> ":${uri.port}"
    }
    return "$scheme://$host$port${uri.normalize().rawPath.trimEnd('/')}"
}

/** Credential operations run away from the IDE event-dispatch thread. */
internal object MercurySecrets {
    private fun attributes(config: ProviderConfig): CredentialAttributes {
        val url = checkNotNull(normalizedBaseUrl(config.baseUrl))
        val digest = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
        // Preserve the key for a migrated 1.0 profile. New profiles each have their own scope.
        val profile = config.profileId?.takeUnless { it == "default:${config.provider.name}" }
        val scope = listOfNotNull(config.provider.name, profile, HexFormat.of().formatHex(digest)).joinToString(":")
        return CredentialAttributes(generateServiceName("MercuryAI", scope))
    }

    fun get(config: ProviderConfig): String? = PasswordSafe.instance.getPassword(attributes(config))

    fun set(config: ProviderConfig, key: String?) {
        PasswordSafe.instance.setPassword(attributes(config), key)
    }
}

internal fun validateConfig(config: ProviderConfig, russian: Boolean, requireKey: Boolean = true): String? {
    fun tr(ru: String, en: String) = if (russian) ru else en
    val base = normalizedBaseUrl(config.baseUrl)
        ?: return tr("Введите HTTPS URL. HTTP доступен только на localhost.", "Enter an HTTPS URL. HTTP is available only on localhost.")
    if (config.model.isBlank()) return tr("Не указана модель.", "Model is empty.")
    if (config.temperature != null && config.temperature !in 0.0..1.0) {
        return tr("Температура должна быть от 0 до 1.", "Temperature must be between 0 and 1.")
    }
    if (config.maxTokens !in 64..32768) {
        return tr("Лимит токенов должен быть от 64 до 32 768.", "The output limit must be between 64 and 32,768 tokens.")
    }
    if (requireKey && config.apiKey.isBlank() &&
        (config.provider == MercuryProvider.ANTHROPIC || URI(base).host == "api.openai.com")
    ) {
        return tr("Не указан API-ключ для этого адреса.", "An API key is required for this address.")
    }
    return null
}
