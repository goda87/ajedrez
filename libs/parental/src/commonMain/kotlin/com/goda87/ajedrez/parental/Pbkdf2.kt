package com.goda87.ajedrez.parental

/**
 * PBKDF2-HMAC-SHA256 (RFC 8018) in plain Kotlin, the same on every target including wasm. The PIN is a family
 * control, not strong cryptography (ADR-0008); a dependency for it would not make it safer on a rooted device.
 */
internal object Pbkdf2 {
    private const val HASH_BYTES = 32

    fun sha256(password: ByteArray, salt: ByteArray, iterations: Int, keyBytes: Int = HASH_BYTES): ByteArray {
        require(iterations > 0 && keyBytes > 0)
        val mac = HmacSha256(password)
        val blocks = (keyBytes + HASH_BYTES - 1) / HASH_BYTES
        val out = ByteArray(blocks * HASH_BYTES)
        for (block in 1..blocks) {
            var u = mac.compute(salt + intToBytes(block))
            val t = u.copyOf()
            repeat(iterations - 1) {
                u = mac.compute(u)
                for (i in t.indices) t[i] = (t[i].toInt() xor u[i].toInt()).toByte()
            }
            t.copyInto(out, (block - 1) * HASH_BYTES)
        }
        return out.copyOf(keyBytes)
    }

    private fun intToBytes(value: Int) = byteArrayOf(
        (value ushr Bits.B24).toByte(),
        (value ushr Bits.B16).toByte(),
        (value ushr Bits.B8).toByte(),
        value.toByte(),
    )
}

/** HMAC (RFC 2104) over [Sha256], with the key prepared once. */
internal class HmacSha256(key: ByteArray) {
    private val inner: ByteArray
    private val outer: ByteArray

    init {
        val block = ByteArray(Sha256.BLOCK_BYTES)
        val shortKey = if (key.size > Sha256.BLOCK_BYTES) Sha256.digest(key) else key
        shortKey.copyInto(block)
        inner = ByteArray(Sha256.BLOCK_BYTES) { (block[it].toInt() xor INNER_PAD).toByte() }
        outer = ByteArray(Sha256.BLOCK_BYTES) { (block[it].toInt() xor OUTER_PAD).toByte() }
    }

    fun compute(message: ByteArray): ByteArray = Sha256.digest(outer + Sha256.digest(inner + message))

    private companion object {
        const val INNER_PAD = 0x36
        const val OUTER_PAD = 0x5c
    }
}

/**
 * SHA-256 (FIPS 180-4). Its offsets and rotations are the standard's own numbers: named, they would only be harder
 * to check against it.
 */
@Suppress("MagicNumber")
internal object Sha256 {
    const val BLOCK_BYTES = 64

    private val K = intArrayOf(
        0x428a2f98,
        0x71374491,
        -0x4a3f0431,
        -0x164a245b,
        0x3956c25b,
        0x59f111f1,
        -0x6dc07d5c,
        -0x54e3a12b,
        -0x27f85568,
        0x12835b01,
        0x243185be,
        0x550c7dc3,
        0x72be5d74,
        -0x7f214e02,
        -0x6423f959,
        -0x3e640e8c,
        -0x1b64963f,
        -0x1041b87a,
        0x0fc19dc6,
        0x240ca1cc,
        0x2de92c6f,
        0x4a7484aa,
        0x5cb0a9dc,
        0x76f988da,
        -0x67c1aeae,
        -0x57ce3993,
        -0x4ffcd838,
        -0x40a68039,
        -0x391ff40d,
        -0x2a586eb9,
        0x06ca6351,
        0x14292967,
        0x27b70a85,
        0x2e1b2138,
        0x4d2c6dfc,
        0x53380d13,
        0x650a7354,
        0x766a0abb,
        -0x7e3d36d2,
        -0x6d8dd37b,
        -0x5d40175f,
        -0x57e599b5,
        -0x3db47490,
        -0x3893ae5d,
        -0x2e6d17e7,
        -0x2966f9dc,
        -0xbf1ca7b,
        0x106aa070,
        0x19a4c116,
        0x1e376c08,
        0x2748774c,
        0x34b0bcb5,
        0x391c0cb3,
        0x4ed8aa4a,
        0x5b9cca4f,
        0x682e6ff3,
        0x748f82ee,
        0x78a5636f,
        -0x7b3787ec,
        -0x7338fdf8,
        -0x6f410006,
        -0x5baf9315,
        -0x41065c09,
        -0x398e870e,
    )

