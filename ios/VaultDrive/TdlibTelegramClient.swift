import Foundation
import TDLibKit
import UIKit

/// Real TDLib-backed client (Swiftgram TDLibKit).
///
/// Auth is driven by TDLib authorization states: parameters -> phone ->
/// code -> optional 2FA password -> ready. Credentials come only from the
/// login form / Keychain; nothing is hardcoded. Chat/file indexing is a
/// later milestone, so load methods return honest empty collections once
/// authenticated instead of invented data.
@MainActor
final class TdlibTelegramClient: TelegramClient {
    private(set) var authState: TelegramAuthState = .signedOut

    /// TDLibKit requires exactly one manager: td_receive runs on one thread.
    private static let manager = TDLibClientManager()

    private var client: TDLibClient?
    private var credentials: TelegramCredentials?
    private var latestState: AuthorizationState?

    // MARK: - Session / login

    func restoreSession(credentials: TelegramCredentials?) async throws -> TelegramAuthState {
        guard let credentials else {
            authState = .signedOut
            return authState
        }
        // Restoring must never send a fresh code by itself: if TDLib is
        // waiting for a phone number, there is no live session to restore.
        let state = try await ensureClient(credentials: credentials)
        return try await map(state, sendPhoneIfNeeded: false)
    }

    func beginLogin(credentials: TelegramCredentials) async throws -> TelegramAuthState {
        let state = try await ensureClient(credentials: credentials)
        return try await map(state, sendPhoneIfNeeded: true)
    }

    func resendCode() async throws -> TelegramAuthState {
        let client = try requireClient()
        do {
            _ = try await client.resendAuthenticationCode(reason: nil)
        } catch {
            throw mapError(error)
        }
        return try await map(try await currentState(), sendPhoneIfNeeded: false)
    }

    func submitCode(_ code: String) async throws -> TelegramAuthState {
        let client = try requireClient()
        do {
            _ = try await client.checkAuthenticationCode(code: code)
        } catch {
            throw mapError(error)
        }
        return try await map(try await waitForStableState(), sendPhoneIfNeeded: false)
    }

    func submitPassword(_ password: String) async throws -> TelegramAuthState {
        let client = try requireClient()
        do {
            _ = try await client.checkAuthenticationPassword(password: password)
        } catch {
            throw mapError(error)
        }
        return try await map(try await waitForStableState(), sendPhoneIfNeeded: false)
    }

    func logout() async throws -> TelegramAuthState {
        if let client {
            // Proper logout destroys local TDLib data. If the network call
            // fails we still drop the local client so the UI signs out.
            _ = try? await client.logOut()
        }
        client = nil
        credentials = nil
        latestState = nil
        authState = .signedOut
        return authState
    }

    // MARK: - Data (indexing milestone; honest empties, never invented)

    func loadChats() async throws -> [ChatFolder] { try requireAuthenticated(); return [] }
    func loadVaultFolders() async throws -> [VaultFolder] { try requireAuthenticated(); return [] }
    func loadRecentItems() async throws -> [VaultItem] { try requireAuthenticated(); return [] }
    func loadGallerySections() async throws -> [GallerySection] { try requireAuthenticated(); return [] }
    func loadTransfers() async throws -> [Transfer] { try requireAuthenticated(); return [] }
    func search(query: String, kind: FileKind?) async throws -> [VaultItem] {
        try requireAuthenticated()
        return []
    }

    // MARK: - Client setup

    private func ensureClient(credentials: TelegramCredentials) async throws -> AuthorizationState {
        self.credentials = credentials
        if client == nil {
            client = Self.manager.createClient(updateHandler: { [weak self] data, tdClient in
                guard let update = try? tdClient.decoder.decode(Update.self, from: data),
                      case let .updateAuthorizationState(payload) = update else { return }
                let state = payload.authorizationState
                Task { @MainActor [weak self] in
                    self?.latestState = state
                }
            })
        }
        var state = try await currentState()
        if case .authorizationStateWaitTdlibParameters = state {
            try await setParameters(credentials: credentials)
            state = try await waitForStableState()
        }
        return state
    }

    private func setParameters(credentials: TelegramCredentials) async throws {
        let client = try requireClient()
        let base = try applicationSupportDirectory()
            .appendingPathComponent("VaultDrive", isDirectory: true)
        let databaseDirectory = base.appendingPathComponent("tdlib-database", isDirectory: true)
        let filesDirectory = base.appendingPathComponent("tdlib-files", isDirectory: true)
        for directory in [databaseDirectory, filesDirectory] {
            try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        }
        let appVersion = Bundle.main.object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "0.1.0"
        do {
            _ = try await client.setTdlibParameters(
                apiHash: credentials.apiHash,
                apiId: credentials.apiID,
                applicationVersion: appVersion,
                databaseDirectory: databaseDirectory.path,
                databaseEncryptionKey: nil,
                deviceModel: UIDevice.current.model,
                filesDirectory: filesDirectory.path,
                systemLanguageCode: Locale.current.identifier,
                systemVersion: UIDevice.current.systemVersion,
                useChatInfoDatabase: true,
                useFileDatabase: true,
                useMessageDatabase: true,
                useSecretChats: false,
                useTestDc: false
            )
        } catch {
            throw mapError(error)
        }
    }

