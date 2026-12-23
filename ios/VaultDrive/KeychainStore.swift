import Foundation
import Security

protocol CredentialStore {
    func loadCredentials() throws -> TelegramCredentials?
    func saveCredentials(_ credentials: TelegramCredentials) throws
    func clearCredentials() throws
}

enum KeychainStoreError: LocalizedError {
    case unexpectedStatus(OSStatus)
    case encodingFailed
    var errorDescription: String? {
        switch self {
        case let .unexpectedStatus(status): return "Keychain could not be accessed (status \(status))."
        case .encodingFailed: return "Credentials could not be prepared for secure storage."
        }
    }
}

/// Stores only API ID, API hash and phone number. Verification codes and the
/// two-step verification password are never persisted.
final class KeychainCredentialStore: CredentialStore {
    private let service = "app.vaultdrive.telegram"
    private let account = "api-credentials"

    private var baseQuery: [String: Any] {
        [kSecClass as String: kSecClassGenericPassword,
         kSecAttrService as String: service,
         kSecAttrAccount as String: account]
    }

    func loadCredentials() throws -> TelegramCredentials? {
        var query = baseQuery
        query[kSecReturnData as String] = true
        query[kSecMatchLimit as String] = kSecMatchLimitOne
        var item: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &item)
        if status == errSecItemNotFound { return nil }
        guard status == errSecSuccess, let data = item as? Data else {
            throw KeychainStoreError.unexpectedStatus(status)
        }
        return try JSONDecoder().decode(TelegramCredentials.self, from: data)
    }

    func saveCredentials(_ credentials: TelegramCredentials) throws {
        guard let data = try? JSONEncoder().encode(credentials) else {
            throw KeychainStoreError.encodingFailed
        }
        let attributes: [String: Any] = [
            kSecValueData as String: data,
            kSecAttrAccessible as String: kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        ]
        let updateStatus = SecItemUpdate(baseQuery as CFDictionary, attributes as CFDictionary)
        if updateStatus == errSecSuccess { return }
        guard updateStatus == errSecItemNotFound else {
            throw KeychainStoreError.unexpectedStatus(updateStatus)
        }
        var addQuery = baseQuery
        attributes.forEach { addQuery[$0.key] = $0.value }
        let addStatus = SecItemAdd(addQuery as CFDictionary, nil)
        guard addStatus == errSecSuccess else { throw KeychainStoreError.unexpectedStatus(addStatus) }
    }

    func clearCredentials() throws {
        let status = SecItemDelete(baseQuery as CFDictionary)
        guard status == errSecSuccess || status == errSecItemNotFound else {
            throw KeychainStoreError.unexpectedStatus(status)
        }
    }
}
