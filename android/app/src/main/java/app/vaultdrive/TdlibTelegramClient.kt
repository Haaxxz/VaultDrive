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
            colour = chatColour(id)
        )
    }

    private fun chatColour(id: Long): Color {
        val palette = listOf(
            Color(0xFF2AABEE), Color(0xFF7C5CFF), Color(0xFF12B76A),
            Color(0xFFF79009), Color(0xFFF04438), Color(0xFF175CD3)
        )
        return palette[((id % palette.size) + palette.size).toInt() % palette.size]
    }

    override fun loadChatFiles(chatId: String, onResult: (Result<List<VaultFile>>) -> Unit) {
        // Per-chat media indexing is the next milestone; return an honest empty
        // list rather than invented files.
        if (authState !is AuthState.Authenticated) {
            onResult(Result.failure(IllegalStateException("Sign in to Telegram first.")))
        } else {
            onResult(Result.success(emptyList()))
        }
    }

    override fun loadVaultFiles(onResult: (Result<List<VaultFile>>) -> Unit) {
        if (authState !is AuthState.Authenticated) {
            onResult(Result.failure(IllegalStateException("Sign in to Telegram first.")))
        } else {
            onResult(Result.success(emptyList()))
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
