package com.goda87.ajedrez.server

import org.khronos.webgl.Int8Array
import org.khronos.webgl.Uint8Array

// Node and Cloudflare Workers (with `nodejs_compat`) both have Web Crypto's `getRandomValues` and `node:crypto`.

@Suppress("UnusedParameter") // An external declaration: the parameters are JavaScript's.
@JsModule("node:crypto")
@JsNonModule
private external object NodeCrypto {
    fun createHash(algorithm: String): Hash
}

private external interface Hash {
    fun update(data: String, encoding: String): Hash

    fun digest(encoding: String): String
}

internal actual fun secureRandomBytes(size: Int): ByteArray {
    val bytes = Uint8Array(size)
    js("globalThis.crypto").getRandomValues(bytes)
    return Int8Array(bytes.buffer).unsafeCast<ByteArray>()
}

internal actual fun sha256Hex(text: String): String = NodeCrypto.createHash("sha256").update(text, "utf8").digest("hex")

internal actual fun decomposed(text: String): String = text.asDynamic().normalize("NFD").unsafeCast<String>()
