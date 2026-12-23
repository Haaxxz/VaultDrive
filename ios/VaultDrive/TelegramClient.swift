import Foundation

struct TelegramCredentials: Codable, Equatable {
    var apiID: Int
    var apiHash: String
    var phoneNumber: String
}

struct TelegramAccount: Identifiable, Equatable {
    var id: Int64
    var displayName: String
    var username: String?
    var phoneNumber: String?
}

enum TelegramAuthState: Equatable {
    case signedOut
    case waitingForCode(phoneNumber: String)
    case waitingForPassword(hint: String?)
    case authenticated(TelegramAccount)

    var account: TelegramAccount? {
        if case let .authenticated(account) = self { return account }
        return nil
    }
    var isAuthenticated: Bool { account != nil }
}

enum TelegramClientError: LocalizedError, Equatable {
    case tdlibNotLinked
    case invalidAPIID
    case invalidAPIHash
    case invalidPhoneNumber
    case invalidCode
    case invalidPassword
    case notAuthenticated
    case underlying(String)

    var errorDescription: String? {
        switch self {
        case .tdlibNotLinked:
            return "TDLib is not linked in this build yet. Your details can be saved securely, but Telegram sign-in cannot complete until the TDLib framework is added."
        case .invalidAPIID: return "Enter the numeric Telegram API ID from my.telegram.org."
        case .invalidAPIHash: return "Enter the Telegram API hash from my.telegram.org."
        case .invalidPhoneNumber: return "Enter your phone number in international format, for example +971…"
        case .invalidCode: return "That verification code was not accepted."
        case .invalidPassword: return "That two-step verification password was not accepted."
        case .notAuthenticated: return "Sign in to Telegram before opening your vault."
        case let .underlying(message): return message
        }
    }
}

/// Boundary between VaultDrive and TDLib. A production implementation owns the
/// TDLib client, authorization-state updates, chat/file indexing and transfers.
/// UI code must never invent data when this layer cannot provide it.
protocol TelegramClient: AnyObject {
    var authState: TelegramAuthState { get }
    func restoreSession(credentials: TelegramCredentials?) async throws -> TelegramAuthState
    func beginLogin(credentials: TelegramCredentials) async throws -> TelegramAuthState
    func resendCode() async throws -> TelegramAuthState
    func submitCode(_ code: String) async throws -> TelegramAuthState
    func submitPassword(_ password: String) async throws -> TelegramAuthState
    func logout() async throws -> TelegramAuthState

    func loadChats() async throws -> [ChatFolder]
    func loadVaultFolders() async throws -> [VaultFolder]
    func loadRecentItems() async throws -> [VaultItem]
    func loadGallerySections() async throws -> [GallerySection]
    func loadTransfers() async throws -> [Transfer]
    func search(query: String, kind: FileKind?) async throws -> [VaultItem]
}

/// Deliberately honest placeholder used until the TDLib binary is linked.
/// It never reports a fake login, chat, file or transfer.
final class StubTelegramClient: TelegramClient {
    private(set) var authState: TelegramAuthState = .signedOut

    func restoreSession(credentials: TelegramCredentials?) async throws -> TelegramAuthState {
        authState = .signedOut
        return authState
    }
    func beginLogin(credentials: TelegramCredentials) async throws -> TelegramAuthState {
        throw TelegramClientError.tdlibNotLinked
    }
    func resendCode() async throws -> TelegramAuthState { throw TelegramClientError.tdlibNotLinked }
    func submitCode(_ code: String) async throws -> TelegramAuthState { throw TelegramClientError.tdlibNotLinked }
    func submitPassword(_ password: String) async throws -> TelegramAuthState { throw TelegramClientError.tdlibNotLinked }
    func logout() async throws -> TelegramAuthState {
        authState = .signedOut
        return authState
    }
    func loadChats() async throws -> [ChatFolder] { throw TelegramClientError.tdlibNotLinked }
    func loadVaultFolders() async throws -> [VaultFolder] { throw TelegramClientError.tdlibNotLinked }
    func loadRecentItems() async throws -> [VaultItem] { throw TelegramClientError.tdlibNotLinked }
    func loadGallerySections() async throws -> [GallerySection] { throw TelegramClientError.tdlibNotLinked }
    func loadTransfers() async throws -> [Transfer] { throw TelegramClientError.tdlibNotLinked }
    func search(query: String, kind: FileKind?) async throws -> [VaultItem] { throw TelegramClientError.tdlibNotLinked }
}
