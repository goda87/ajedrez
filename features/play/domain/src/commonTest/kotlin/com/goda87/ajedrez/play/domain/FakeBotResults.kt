package com.goda87.ajedrez.play.domain

import kotlinx.coroutines.flow.MutableStateFlow

class FakeBotResults : BotResultsRepository {
    override val records = MutableStateFlow(emptyMap<String, BotRecord>())

    override suspend fun record(botId: String, outcome: BotOutcome, replacing: BotOutcome?) {
        val before = records.value[botId] ?: BotRecord()
        records.value += botId to (replacing?.let { before - it } ?: before) + outcome
    }
}
