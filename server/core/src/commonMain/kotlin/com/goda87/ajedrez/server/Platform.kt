package com.goda87.ajedrez.server

import kotlin.io.encoding.Base64
import kotlin.random.Random

// The few platform facts the services need, tiny and stateless (CLAUDE.md allows `expect`/`actual` for those).

/** [size] bytes from the platform's cryptographically secure generator. */
internal expect fun secureRandomBytes(size: Int): ByteArray

/** The SHA-256 of [text]'s UTF-8 bytes, as lower-case hex. */
internal expect fun sha256Hex(text: String): String

/** [text] decomposed (Unicode NFD), so that accents become separate marks that `\p{M}` matches. */
internal expect fun decomposed(text: String): String

/** Lower case is up to the caller; this only drops the accents: "Peón" → "Peon". */
internal fun withoutAccents(text: String): String = decomposed(text).replace(MARKS, "")

private val MARKS = Regex("\\p{M}")

/** Codes, tokens and colours are drawn from here: never from a seeded or predictable [Random]. */
public object SecureRandom : Random() {
    override fun nextBits(bitCount: Int): Int {
        if (bitCount == 0) return 0
        val bytes = secureRandomBytes(Int.SIZE_BYTES)
        val value = bytes.fold(0) { acc, byte -> (acc shl Byte.SIZE_BITS) or (byte.toInt() and BYTE_MASK) }
        return value ushr (Int.SIZE_BITS - bitCount)
    }

    /** [size] random bytes as URL-safe Base64 without padding: tokens and tickets. */
    public fun token(size: Int): String = UrlBase64.encode(secureRandomBytes(size))

    private const val BYTE_MASK = 0xFF
}

private val UrlBase64 = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
