package app.vaultdrive

import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.graphics.Color
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * Real TDLib-backed [TelegramClient].
 *
 * Credentials come only from the user (my.telegram.org) via the login gate and
 * are kept in memory here; persistence is the Keystore store's job. The TDLib
 * database lives in app-private storage, so the session survives restarts and
 * the user is not asked for a code on every launch.
 */
class TdlibTelegramClient(context: Context) : TelegramClient {

    private companion object { const val PAGE_SIZE = 50 }

    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    override var authState: AuthState = AuthState.Loading
        private set

    private var listener: AuthStateListener? = null
    private var client: Client? = null
    private var credentials: TelegramCredentials? = null
    private var waitingForParameters = false
    private var phoneNumber: String = ""
    private var loggingOut = false
    private var myUserId: Long = 0L

    private fun emit(state: AuthState) {
        authState = state
        val target = listener ?: return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            target.onAuthStateChanged(state)
        } else {
            mainHandler.post { target.onAuthStateChanged(state) }
        }
    }

    override fun setAuthStateListener(listener: AuthStateListener?) {
        this.listener = listener
    }

    override fun start(credentials: TelegramCredentials?) {
        if (credentials == null) {
            emit(AuthState.NeedsCredentials)
            return
        }
        this.credentials = credentials
        ensureClient()
        if (waitingForParameters) sendTdlibParameters()
    }

    override fun submitCredentials(credentials: TelegramCredentials) {
        this.credentials = credentials
        emit(AuthState.Loading)
        ensureClient()
        if (waitingForParameters) sendTdlibParameters()
    }

    override fun submitPhoneNumber(phoneNumber: String) {
        this.phoneNumber = phoneNumber
        val active = client ?: run {
            emit(AuthState.Error("Telegram client is not started yet. Retry sign-in."))
            return
        }
        emit(AuthState.Loading)
        active.send(TdApi.SetAuthenticationPhoneNumber(phoneNumber, null)) { result ->
            if (result is TdApi.Error) emitError(result)
            // Success: TDLib pushes authorizationStateWaitCode as an update.
        }
    }

    override fun submitVerificationCode(code: String) {
        val active = client ?: run {
            emit(AuthState.Error("Telegram client is not started yet. Retry sign-in."))
            return
        }
        emit(AuthState.Loading)
        active.send(TdApi.CheckAuthenticationCode(code)) { result ->
            if (result is TdApi.Error) emitError(result)
        }
    }

    override fun submitTwoFactorPassword(password: String) {
        val active = client ?: run {
            emit(AuthState.Error("Telegram client is not started yet. Retry sign-in."))
            return
        }
        emit(AuthState.Loading)
        active.send(TdApi.CheckAuthenticationPassword(password)) { result ->
            if (result is TdApi.Error) emitError(result)
        }
    }

    override fun logout() {
        val active = client
        if (active == null) {
            emit(AuthState.NeedsCredentials)
            return
        }
        loggingOut = true
        emit(AuthState.Loading)
        active.send(TdApi.LogOut()) { result ->
            if (result is TdApi.Error) {
                loggingOut = false
                emitError(result)
            }
            // Success: authorizationStateClosed arrives as an update.
        }
    }

    private fun ensureClient() {
        if (client != null) return
        try {
            // Keep TDLib logs quiet; errors still surface through TdApi.Error.
            Client.execute(TdApi.SetLogVerbosityLevel(1))
        } catch (_: Throwable) {
            // Logging setup must never block sign-in.
        }
        client = Client.create(
            { update -> onUpdate(update) },
            { error -> emit(AuthState.Error("Telegram update error: ${error.message ?: "unknown"}")) },
            { error -> emit(AuthState.Error("Telegram error: ${error.message ?: "unknown"}")) }
        )
    }

    private fun onUpdate(update: TdApi.Object) {
        if (update is TdApi.UpdateAuthorizationState) {
            onAuthorizationState(update.authorizationState)
        }
        // Other updates (new messages, chat changes) are consumed by the
        // indexing layer in a later milestone; auth is the gate here.
    }

    private fun onAuthorizationState(state: TdApi.AuthorizationState) {
        when (state) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                waitingForParameters = true
                if (credentials != null) sendTdlibParameters() else emit(AuthState.NeedsCredentials)
            }
            is TdApi.AuthorizationStateWaitPhoneNumber -> emit(AuthState.NeedsPhone)
            is TdApi.AuthorizationStateWaitCode -> {
                val info = state.codeInfo
                if (info.phoneNumber.isNotBlank()) phoneNumber = info.phoneNumber
                emit(AuthState.NeedsCode(phoneNumber, codeTypeHint(info.type)))
            }
            is TdApi.AuthorizationStateWaitPassword ->
                emit(AuthState.NeedsPassword(state.passwordHint.ifBlank { null }))
            is TdApi.AuthorizationStateWaitOtherDeviceConfirmation ->
                emit(
                    AuthState.Error(
                        "Confirm this sign-in from another Telegram device, then retry. " +
                            "Confirmation link: ${state.link}"
                    )
                )
            is TdApi.AuthorizationStateReady -> loadMe()
            is TdApi.AuthorizationStateLoggingOut, is TdApi.AuthorizationStateClosing ->
                emit(AuthState.Loading)
            is TdApi.AuthorizationStateClosed -> {
                client = null
                waitingForParameters = false
                if (loggingOut) {
                    loggingOut = false
                    emit(AuthState.NeedsCredentials)
                } else {
                    emit(AuthState.Error("Telegram session closed. Retry sign-in."))
                }
            }
            else -> emit(
                AuthState.Error(
                    "This Telegram sign-in step (${state.javaClass.simpleName}) is not supported in VaultDrive yet. " +
                        "Complete it in the official Telegram app, then retry."
                )
            )
        }
    }

    private fun sendTdlibParameters() {
        val active = client ?: return
        val creds = credentials ?: run {
            emit(AuthState.NeedsCredentials)
            return
        }
        waitingForParameters = false
        val databaseDir = File(appContext.filesDir, "tdlib").apply { mkdirs() }
        val filesDir = File(appContext.filesDir, "tdlib-files").apply { mkdirs() }
        val parameters = TdApi.SetTdlibParameters(
            false, // useTestDc
            databaseDir.absolutePath,
            filesDir.absolutePath,
            ByteArray(0), // databaseEncryptionKey: empty = unencrypted TDLib DB in app-private storage
            true, // useFileDatabase
            true, // useChatInfoDatabase
            true, // useMessageDatabase
            false, // useSecretChats
            creds.apiId,
            creds.apiHash,
            Locale.getDefault().toLanguageTag().ifBlank { "en" },
            listOf(Build.MANUFACTURER, Build.MODEL).filter { it.isNotBlank() }
                .joinToString(" ").ifBlank { "Android" },
            "Android ${Build.VERSION.RELEASE ?: ""}".trim(),
            appVersion()
        )
        active.send(parameters) { result ->
            if (result is TdApi.Error) {
                waitingForParameters = true
                emitError(result)
            }
        }
    }

    private fun appVersion(): String = try {
        appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName ?: "0.1.0"
    } catch (_: Exception) {
        "0.1.0"
    }

    private fun loadMe() {
        val active = client ?: return
        active.send(TdApi.GetMe()) { result ->
            when (result) {
                is TdApi.User -> {
                    val name = listOf(result.firstName, result.lastName)
                        .filter { it.isNotBlank() }.joinToString(" ")
                        .ifBlank { "Telegram user" }
                    myUserId = result.id
                    val username = result.usernames?.activeUsernames?.firstOrNull()
                    emit(AuthState.Authenticated(TelegramUser(result.id, name, username)))
                }
                is TdApi.Error -> emitError(result)
                else -> emit(AuthState.Error("Telegram returned an unexpected profile response."))
            }
        }
    }

    private fun codeTypeHint(type: TdApi.AuthenticationCodeType?): String? = when (type) {
        is TdApi.AuthenticationCodeTypeTelegramMessage -> "sent inside Telegram"
        is TdApi.AuthenticationCodeTypeSms -> "sent by SMS"
        is TdApi.AuthenticationCodeTypeCall -> "sent by phone call"
        is TdApi.AuthenticationCodeTypeFlashCall -> "flash call"
        is TdApi.AuthenticationCodeTypeMissedCall -> "missed call"
        is TdApi.AuthenticationCodeTypeFragment -> "sent via Fragment"
        is TdApi.AuthenticationCodeTypeFirebaseAndroid,
        is TdApi.AuthenticationCodeTypeFirebaseIos -> "sent via Firebase"
        else -> null
    }

    private fun emitError(error: TdApi.Error) {
        val message = error.message.ifBlank { "Telegram error ${error.code}" }
        emit(AuthState.Error(humanise(message)))
    }

    private fun humanise(message: String): String = when {
        message.contains("API_ID_INVALID", ignoreCase = true) ->
            "Telegram rejected this API ID. Check the pair from my.telegram.org and retry."
        message.contains("API_HASH_INVALID", ignoreCase = true) ->
            "Telegram rejected this API hash. Check the pair from my.telegram.org and retry."
        message.contains("PHONE_NUMBER_INVALID", ignoreCase = true) ->
            "That phone number is not valid. Include the country code and retry."
        message.contains("PHONE_CODE_INVALID", ignoreCase = true) ->
            "That verification code is wrong. Retry sign-in and enter the newest code."
        message.contains("PHONE_CODE_EXPIRED", ignoreCase = true) ->
            "That verification code expired. Retry sign-in to get a fresh code."
        message.contains("PASSWORD_HASH_INVALID", ignoreCase = true) ->
            "That two-step verification password is wrong. Retry sign-in."
        message.contains("FLOOD_WAIT", ignoreCase = true) ->
            "Telegram is rate-limiting sign-in attempts ($message). Wait, then retry."
        else -> message
    }

    // ---- Data loading -------------------------------------------------------

    override fun loadChatFolders(onResult: (Result<List<ChatFolder>>) -> Unit) {
        val active = client
        if (active == null || authState !is AuthState.Authenticated) {
            onResult(Result.failure(IllegalStateException("Sign in to Telegram first.")))
            return
        }
        // Ask TDLib to load the main chat list, then read what it has.
        active.send(TdApi.LoadChats(TdApi.ChatListMain(), 100)) { loadResult ->
            // Error 404 here simply means the whole list is already loaded.
            if (loadResult is TdApi.Error && loadResult.code != 404) {
                onResult(Result.failure(IllegalStateException(humanise(loadResult.message))))
                return@send
            }
            active.send(TdApi.GetChats(TdApi.ChatListMain(), 200)) { chatsResult ->
                when (chatsResult) {
                    is TdApi.Chats -> fetchChatFolders(active, chatsResult.chatIds, onResult)
                    is TdApi.Error ->
                        onResult(Result.failure(IllegalStateException(humanise(chatsResult.message))))
                    else ->
                        onResult(Result.failure(IllegalStateException("Unexpected chat list response.")))
                }
            }
        }
    }

    private fun fetchChatFolders(
        active: Client,
        chatIds: LongArray,
        onResult: (Result<List<ChatFolder>>) -> Unit
    ) {
        if (chatIds.isEmpty()) {
            onResult(Result.success(emptyList()))
            return
        }
        val folders = arrayOfNulls<ChatFolder>(chatIds.size)
        val remaining = AtomicInteger(chatIds.size)
        chatIds.forEachIndexed { index, chatId ->
            active.send(TdApi.GetChat(chatId)) { result ->
                if (result is TdApi.Chat) folders[index] = result.toChatFolder()
                if (remaining.decrementAndGet() == 0) {
                    val list = folders.filterNotNull()
                    mainHandler.post { onResult(Result.success(list)) }
                }
            }
        }
    }

    private fun TdApi.Chat.toChatFolder(): ChatFolder {
        val typeLabel = when (val type = this.type) {
            is TdApi.ChatTypePrivate -> "Chat"
            is TdApi.ChatTypeBasicGroup -> "Group"
            is TdApi.ChatTypeSupergroup -> if (type.isChannel) "Channel" else "Group"
            is TdApi.ChatTypeSecret -> "Secret chat"
            else -> "Chat"
        }
        val pinned = positions?.any { it.list is TdApi.ChatListMain && it.isPinned } == true
        return ChatFolder(
            id = id.toString(),
            name = title.ifBlank { "Telegram chat" },
            initials = title.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                .take(2).joinToString("") { it.first().uppercase() }.ifBlank { "T" },
            type = typeLabel,
            files = 0, // Real per-chat file counts arrive with the indexing milestone.
            size = "—",
            last = typeLabel,
            badge = unreadCount,
            pinned = pinned,
            archived = false,
            colour = chatColour(id),
            // ChatPhotoInfo.minithumbnail: tiny blurred JPEG, no download needed.
            thumbnail = photo?.minithumbnail?.data?.takeIf { it.isNotEmpty() }
        )
    }

    private fun chatColour(id: Long): Color {
        val palette = listOf(
            Color(0xFF2AABEE), Color(0xFF7C5CFF), Color(0xFF12B76A),
            Color(0xFFF79009), Color(0xFFF04438), Color(0xFF175CD3)
        )
        return palette[((id % palette.size) + palette.size).toInt() % palette.size]
    }

    // ---- Chat file pagination ---------------------------------------------
    // One cursor per SearchChatMessages filter: the oldest message id seen
    // for that filter. Next page passes it as fromMessageId; boundary
    // duplicates are dropped via the seen set. A filter is exhausted when a
    // page returns fewer than PAGE_SIZE messages or stops advancing.

    private class ChatPagingState(filterCount: Int) {
        val cursors = LongArray(filterCount) // 0 = start from newest
        val exhausted = BooleanArray(filterCount)
        val seenMessageIds = mutableSetOf<Long>()
        var inFlight = false
        val hasMore: Boolean get() = exhausted.any { !it }
    }

    private val pagingStates = mutableMapOf<Long, ChatPagingState>()

    private fun mediaFilters(): List<TdApi.SearchMessagesFilter> = listOf(
        TdApi.SearchMessagesFilterDocument(),
        TdApi.SearchMessagesFilterVideo(),
        TdApi.SearchMessagesFilterPhoto(),
        TdApi.SearchMessagesFilterAudio(),
        TdApi.SearchMessagesFilterAnimation()
    )

    override fun loadChatFiles(chatId: String, onResult: (Result<ChatFilesPage>) -> Unit) {
        val active = client
        val id = chatId.toLongOrNull()
        if (active == null || authState !is AuthState.Authenticated || id == null) {
            onResult(Result.failure(IllegalStateException("Sign in to Telegram first.")))
            return
        }
        val state = ChatPagingState(mediaFilters().size)
        synchronized(pagingStates) { pagingStates[id] = state }
        fetchChatFilesPage(active, id, inVault = id == myUserId, state, onResult)
    }

    override fun loadMoreChatFiles(chatId: String, onResult: (Result<ChatFilesPage>) -> Unit) {
        val active = client
        val id = chatId.toLongOrNull()
        if (active == null || authState !is AuthState.Authenticated || id == null) {
            onResult(Result.failure(IllegalStateException("Sign in to Telegram first.")))
            return
        }
        val state = synchronized(pagingStates) {
            pagingStates.getOrPut(id) { ChatPagingState(mediaFilters().size) }
        }
        if (!state.hasMore) {
            onResult(Result.success(ChatFilesPage(emptyList(), hasMore = false)))
            return
        }
        fetchChatFilesPage(active, id, inVault = id == myUserId, state, onResult)
    }

    /**
     * One page via TDLib SearchChatMessages, PAGE_SIZE messages per media
     * filter from each filter's cursor, deduped by message id, newest first.
     * Field assignment is used instead of constructors so generated-API
     * arity changes cannot break the build.
     */
    private fun fetchChatFilesPage(
        active: Client, chatId: Long, inVault: Boolean, state: ChatPagingState,
        onResult: (Result<ChatFilesPage>) -> Unit
    ) {
        synchronized(state) {
            if (state.inFlight) {
                // UI guards this too; report "more may exist" without a fetch.
                mainHandler.post { onResult(Result.success(ChatFilesPage(emptyList(), state.hasMore))) }
                return
            }
            state.inFlight = true
        }
        val filters = mediaFilters()
        val activeIndexes = filters.indices.filter { !state.exhausted[it] }
        if (activeIndexes.isEmpty()) {
            synchronized(state) { state.inFlight = false }
            mainHandler.post { onResult(Result.success(ChatFilesPage(emptyList(), hasMore = false))) }
            return
        }
        val collected = mutableListOf<VaultFile>()
        val remaining = AtomicInteger(activeIndexes.size)
        var firstError: String? = null
        activeIndexes.forEach { index ->
            val request = TdApi.SearchChatMessages().apply {
                this.chatId = chatId
                query = ""
                senderId = null
                fromMessageId = state.cursors[index]
                offset = 0
                limit = PAGE_SIZE
                filter = filters[index]
            }
            active.send(request) { result ->
                synchronized(state) {
                    when (result) {
                        is TdApi.FoundChatMessages -> {
                            val messages = result.messages
                            if (messages.isNotEmpty()) {
                                val oldest = messages.minOf { it.id }
                                if (oldest == state.cursors[index]) {
                                    state.exhausted[index] = true // cursor not advancing
                                } else {
                                    state.cursors[index] = oldest
                                }
                            }
                            if (messages.size < PAGE_SIZE) state.exhausted[index] = true
                            messages.forEach { message ->
                                if (state.seenMessageIds.add(message.id)) {
                                    message.toVaultFile(inVault)?.let { collected.add(it) }
                                }
                            }
                        }
                        is TdApi.Error -> {
                            state.exhausted[index] = true
                            if (firstError == null) firstError = humanise(result.message)
                        }
                        else -> {
                            state.exhausted[index] = true
                            if (firstError == null) firstError = "Unexpected Telegram search response."
                        }
                    }
                }
                if (remaining.decrementAndGet() == 0) {
                    val sorted = synchronized(state) {
                        state.inFlight = false
                        collected.sortedByDescending { it.dateEpochSec }
                    }
                    val error = firstError
                    mainHandler.post {
                        if (sorted.isEmpty() && error != null && !state.hasMore) {
                            onResult(Result.failure(IllegalStateException(error)))
                        } else {
                            onResult(Result.success(ChatFilesPage(sorted, state.hasMore)))
                        }
                    }
                }
            }
        }
    }

    private fun TdApi.Message.toVaultFile(inVault: Boolean): VaultFile? {
        val date = date.toLong()
        fun build(name: String, kind: FileKind, file: TdApi.File, mime: String,
                  thumbnail: ByteArray? = null): VaultFile {
            val bytes = maxOf(file.size, file.expectedSize)
            val local = file.local?.takeIf { it.isDownloadingCompleted && it.path.isNotBlank() }?.path
            return VaultFile(
                id = "$chatId:$id:${file.id}",
                name = name.ifBlank { "Telegram file ${file.id}" },
                kind = kind,
                size = formatSize(bytes),
                meta = formatDate(date),
                dateGroup = formatDate(date),
                inVault = inVault,
                offline = local != null,
                owned = isOutgoing,
                source = if (inVault) "Vault" else "Telegram",
                sizeBytes = bytes,
                dateEpochSec = date,
                chatId = chatId,
                messageId = id,
                fileId = file.id,
                localPath = local,
                mimeType = mime,
                thumbnail = thumbnail
            )
        }
        return when (val content = content) {
            is TdApi.MessageDocument -> content.document.let { doc ->
                build(doc.fileName, kindFor(doc.fileName, doc.mimeType), doc.document, doc.mimeType,
                    thumbBytes(doc.minithumbnail, doc.thumbnail))
            }
            is TdApi.MessageVideo -> content.video.let { video ->
                build(video.fileName.ifBlank { "Video ${video.video.id}.mp4" }, FileKind.Video, video.video, video.mimeType,
                    thumbBytes(video.minithumbnail, video.thumbnail))
            }
            is TdApi.MessageAnimation -> content.animation.let { anim ->
                build(anim.fileName.ifBlank { "Animation ${anim.animation.id}.mp4" }, FileKind.Video, anim.animation, anim.mimeType,
                    thumbBytes(anim.minithumbnail, anim.thumbnail))
            }
            is TdApi.MessagePhoto -> content.photo.sizes.maxByOrNull { it.photo.size }?.let { size ->
                build("Photo ${size.photo.id}.jpg", FileKind.Photo, size.photo, "image/jpeg",
                    thumbBytes(content.photo.minithumbnail, null))
            }
            is TdApi.MessageAudio -> content.audio.let { audio ->
                val label = listOf(audio.performer, audio.title).filter { it.isNotBlank() }
                    .joinToString(" - ").ifBlank { audio.fileName }
                build(label, FileKind.Audio, audio.audio, audio.mimeType,
                    thumbBytes(audio.albumCoverMinithumbnail, audio.albumCoverThumbnail))
            }
            is TdApi.MessageVoiceNote -> content.voiceNote.let { voice ->
                build("Voice note ${voice.voice.id}.ogg", FileKind.Audio, voice.voice, voice.mimeType)
            }
            is TdApi.MessageVideoNote -> content.videoNote.let { note ->
                build("Video note ${note.video.id}.mp4", FileKind.Video, note.video, "video/mp4",
                    thumbBytes(note.minithumbnail, note.thumbnail))
            }
            else -> null
        }
    }

    /**
     * Preview bytes without a download: prefer an already-downloaded
     * thumbnail file (sharper), else the embedded minithumbnail JPEG.
     */
    private fun thumbBytes(mini: TdApi.Minithumbnail?, thumb: TdApi.Thumbnail?): ByteArray? {
        val local = thumb?.file?.local
        if (local != null && local.isDownloadingCompleted && local.path.isNotBlank()) {
            runCatching {
                val file = File(local.path)
                if (file.length() in 1..512 * 1024) return file.readBytes()
            }
        }
        return mini?.data?.takeIf { it.isNotEmpty() }
    }

    private fun kindFor(name: String, mime: String): FileKind {
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when {
            mime.startsWith("video/") || ext in setOf("mp4", "mkv", "mov", "webm", "avi") -> FileKind.Video
            mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "heic") -> FileKind.Photo
            mime.startsWith("audio/") || ext in setOf("mp3", "m4a", "ogg", "flac", "wav", "opus") -> FileKind.Audio
            mime == "application/pdf" || ext == "pdf" -> FileKind.Pdf
            ext in setOf("zip", "rar", "7z", "tar", "gz", "xz") -> FileKind.Archive
            ext in setOf("apk", "aab", "ipa") -> FileKind.App
            else -> FileKind.Document
        }
    }

    private fun formatSize(bytes: Long): String = when {
        bytes <= 0L -> "—"
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024 -> "%.1f KB".format(Locale.US, bytes / 1024.0)
        bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(Locale.US, bytes / (1024.0 * 1024))
        else -> "%.2f GB".format(Locale.US, bytes / (1024.0 * 1024 * 1024))
    }

    private fun formatDate(epochSec: Long): String {
        if (epochSec <= 0L) return "—"
        return java.text.SimpleDateFormat("d MMM yyyy", Locale.getDefault())
            .format(java.util.Date(epochSec * 1000L))
    }

    override fun loadVaultFiles(onResult: (Result<List<VaultFile>>) -> Unit) {
        val active = client
        if (active == null || authState !is AuthState.Authenticated || myUserId == 0L) {
            onResult(Result.failure(IllegalStateException("Sign in to Telegram first.")))
            return
        }
        // Vault storage is Saved Messages until a dedicated vault channel exists.
        // First page only here; chat-detail pagination covers deep history.
        fetchChatFilesPage(active, myUserId, inVault = true,
            ChatPagingState(mediaFilters().size)) { result ->
            onResult(result.map { it.files })
        }
    }

    override fun downloadFile(file: VaultFile, onResult: (Result<String>) -> Unit) {
        val active = client
        val fileId = file.fileId
        if (active == null || authState !is AuthState.Authenticated || fileId == null) {
            onResult(Result.failure(IllegalStateException("This file has no Telegram file id to download.")))
            return
        }
        if (!file.localPath.isNullOrBlank()) {
            onResult(Result.success("Already downloaded: ${file.localPath}"))
            return
        }
        val request = TdApi.DownloadFile().apply {
            this.fileId = fileId
            priority = 16
            offset = 0L
            limit = 0L
            synchronous = false
        }
        active.send(request) { result ->
            mainHandler.post {
                when (result) {
                    is TdApi.File -> {
                        val local = result.local
                        if (local != null && local.isDownloadingCompleted && local.path.isNotBlank()) {
                            onResult(Result.success("Downloaded to ${local.path}"))
                        } else {
                            onResult(Result.success("Download started for ${file.name}"))
                        }
                    }
                    is TdApi.Error -> onResult(Result.failure(IllegalStateException(humanise(result.message))))
                    else -> onResult(Result.failure(IllegalStateException("Unexpected download response.")))
                }
            }
        }
    }

    override fun uploadToVault(localPath: String, fileName: String, onResult: (Result<String>) -> Unit) {
        val active = client
        if (active == null || authState !is AuthState.Authenticated || myUserId == 0L) {
            onResult(Result.failure(IllegalStateException("Sign in to Telegram first.")))
            return
        }
        val content = TdApi.InputMessageDocument().apply {
            document = TdApi.InputFileLocal(localPath)
            thumbnail = null
            disableContentTypeDetection = false
            caption = TdApi.FormattedText().apply {
                text = ""
                entities = emptyArray()
            }
        }
        val request = TdApi.SendMessage().apply {
            chatId = myUserId // Saved Messages
            inputMessageContent = content
        }
        active.send(request) { result ->
            mainHandler.post {
                when (result) {
                    is TdApi.Message ->
                        onResult(Result.success("Uploading $fileName to Vault (Saved Messages)"))
                    is TdApi.Error ->
                        onResult(Result.failure(IllegalStateException(humanise(result.message))))
                    else ->
                        onResult(Result.failure(IllegalStateException("Unexpected upload response.")))
                }
            }
        }
    }

    override fun loadTransfers(onResult: (Result<List<TransferItem>>) -> Unit) {
        if (authState !is AuthState.Authenticated) {
            onResult(Result.failure(IllegalStateException("Sign in to Telegram first.")))
        } else {
            onResult(Result.success(emptyList()))
        }
    }
}
