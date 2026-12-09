package com.goda87.ajedrez.play.presentation

import com.goda87.ajedrez.play.domain.BotOutcome
import com.goda87.ajedrez.play.domain.BotRecord
import com.goda87.ajedrez.play.domain.BotResultsRepository
import kotlinx.coroutines.flow.MutableStateFlow

class FakeBotResults : BotResultsRepository {
    override val records = MutableStateFlow(emptyMap<String, BotRecord>())

    override suspend fun record(botId: String, outcome: BotOutcome, replacing: BotOutcome?) {
        val before = records.value[botId] ?: BotRecord()
        records.value += botId to (replacing?.let { before - it } ?: before) + outcome
    }
}
