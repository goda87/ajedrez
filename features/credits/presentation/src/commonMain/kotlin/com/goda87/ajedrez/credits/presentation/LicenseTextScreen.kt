package com.goda87.ajedrez.credits.presentation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import com.goda87.ajedrez.credits.presentation.resources.Res
import com.goda87.ajedrez.designsystem.component.AppTopBar
import com.goda87.ajedrez.designsystem.component.LoadingContent
import com.goda87.ajedrez.designsystem.theme.AppTheme

/**
 * The license text, untranslated: only the original English text is legally binding. Split in paragraphs so a
 * lazy list renders only what is on screen (the GPL is ~35 KB).
 */
@Composable
internal fun LicenseTextScreen(license: License, modifier: Modifier = Modifier, onBack: () -> Unit = {}) {
    val paragraphs by produceState<List<String>?>(initialValue = null, license) {
        value = Res.readBytes(license.textPath).decodeToString().toParagraphs()
    }
    Scaffold(
        modifier = modifier,
        topBar = { AppTopBar(title = license.title, onBack = onBack) },
    ) { padding ->
        val loaded = paragraphs
        if (loaded == null) {
            LoadingContent(modifier = Modifier.padding(padding))
        } else {
            SelectionContainer {
                LazyColumn(modifier = Modifier.fillMaxSize().testTag("license_text"), contentPadding = padding) {
                    itemsIndexed(loaded) { _, paragraph ->
                        Text(
                            text = paragraph,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(
                                horizontal = AppTheme.spacing.m,
                                vertical = AppTheme.spacing.xs,
                            ),
                        )
                    }
                }
            }
        }
    }
}

/** Blank lines separate paragraphs; line breaks inside one are reflowed so the text fits narrow screens. */
internal fun String.toParagraphs(): List<String> =
    replace("\r\n", "\n")
        .split(Regex("\n\\s*\n"))
        .map { paragraph -> paragraph.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ") }
        .filter { it.isNotBlank() }
