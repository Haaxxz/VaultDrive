import Foundation

@MainActor
final class AppSession: ObservableObject {
    enum LoadState: Equatable {
        case idle
        case loading
        case loaded
        case failed(String)
    }

    @Published private(set) var authState: TelegramAuthState = .signedOut
    @Published private(set) var savedCredentials: TelegramCredentials?
    @Published private(set) var isWorking = false
    @Published var errorMessage: String?

    @Published private(set) var chats: [ChatFolder] = []
    @Published private(set) var vaultFolders: [VaultFolder] = []
    @Published private(set) var recentItems: [VaultItem] = []
    @Published private(set) var gallerySections: [GallerySection] = []
    @Published private(set) var transfers: [Transfer] = []
    @Published private(set) var loadState: LoadState = .idle

    private let client: TelegramClient
    private let credentialStore: CredentialStore
    private var didRestore = false

    init(client: TelegramClient? = nil,
         credentialStore: CredentialStore = KeychainCredentialStore()) {
        self.client = client ?? TdlibTelegramClient()
        self.credentialStore = credentialStore
    }

    var account: TelegramAccount? { authState.account }
    var isAuthenticated: Bool { authState.isAuthenticated }

    func restore() async {
        guard !didRestore else { return }
        didRestore = true
        do {
            savedCredentials = try credentialStore.loadCredentials()
            authState = try await client.restoreSession(credentials: savedCredentials)
            if isAuthenticated { await loadRealData() }
        } catch {
            authState = .signedOut
            errorMessage = error.localizedDescription
        }
    }

    func beginLogin(apiIDText: String, apiHash: String, phoneNumber: String) async {
        errorMessage = nil
        let trimmedHash = apiHash.trimmingCharacters(in: .whitespacesAndNewlines)
        let trimmedPhone = phoneNumber.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let apiID = Int(apiIDText.trimmingCharacters(in: .whitespacesAndNewlines)), apiID > 0 else {
            errorMessage = TelegramClientError.invalidAPIID.localizedDescription
            return
        }
        guard trimmedHash.count >= 16 else {
            errorMessage = TelegramClientError.invalidAPIHash.localizedDescription
            return
        }
        guard trimmedPhone.hasPrefix("+"), trimmedPhone.filter(\.isNumber).count >= 7 else {
            errorMessage = TelegramClientError.invalidPhoneNumber.localizedDescription
            return
        }

        let credentials = TelegramCredentials(apiID: apiID, apiHash: trimmedHash, phoneNumber: trimmedPhone)
        isWorking = true
        defer { isWorking = false }
        do {
            try credentialStore.saveCredentials(credentials)
            savedCredentials = credentials
            authState = try await client.beginLogin(credentials: credentials)
            if isAuthenticated { await loadRealData() }
        } catch {
            authState = .signedOut
            errorMessage = error.localizedDescription
        }
    }

    func resendCode() async {
        await performAuth { try await client.resendCode() }
    }

    func submitCode(_ code: String) async {
        let clean = code.filter(\.isNumber)
        guard clean.count >= 5 else {
            errorMessage = TelegramClientError.invalidCode.localizedDescription
            return
        }
        await performAuth { try await client.submitCode(clean) }
    }

    func submitPassword(_ password: String) async {
        guard !password.isEmpty else {
            errorMessage = TelegramClientError.invalidPassword.localizedDescription
            return
        }
        await performAuth { try await client.submitPassword(password) }
    }

    func cancelLogin() {
        authState = .signedOut
        errorMessage = nil
        isWorking = false
    }

    func logout() async {
        isWorking = true
        defer { isWorking = false }
        do { authState = try await client.logout() }
        catch { authState = .signedOut }
        clearLoadedData()
        errorMessage = nil
    }

    func forgetSavedCredentials() {
        do {
            try credentialStore.clearCredentials()
            savedCredentials = nil
            errorMessage = nil
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    func reload() async {
        guard isAuthenticated else { return }
        await loadRealData()
    }

    func search(query: String, kind: FileKind?) async throws -> [VaultItem] {
        guard isAuthenticated else { throw TelegramClientError.notAuthenticated }
        return try await client.search(query: query, kind: kind)
    }

    private func performAuth(_ operation: () async throws -> TelegramAuthState) async {
        errorMessage = nil
        isWorking = true
        defer { isWorking = false }
        do {
            authState = try await operation()
            if isAuthenticated { await loadRealData() }
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    private func loadRealData() async {
        loadState = .loading
        do {
            async let chats = client.loadChats()
            async let folders = client.loadVaultFolders()
            async let recent = client.loadRecentItems()
            async let gallery = client.loadGallerySections()
            async let transfers = client.loadTransfers()
            self.chats = try await chats
            self.vaultFolders = try await folders
            self.recentItems = try await recent
            self.gallerySections = try await gallery
            self.transfers = try await transfers
            loadState = .loaded
        } catch {
            clearLoadedData()
            loadState = .failed(error.localizedDescription)
        }
    }

    private func clearLoadedData() {
        chats = []
        vaultFolders = []
        recentItems = []
        gallerySections = []
        transfers = []
        loadState = .idle
    }
}