    private func applicationSupportDirectory() throws -> URL {
        guard let url = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first else {
            throw TelegramClientError.underlying("Application Support directory is unavailable.")
        }
        return url
    }

    // MARK: - State handling

    private func currentState() async throws -> AuthorizationState {
        let client = try requireClient()
        do {
            let state = try await client.getAuthorizationState()
            latestState = state
            return state
        } catch {
            throw mapError(error)
        }
    }

    /// Polls the offline authorization state until TDLib leaves a
    /// transitional state. Update notifications also feed `latestState`.
    private func waitForStableState(timeoutSeconds: Double = 30) async throws -> AuthorizationState {
        let deadline = Date().addingTimeInterval(timeoutSeconds)
        while true {
            let state = try await currentState()
            if !isTransitional(state) { return state }
            if Date() >= deadline {
                throw TelegramClientError.underlying("Telegram did not finish signing in in time. Check your connection and try again.")
            }
            try await Task.sleep(nanoseconds: 300_000_000)
        }
    }

    private func isTransitional(_ state: AuthorizationState) -> Bool {
        switch state {
        case .authorizationStateWaitTdlibParameters, .authorizationStateLoggingOut, .authorizationStateClosing:
            return true
        default:
            return false
        }
    }

    private func map(_ state: AuthorizationState, sendPhoneIfNeeded: Bool) async throws -> TelegramAuthState {
        switch state {
        case .authorizationStateReady:
            authState = .authenticated(try await fetchAccount())
        case let .authorizationStateWaitCode(payload):
            // "Change number" path: a fresh login attempt with a different
            // number must re-submit it; TDLib allows setAuthenticationPhoneNumber
            // from waitCode/waitPassword when no query is pending.
            if sendPhoneIfNeeded, let credentials,
               digits(payload.codeInfo.phoneNumber) != digits(credentials.phoneNumber) {
                try await sendPhoneNumber(credentials.phoneNumber)
                return try await map(try await waitForStableState(), sendPhoneIfNeeded: false)
            }
            authState = .waitingForCode(phoneNumber: payload.codeInfo.phoneNumber)
        case let .authorizationStateWaitPassword(payload):
            let hint = payload.passwordHint.isEmpty ? nil : payload.passwordHint
            authState = .waitingForPassword(hint: hint)
        case .authorizationStateWaitPhoneNumber:
            guard sendPhoneIfNeeded, let credentials else {
                authState = .signedOut
                return authState
            }
            try await sendPhoneNumber(credentials.phoneNumber)
            return try await map(try await waitForStableState(), sendPhoneIfNeeded: false)
        case .authorizationStateWaitEmailAddress, .authorizationStateWaitEmailCode:
            throw TelegramClientError.underlying("Telegram asked for email verification, which VaultDrive does not support yet.")
        case .authorizationStateWaitRegistration:
            throw TelegramClientError.underlying("This phone number is not registered on Telegram yet. Register in the official app first.")
        case .authorizationStateWaitOtherDeviceConfirmation:
            throw TelegramClientError.underlying("Telegram asked for confirmation on another device, which VaultDrive does not support yet.")
        case .authorizationStateWaitPremiumPurchase:
            throw TelegramClientError.underlying("Telegram requires a Premium purchase to sign in with this number.")
        case .authorizationStateClosed:
            client = nil
            authState = .signedOut
        case .authorizationStateWaitTdlibParameters, .authorizationStateLoggingOut, .authorizationStateClosing:
            return try await map(try await waitForStableState(), sendPhoneIfNeeded: sendPhoneIfNeeded)
        }
        return authState
    }

    private func sendPhoneNumber(_ phoneNumber: String) async throws {
        let client = try requireClient()
        do {
            _ = try await client.setAuthenticationPhoneNumber(
                phoneNumber: phoneNumber,
                settings: nil
            )
        } catch {
            throw mapError(error)
        }
    }

    private func digits(_ value: String) -> String {
        value.filter(\.isNumber)
    }

    private func fetchAccount() async throws -> TelegramAccount {
        let client = try requireClient()
        do {
            let me = try await client.getMe()
            let name = [me.firstName, me.lastName]
                .filter { !$0.isEmpty }
                .joined(separator: " ")
            return TelegramAccount(
                id: me.id,
                displayName: name.isEmpty ? "Telegram user" : name,
                username: me.usernames?.activeUsernames.first,
                phoneNumber: me.phoneNumber.isEmpty ? credentials?.phoneNumber : me.phoneNumber
            )
        } catch {
            throw mapError(error)
        }
    }

    // MARK: - Helpers

    private func requireClient() throws -> TDLibClient {
        guard let client else { throw TelegramClientError.notAuthenticated }
        return client
    }

    private func requireAuthenticated() throws {
        guard authState.isAuthenticated else { throw TelegramClientError.notAuthenticated }
    }

    private func mapError(_ error: Swift.Error) -> TelegramClientError {
        if let tdError = error as? TDLibKit.Error {
            // TDLib: code 406 messages must not be shown to the user.
            if tdError.code == 406 {
                return .underlying("Telegram rejected the request. Check your API ID, API hash and phone number.")
            }
            return .underlying(tdError.message)
        }
        if let clientError = error as? TelegramClientError {
            return clientError
        }
        return .underlying(error.localizedDescription)
    }
}
