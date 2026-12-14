package com.goda87.ajedrez.storage

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecItemUpdate
import platform.Security.errSecDuplicateItem
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData

/**
 * iOS: generic passwords in the Keychain, readable only on this device once it has been unlocked after a reboot
 * (`AfterFirstUnlockThisDeviceOnly`: never in backups, never on another device). Create it with [forThisInstall]:
 * Keychain items outlive the app, the PIN does not.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
public class KeychainStore(private val service: String = DEFAULT_SERVICE) : SecureStore {
    override fun getString(key: String): String? = memScoped {
        val result = alloc<CFTypeRefVar>()
        val status = withQuery(key, kSecReturnData to kCFBooleanTrue, kSecMatchLimit to kSecMatchLimitOne) {
            SecItemCopyMatching(it, result.ptr)
        }
        if (status != errSecSuccess) return null
        val data = CFBridgingRelease(result.value) as? NSData ?: return null
        NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
    }

    /** Updates the item in place (or adds it); fails rather than leaving the old value gone and the new one unsaved. */
    override fun putString(key: String, value: String) {
        val data = checkNotNull(NSString.create(string = value).dataUsingEncoding(NSUTF8StringEncoding))
        val bridged = CFBridgingRetain(data)
        try {
            val update = {
                withQuery(key) { query ->
                    withDictionary(listOf(kSecValueData to bridged)) { SecItemUpdate(query, it) }
                }
            }
            val updated = update()
            val status = if (updated == errSecItemNotFound) {
                val added = withQuery(
                    key,
                    kSecValueData to bridged,
                    kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
                ) { SecItemAdd(it, null) }
                // Another thread added it between our update and add: update the item that now exists.
                if (added == errSecDuplicateItem) update() else added
            } else {
                updated
            }
            check(status == errSecSuccess) { "Keychain write failed: $status" }
        } finally {
            CFRelease(bridged)
        }
    }

    override fun remove(key: String) {
        withQuery(key) { SecItemDelete(it) }
    }

    /** Removes every item of this store's service. */
    public fun clear() {
        val serviceRef = CFBridgingRetain(NSString.create(string = service))
        try {
            withDictionary(listOf(kSecClass to kSecClassGenericPassword, kSecAttrService to serviceRef)) {
                SecItemDelete(it)
            }
        } finally {
            CFRelease(serviceRef)
        }
    }

    /** Runs [block] with a query for [key]'s item plus [extra] entries. */
    private inline fun <T> withQuery(
        key: String,
        vararg extra: Pair<CFStringRef?, CFTypeRef?>,
        block: (CFDictionaryRef?) -> T,
    ): T {
        val serviceRef = CFBridgingRetain(NSString.create(string = service))
        val accountRef = CFBridgingRetain(NSString.create(string = key))
        try {
            val entries = listOf(
                kSecClass to kSecClassGenericPassword,
                kSecAttrService to serviceRef,
                kSecAttrAccount to accountRef,
            ) + extra
            return withDictionary(entries, block)
        } finally {
            CFRelease(serviceRef)
            CFRelease(accountRef)
        }
    }

    private inline fun <T> withDictionary(
        entries: List<Pair<CFStringRef?, CFTypeRef?>>,
        block: (CFDictionaryRef?) -> T,
    ): T {
        val dictionary = CFDictionaryCreateMutable(
            null,
            entries.size.convert(),
            kCFTypeDictionaryKeyCallBacks.ptr,
            kCFTypeDictionaryValueCallBacks.ptr,
        )
        entries.forEach { (k, v) -> CFDictionaryAddValue(dictionary, k, v) }
        try {
            return block(dictionary)
        } finally {
            CFRelease(dictionary)
        }
    }

    public companion object {
        private const val DEFAULT_SERVICE = "com.goda87.ajedrez.secure"
        private const val INSTALLED = "secure.installed"

        /**
         * The store for this installation of the app. Keychain items survive uninstalling the app while
         * [installMarker] (`UserDefaults`, where the PIN lives) does not: on a reinstall the old tokens are wiped,
         * so deleting the app cannot trade the adult's PIN for a fresh one and keep the family's sessions.
         */
        public fun forThisInstall(installMarker: KeyValueStore): KeychainStore = KeychainStore().also { store ->
            if (installMarker.getString(INSTALLED) == null) {
                store.clear()
                installMarker.putString(INSTALLED, "true")
            }
        }
    }
}