    private val H0 = intArrayOf(
        0x6a09e667,
        -0x4498517b,
        0x3c6ef372,
        -0x5ab00ac6,
        0x510e527f,
        -0x64fa9774,
        0x1f83d9ab,
        0x5be0cd19,
    )

    fun digest(message: ByteArray): ByteArray {
        val h = H0.copyOf()
        val padded = pad(message)
        val w = IntArray(ROUNDS)
        for (chunk in padded.indices step BLOCK_BYTES) {
            for (i in 0 until WORDS) w[i] = readInt(padded, chunk + i * Bits.BYTES_PER_INT)
            for (i in WORDS until ROUNDS) {
                val s0 = w[i - 15].rotateRight(7) xor w[i - 15].rotateRight(18) xor (w[i - 15] ushr 3)
                val s1 = w[i - 2].rotateRight(17) xor w[i - 2].rotateRight(19) xor (w[i - 2] ushr 10)
                w[i] = w[i - 16] + s0 + w[i - 7] + s1
            }
            compress(h, w)
        }
        val out = ByteArray(h.size * Bits.BYTES_PER_INT)
        h.forEachIndexed { i, word -> writeInt(out, i * Bits.BYTES_PER_INT, word) }
        return out
    }

    @Suppress("MagicNumber")
    private fun compress(h: IntArray, w: IntArray) {
        var a = h[0]
        var b = h[1]
        var c = h[2]
        var d = h[3]
        var e = h[4]
        var f = h[5]
        var g = h[6]
        var hh = h[7]
        for (i in 0 until ROUNDS) {
            val s1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
            val ch = (e and f) xor (e.inv() and g)
            val t1 = hh + s1 + ch + K[i] + w[i]
            val s0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
            val maj = (a and b) xor (a and c) xor (b and c)
            val t2 = s0 + maj
            hh = g
            g = f
            f = e
            e = d + t1
            d = c
            c = b
            b = a
            a = t1 + t2
        }
        h[0] += a
        h[1] += b
        h[2] += c
        h[3] += d
        h[4] += e
        h[5] += f
        h[6] += g
        h[7] += hh
    }

    private fun pad(message: ByteArray): ByteArray {
        val bitLength = message.size.toLong() * Bits.BITS_PER_BYTE
        val total = ((message.size + 1 + LENGTH_BYTES + BLOCK_BYTES - 1) / BLOCK_BYTES) * BLOCK_BYTES
        val padded = message.copyOf(total)
        padded[message.size] = END_BIT
        for (i in 0 until LENGTH_BYTES) {
            padded[total - 1 - i] = (bitLength ushr (Bits.BITS_PER_BYTE * i)).toByte()
        }
        return padded
    }

    private fun readInt(bytes: ByteArray, at: Int): Int =
        ((bytes[at].toInt() and BYTE) shl Bits.B24) or
            ((bytes[at + 1].toInt() and BYTE) shl Bits.B16) or
            ((bytes[at + 2].toInt() and BYTE) shl Bits.B8) or
            (bytes[at + 3].toInt() and BYTE)

    private fun writeInt(bytes: ByteArray, at: Int, value: Int) {
        bytes[at] = (value ushr Bits.B24).toByte()
        bytes[at + 1] = (value ushr Bits.B16).toByte()
        bytes[at + 2] = (value ushr Bits.B8).toByte()
        bytes[at + 3] = value.toByte()
    }

    private const val ROUNDS = 64
    private const val WORDS = 16
    private const val LENGTH_BYTES = 8
    private const val END_BIT = 0x80.toByte()
    private const val BYTE = 0xff
}

private object Bits {
    const val B8 = 8
    const val B16 = 16
    const val B24 = 24
    const val BITS_PER_BYTE = 8
    const val BYTES_PER_INT = 4
}
