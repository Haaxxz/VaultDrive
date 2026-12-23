package app.vaultdrive

/** Credentials supplied by the user from my.telegram.org. Never hardcode these. */
data class TelegramCredentials(val apiId: Int, val apiHash: String)

data class TelegramUser(val id: Long, val displayName: String, val username: String? = null)

sealed interface AuthState {
    data object Loading : AuthState
    data object NeedsCredentials : AuthState
    data object NeedsPhone : AuthState
    data class NeedsCode(val phoneNumber: String, val hint: String? = null) : AuthState
    data class NeedsPassword(val hint: String? = null) : AuthState
    data class Authenticated(val user: TelegramUser) : AuthState
    data class Error(val message: String, val retryable: Boolean = true) : AuthState
}

fun interface AuthStateListener { fun onAuthStateChanged(state: AuthState) }

/**
 * Boundary between the UI and TDLib. The real implementation will own the
 * TDLib client, its database directory and authorization-state updates.
 * UI code must never bypass this interface or invent authenticated data.
 */
interface TelegramClient {
    val authState: AuthState
    fun setAuthStateListener(listener: AuthStateListener?)
    fun start(credentials: TelegramCredentials?)
    fun submitCredentials(credentials: TelegramCredentials)
    fun submitPhoneNumber(phoneNumber: String)
    fun submitVerificationCode(code: String)
    fun submitTwoFactorPassword(password: String)
    fun logout()
    fun loadChatFolders(onResult: (Result<List<ChatFolder>>) -> Unit)
    /** First page of a chat's files (newest first); resets paging for that chat. */
    fun loadChatFiles(chatId: String, onResult: (Result<ChatFilesPage>) -> Unit)
    /** Next older page for a chat; deduped against pages already returned. */
    fun loadMoreChatFiles(chatId: String, onResult: (Result<ChatFilesPage>) -> Unit)
    fun loadVaultFiles(onResult: (Result<List<VaultFile>>) -> Unit)
    fun loadTransfers(onResult: (Result<List<TransferItem>>) -> Unit)
    /** Starts a TDLib download; result is a human status (started / local path). */
    fun downloadFile(file: VaultFile, onResult: (Result<String>) -> Unit)
    /** Uploads a local file into the Vault (Saved Messages) via TDLib SendMessage. */
    fun uploadToVault(localPath: String, fileName: String, onResult: (Result<String>) -> Unit)
}

/**
 * Honest placeholder until the TDLib native library is linked. It never
 * reports authentication, chats, files or transfers that do not exist.
 */
class StubTelegramClient : TelegramClient {
    override var authState: AuthState = AuthState.NeedsCredentials
        private set
    private var listener: AuthStateListener? = null

    private fun emit(state: AuthState) {
        authState = state
        listener?.onAuthStateChanged(state)
    }

    private fun notLinked() = emit(
        AuthState.Error(
            "TDLib is not linked in this build yet. Your details were not sent anywhere. " +
                "Link the TDLib native library to enable real Telegram sign-in."
        )
    )

    override fun setAuthStateListener(listener: AuthStateListener?) { this.listener = listener }
    override fun start(credentials: TelegramCredentials?) {
        if (credentials == null) emit(AuthState.NeedsCredentials) else notLinked()
    }
    override fun submitCredentials(credentials: TelegramCredentials) = notLinked()
    override fun submitPhoneNumber(phoneNumber: String) = notLinked()
    override fun submitVerificationCode(code: String) = notLinked()
    override fun submitTwoFactorPassword(password: String) = notLinked()
    override fun logout() = emit(AuthState.NeedsCredentials)

    private fun <T> unavailable(onResult: (Result<T>) -> Unit) =
        onResult(Result.failure(IllegalStateException("TDLib is not linked in this build yet.")))

    override fun loadChatFolders(onResult: (Result<List<ChatFolder>>) -> Unit) = unavailable(onResult)
    override fun loadChatFiles(chatId: String, onResult: (Result<ChatFilesPage>) -> Unit) = unavailable(onResult)
    override fun loadMoreChatFiles(chatId: String, onResult: (Result<ChatFilesPage>) -> Unit) = unavailable(onResult)
    override fun loadVaultFiles(onResult: (Result<List<VaultFile>>) -> Unit) = unavailable(onResult)
    override fun loadTransfers(onResult: (Result<List<TransferItem>>) -> Unit) = unavailable(onResult)
    override fun downloadFile(file: VaultFile, onResult: (Result<String>) -> Unit) = unavailable(onResult)
    override fun uploadToVault(localPath: String, fileName: String, onResult: (Result<String>) -> Unit) = unavailable(onResult)
}
