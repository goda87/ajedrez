package com.goda87.ajedrez.server

import java.security.MessageDigest
import java.text.Normalizer

private val random = java.security.SecureRandom()

internal actual fun secureRandomBytes(size: Int): ByteArray = ByteArray(size).also(random::nextBytes)

internal actual fun sha256Hex(text: String): String =
    MessageDigest.getInstance("SHA-256").digest(text.encodeToByteArray()).toHexString()

internal actual fun decomposed(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)
