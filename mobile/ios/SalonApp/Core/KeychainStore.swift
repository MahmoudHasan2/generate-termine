import Foundation
import Security

/// Speichert das Anmelde-Token in der iOS-Keychain (nur dieses Gerät, nach erster Entsperrung).
final class KeychainTokenStore: TokenStore {
    private let service = "de.salonapp.app.session"
    private let account = "token"
    private var cached: String??

    var token: String? {
        get {
            if let cached { return cached }
            var query = base()
            query[kSecReturnData as String] = true
            query[kSecMatchLimit as String] = kSecMatchLimitOne
            var item: CFTypeRef?
            let value: String? = SecItemCopyMatching(query as CFDictionary, &item) == errSecSuccess
                ? (item as? Data).flatMap { String(data: $0, encoding: .utf8) } : nil
            cached = .some(value)
            return value
        }
        set {
            cached = .some(newValue)
            SecItemDelete(base() as CFDictionary)
            guard let newValue, let data = newValue.data(using: .utf8) else { return }
            var add = base()
            add[kSecValueData as String] = data
            add[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
            SecItemAdd(add as CFDictionary, nil)
        }
    }

    private func base() -> [String: Any] {
        [kSecClass as String: kSecClassGenericPassword, kSecAttrService as String: service, kSecAttrAccount as String: account]
    }
}
