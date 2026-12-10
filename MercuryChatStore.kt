package com.mercury.ai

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
    }

    class Chat {
        @JvmField
        var id: String = ""

        @JvmField
        var title: String = ""

        @JvmField
        var messages: MutableList<Message> = mutableListOf()
    }

    class Message {
        @JvmField
        var author: String = ""

        @JvmField
        var text: String = ""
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
        if (state.chats.size <= 1) return
        state.chats.removeAll { it.id == id }
        if (state.activeChatId == id) {
            state.activeChatId = state.chats.first().id
        }
    }

    fun lastMessage(chatId: String): Message? =
        state.chats.firstOrNull { it.id == chatId }?.messages?.lastOrNull()

    fun setLastMessageText(chatId: String, text: String) {
        lastMessage(chatId)?.text = text
    }

    fun addMessage(chatId: String, author: String, text: String) {
        val chat = state.chats.firstOrNull { it.id == chatId } ?: return
        chat.messages.add(Message().apply {
            this.author = author
            this.text = text
        })
    }
}
