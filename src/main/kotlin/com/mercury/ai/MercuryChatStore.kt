package com.mercury.ai

import com.google.gson.Gson

import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.Service
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage
import com.intellij.openapi.components.StoragePathMacros
import java.util.UUID

@Service(Service.Level.PROJECT)
@State(
    name = "MercuryAIChatStore",
    storages = [Storage(StoragePathMacros.WORKSPACE_FILE)]
)
class MercuryChatStore : PersistentStateComponent<MercuryChatStore.State> {

    class State {
        @JvmField
        var chats: MutableList<Chat> = mutableListOf()

        @JvmField
        var activeChatId: String = ""

        @JvmField
        var contextExclusions: MutableList<String> = mutableListOf()
    }

    class Chat {
        @JvmField
        var id: String = ""

        @JvmField
        var title: String = ""

        @JvmField
        var messages: MutableList<Message> = mutableListOf()

        // Only the most recent request needs a local copy for regeneration.
        @JvmField
        var lastRequestContext: String = ""
    }

    class Message {
        @JvmField
        var author: String = ""

        @JvmField
        var text: String = ""

        @JvmField
        var includeInRequest: Boolean = true

        @JvmField
        var interrupted: Boolean = false

        @JvmField
        var notice: String = ""
    }

    private var state = State()

    override fun getState(): State = state

    override fun loadState(state: State) {
        this.state = state
    }

    fun chats(): List<Chat> = state.chats

    fun activeChatId(): String = state.activeChatId

    fun activeChat(): Chat? = state.chats.firstOrNull { it.id == state.activeChatId }

    fun ensureChat(defaultTitle: String, greeting: String) {
        if (state.chats.isEmpty()) {
            createChat(defaultTitle, greeting)
        } else if (activeChat() == null) {
            state.activeChatId = state.chats.first().id
        }
    }

    fun createChat(title: String, greeting: String): Chat {
        val chat = Chat().apply {
            id = UUID.randomUUID().toString()
            this.title = title
            messages.add(Message().apply {
                author = "Mercury"
                text = greeting
                includeInRequest = false
            })
        }
        state.chats.add(chat)
        state.activeChatId = chat.id
        return chat
    }

    fun setActiveChat(id: String) {
        if (state.chats.any { it.id == id }) {
            state.activeChatId = id
        }
    }

    fun renameChat(id: String, title: String) {
        state.chats.firstOrNull { it.id == id }?.title = title
    }

    fun deleteChat(id: String) {
        state.chats.removeAll { it.id == id }
        if (state.activeChatId == id) {
            state.activeChatId = state.chats.firstOrNull()?.id.orEmpty()
        }
    }

    fun clearHistory() {
        state.chats.clear()
        state.activeChatId = ""
    }

    var contextExclusions: List<String>
        get() = state.contextExclusions.toList()
        set(value) {
            state.contextExclusions = value.toMutableList()
        }

    internal fun rememberContext(chat: Chat, attachments: List<ContextAttachment>) {
        chat.lastRequestContext = Gson().toJson(attachments.toTypedArray())
    }

    internal fun previousContext(chat: Chat): List<ContextAttachment>? {
        if (chat.lastRequestContext.isBlank()) return null
        return runCatching { Gson().fromJson(chat.lastRequestContext, Array<ContextAttachment>::class.java).toList() }.getOrNull()
    }

    fun resetLastResponse(chatId: String): Boolean {
        val chat = state.chats.firstOrNull { it.id == chatId } ?: return false
        if (chat.messages.none { it.author != "Mercury" }) return false
        if (chat.messages.lastOrNull()?.author == "Mercury") chat.messages.removeAt(chat.messages.lastIndex)
        addMessage(chatId, "Mercury", "", includeInRequest = false)
        return true
    }

    fun lastMessage(chatId: String): Message? =
        state.chats.firstOrNull { it.id == chatId }?.messages?.lastOrNull()

    fun setLastMessageText(chatId: String, text: String) {
        lastMessage(chatId)?.text = text
    }

    fun addMessage(chatId: String, author: String, text: String, includeInRequest: Boolean = true) {
        val chat = state.chats.firstOrNull { it.id == chatId } ?: return
        chat.messages.add(Message().apply {
            this.author = author
            this.text = text
            this.includeInRequest = includeInRequest
        })
    }
}
