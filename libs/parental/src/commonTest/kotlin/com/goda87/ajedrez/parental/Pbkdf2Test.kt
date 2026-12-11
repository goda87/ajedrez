package com.goda87.ajedrez.parental

import kotlin.test.Test
import kotlin.test.assertEquals

/** Known answers: FIPS 180-4 for SHA-256, RFC 4231 for HMAC, and the widely used PBKDF2-HMAC-SHA256 vectors. */
class Pbkdf2Test {
    private fun hex(bytes: ByteArray) = bytes.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    @Test
    fun sha256KnownAnswers() {
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            hex(Sha256.digest(ByteArray(0))),
        )
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            hex(Sha256.digest("abc".encodeToByteArray())),
        )
        assertEquals(
            "248d6a61d20638b8e5c026930c3e6039a33ce45964ff2167f6ecedd419db06c1",
            hex(Sha256.digest("abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq".encodeToByteArray())),
        )
    }

    @Test
    fun hmacKnownAnswer() {
        // RFC 4231, test case 2.
        assertEquals(
            "5bdcc146bf60754e6a042426089575c75a003f089d2739839dec58b964ec3843",
            hex(HmacSha256("Jefe".encodeToByteArray()).compute("what do ya want for nothing?".encodeToByteArray())),
        )
    }

    @Test
    fun pbkdf2KnownAnswers() {
        val password = "password".encodeToByteArray()
        val salt = "salt".encodeToByteArray()
        assertEquals(
            "120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b",
            hex(Pbkdf2.sha256(password, salt, 1)),
        )
        assertEquals(
            "ae4d0c95af6b46d32d0adff928f06dd02a303f8ef3c251dfd6e2d85a95474c43",
            hex(Pbkdf2.sha256(password, salt, 2)),
        )
        assertEquals(
            "c5e478d59288c841aa530db6845c4c8d962893a001ce4e11a4963873aa98134a",
            hex(Pbkdf2.sha256(password, salt, 4096)),
        )
        assertEquals(
            "348c89dbcbd32b2f32d814b8116e84cf2b17347ebc1800181c4e2a1fb8dd53e1c635518c7dac47e9",
            hex(
                Pbkdf2.sha256(
                    "passwordPASSWORDpassword".encodeToByteArray(),
                    "saltSALTsaltSALTsaltSALTsaltSALTsalt".encodeToByteArray(),
                    4096,
                    40,
                ),
            ),
        )
    }
}
