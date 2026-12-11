package com.goda87.ajedrez.credits.presentation

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import com.goda87.ajedrez.designsystem.theme.AppTheme
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class CreditsUiTest {
    @Test
    fun tappingACreditOpensItsLicense() = runComposeUiTest {
        val opened = mutableListOf<License>()
        setContent { AppTheme { CreditsScreen(onLicenseClick = { opened += it }) } }
        onNodeWithTag("app_license").performClick()
        onNode(hasScrollAction()).performScrollToNode(hasTestTag("credit_Metro"))
        onNodeWithTag("credit_Metro").performClick()
        assertEquals(listOf(License.GPL_3_0, License.APACHE_2_0), opened)
    }

    @Test
    fun tappingTheSourceCodeAsksToOpenIt() = runComposeUiTest {
        var asked = 0
        setContent { AppTheme { CreditsScreen(onSourceClick = { asked++ }) } }
        onNodeWithTag("source_code").performClick()
        assertEquals(1, asked)
    }

    @Test
    fun licenseTextIsShown() = runComposeUiTest {
        setContent { AppTheme { LicenseTextScreen(License.APACHE_2_0) } }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag("license_text")).fetchSemanticsNodes().isNotEmpty() }
    }

    /** The app must ship the same GPL text the repository is licensed under. */
    @Test
    fun bundledGplMatchesTheRepositoryLicense() {
        val root = generateSequence(File("").absoluteFile) {
            it.parentFile
        }.first { File(it, "settings.gradle.kts").isFile }
        val bundled = File("src/commonMain/composeResources/${License.GPL_3_0.textPath}").readText()
        assertEquals(File(root, "LICENSE").readText(), bundled)
    }

    @Test
    fun everyLicenseHasItsText() {
        License.entries.forEach { license ->
            assertTrue(File("src/commonMain/composeResources/${license.textPath}").isFile, license.name)
        }
    }

    @Test
    fun paragraphsAreReflowed() {
        assertEquals(listOf("one two", "three"), "  one\n  two\n\n\nthree\n".toParagraphs())
    }
}
