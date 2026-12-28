import Foundation
import RecallLibrary
import Security

/// Server keys, on this device only and readable only while it is unlocked. They aren't synced and don't move to a restored phone.
struct Keychain: SecretStoring {
    struct Failure: Error { let status: OSStatus }

    let service: String

    private var all: [String: Any] {
        [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service, kSecAttrSynchronizable as String: false]
    }

    func key(for origin: String) throws -> String? {
        var query = all
        query[kSecAttrAccount as String] = origin
        query[kSecReturnData as String] = true
        var found: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &found)
        if status == errSecItemNotFound { return nil }
        guard status == errSecSuccess, let data = found as? Data else { throw Failure(status: status) }
        return String(data: data, encoding: .utf8)
    }

    func save(_ key: String, for origin: String) throws {
        try deleteAll()
        var item = all
        item[kSecAttrAccount as String] = origin
        item[kSecAttrAccessible as String] = kSecAttrAccessibleWhenUnlockedThisDeviceOnly
        item[kSecValueData as String] = Data(key.utf8)
        let status = SecItemAdd(item as CFDictionary, nil)
        guard status == errSecSuccess else { throw Failure(status: status) }
    }

    func deleteAll() throws {
        let status = SecItemDelete(all as CFDictionary)
        guard status == errSecSuccess || status == errSecItemNotFound else { throw Failure(status: status) }
    }
}
