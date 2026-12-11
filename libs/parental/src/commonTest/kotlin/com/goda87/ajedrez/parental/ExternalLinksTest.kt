package com.goda87.ajedrez.parental

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class ExternalLinksTest {
    private class AnsweringGate(val answer: Boolean) : ParentalGate {
        val asked = mutableListOf<UnlockReason>()

        override suspend fun requestUnlock(reason: UnlockReason): Boolean {
            asked += reason
            return answer
        }

        override suspend fun changePin(): Boolean = answer
    }

    @Test
    fun aLinkOpensOnlyAfterThePin() = runTest {
        val opened = mutableListOf<String>()
        val refused = AnsweringGate(answer = false)
        assertFalse(refused.openExternalLink("https://example.org", opened::add))
        assertEquals(emptyList(), opened)
        assertEquals(listOf(UnlockReason.EXTERNAL_LINK), refused.asked)

        assertTrue(AnsweringGate(answer = true).openExternalLink("https://example.org", opened::add))
        assertEquals(listOf("https://example.org"), opened)
    }
}
