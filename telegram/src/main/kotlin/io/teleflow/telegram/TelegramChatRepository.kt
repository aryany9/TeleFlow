package io.teleflow.telegram

import io.teleflow.core.common.Clock
import io.teleflow.core.database.TeleFlowLocalRepository
import io.teleflow.core.models.TelegramChannel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.drinkless.tdlib.TdApi
import java.util.concurrent.ConcurrentHashMap

/**
 * Discovers, caches, and tracks Telegram broadcast channels the logged-in user has already joined.
 * Never joins channels automatically and never attempts to bypass membership restrictions.
 */
class TelegramChatRepository(
    private val tdLibManager: TdLibManager,
    private val localRepository: TeleFlowLocalRepository,
    private val clock: Clock
) {
    private val channelCache = ConcurrentHashMap<Long, TelegramChannel>()
    private val _channels = MutableStateFlow<List<TelegramChannel>>(emptyList())
    val channels: StateFlow<List<TelegramChannel>> = _channels.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    suspend fun loadCachedChannels() {
        val cached = localRepository.getChannels()
        cached.forEach { channelCache[it.chatId] = it }
        _channels.value = cached.sortedBy { it.title.lowercase() }
    }

    fun getChannel(chatId: Long): TelegramChannel? = channelCache[chatId]

    suspend fun syncChannelsFromTelegram(maxChats: Int = 500): Result<List<TelegramChannel>> {
        if (_isSyncing.value) return Result.success(_channels.value)
        _isSyncing.value = true
        return try {
            // Drain main chat list so newly joined channels are discovered.
            var keepLoading = true
            var attempts = 0
            while (keepLoading && attempts < 10) {
                attempts++
                try {
                    tdLibManager.send(TdApi.LoadChats(TdApi.ChatListMain(), 100))
                } catch (e: TdLibException) {
                    if (e.code == 404) {
                        keepLoading = false
                    } else {
                        throw e
                    }
                }
            }

            val chats = tdLibManager.send(TdApi.GetChats(TdApi.ChatListMain(), maxChats))
            val discovered = mutableListOf<TelegramChannel>()
            val nowMs = clock.nowMs()

            for (chatId in chats.chatIds) {
                val chat = runCatching { tdLibManager.send(TdApi.GetChat(chatId)) }.getOrNull() ?: continue
                val supergroupType = chat.type as? TdApi.ChatTypeSupergroup ?: continue
                if (!supergroupType.isChannel) continue

                val supergroup = runCatching {
                    tdLibManager.send(TdApi.GetSupergroup(supergroupType.supergroupId))
                }.getOrNull() ?: continue

                if (!supergroup.isChannel) continue
                val status = supergroup.status
                // Skip channels the user is no longer a member of or was banned from.
                if (status is TdApi.ChatMemberStatusLeft || status is TdApi.ChatMemberStatusBanned) {
                    continue
                }

                val username = TelegramMessageMapper.extractPrimaryUsername(supergroup.usernames)
                discovered.add(
                    TelegramChannel(
                        chatId = chat.id,
                        title = chat.title.ifBlank { "Channel ${chat.id}" },
                        username = username,
                        isPrivate = username.isNullOrBlank(),
                        memberCount = supergroup.memberCount.takeIf { it > 0 },
                        lastSyncedAtMs = nowMs
                    )
                )
            }

            val sorted = discovered.sortedBy { it.title.lowercase() }
            channelCache.clear()
            sorted.forEach { channelCache[it.chatId] = it }
            _channels.value = sorted
            localRepository.replaceChannels(sorted)
            Result.success(sorted)
        } catch (err: Throwable) {
            Result.failure(err)
        } finally {
            _isSyncing.value = false
        }
    }

    suspend fun handleChatUpdated(chat: TdApi.Chat) {
        val supergroupType = chat.type as? TdApi.ChatTypeSupergroup ?: return
        if (!supergroupType.isChannel) return
        val existing = channelCache[chat.id] ?: return
        val updated = existing.copy(title = chat.title.ifBlank { existing.title }, lastSyncedAtMs = clock.nowMs())
        channelCache[chat.id] = updated
        _channels.value = channelCache.values.sortedBy { it.title.lowercase() }
        localRepository.replaceChannels(_channels.value)
    }

    fun handleChatTitleUpdated(chatId: Long, newTitle: String) {
        val existing = channelCache[chatId] ?: return
        channelCache[chatId] = existing.copy(title = newTitle.ifBlank { existing.title }, lastSyncedAtMs = clock.nowMs())
        _channels.value = channelCache.values.sortedBy { it.title.lowercase() }
    }

    fun handleSupergroupUpdated(supergroup: TdApi.Supergroup) {
        if (!supergroup.isChannel) return
        val chatId = "-100${supergroup.id}".toLongOrNull() ?: return
        val status = supergroup.status
        if (status is TdApi.ChatMemberStatusLeft || status is TdApi.ChatMemberStatusBanned) {
            channelCache.remove(chatId)
            _channels.value = channelCache.values.sortedBy { it.title.lowercase() }
            return
        }
        val existing = channelCache[chatId]
        val username = TelegramMessageMapper.extractPrimaryUsername(supergroup.usernames)
        if (existing != null) {
            channelCache[chatId] = existing.copy(
                username = username,
                isPrivate = username.isNullOrBlank(),
                memberCount = supergroup.memberCount.takeIf { it > 0 },
                lastSyncedAtMs = clock.nowMs()
            )
            _channels.value = channelCache.values.sortedBy { it.title.lowercase() }
        }
    }

    fun clearMemoryCache() {
        channelCache.clear()
        _channels.value = emptyList()
    }
}
