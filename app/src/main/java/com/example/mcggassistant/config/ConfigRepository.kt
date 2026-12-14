package com.example.mcggassistant.config

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ConfigRepository(context: Context) {
    private val preferences =
        context.applicationContext.getSharedPreferences("assistant_config", Context.MODE_PRIVATE)
    private val mutableConfig = MutableStateFlow(readConfig())
    val config: StateFlow<AssistantConfig> = mutableConfig.asStateFlow()

    fun update(transform: (AssistantConfig) -> AssistantConfig) {
        val updated = transform(mutableConfig.value)
        mutableConfig.value = updated
        preferences.edit()
            .putString("selectedHero", updated.selectedHero)
            .putString("lineupName", updated.lineupName)
            .putInt("level", updated.level)
            .putString("saleMode", updated.saleMode.name)
            .putInt("minimumGold", updated.minimumGold)
            .putLong("actionDelayMs", updated.actionDelayMs)
            .putInt("boardX", updated.boardPoint.x)
            .putInt("boardY", updated.boardPoint.y)
            .putInt("shopX", updated.shopPoint.x)
            .putInt("shopY", updated.shopPoint.y)
            .putInt("deployX", updated.deployPoint.x)
            .putInt("deployY", updated.deployPoint.y)
            .putInt("sellX", updated.sellPoint.x)
            .putInt("sellY", updated.sellPoint.y)
            .putInt("problemHeroX", updated.problemHeroPoint.x)
            .putInt("problemHeroY", updated.problemHeroPoint.y)
            .apply()
    }

    fun saveLineup(): Boolean {
        val current = mutableConfig.value
        if (current.lineupName.isBlank()) return false
        preferences.edit().putString("lineup.${current.lineupName}", current.selectedHero).apply()
        return true
    }

    fun loadLineup(name: String): Boolean {
        if (name.isBlank()) return false
        val hero = preferences.getString("lineup.$name", null) ?: return false
        update { it.copy(lineupName = name, selectedHero = hero) }
        return true
    }

    private fun readConfig() = AssistantConfig(
        selectedHero = preferences.getString("selectedHero", "").orEmpty(),
        lineupName = preferences.getString("lineupName", "Default").orEmpty(),
        level = preferences.getInt("level", 1).coerceIn(1, 10),
        saleMode = runCatching {
            SaleMode.valueOf(preferences.getString("saleMode", SaleMode.ARENA_AND_BENCH.name).orEmpty())
        }.getOrDefault(SaleMode.ARENA_AND_BENCH),
        minimumGold = preferences.getInt("minimumGold", 10).coerceIn(0, 100),
        actionDelayMs = preferences.getLong("actionDelayMs", 1_000).coerceIn(250, 10_000),
        boardPoint = ScreenPoint(preferences.getInt("boardX", 540), preferences.getInt("boardY", 900)),
        shopPoint = ScreenPoint(preferences.getInt("shopX", 540), preferences.getInt("shopY", 1_600)),
        deployPoint = ScreenPoint(preferences.getInt("deployX", 540), preferences.getInt("deployY", 900)),
        sellPoint = ScreenPoint(preferences.getInt("sellX", 100), preferences.getInt("sellY", 1_500)),
        problemHeroPoint = ScreenPoint(
            preferences.getInt("problemHeroX", 540),
            preferences.getInt("problemHeroY", 900),
        ),
    )
}
