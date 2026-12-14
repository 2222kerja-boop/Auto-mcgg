package com.example.mcggassistant.config

data class ScreenPoint(val x: Int, val y: Int)

data class AssistantConfig(
    val selectedHero: String = "",
    val lineupName: String = "Default",
    val level: Int = 1,
    val saleMode: SaleMode = SaleMode.ARENA_AND_BENCH,
    val minimumGold: Int = 10,
    val actionDelayMs: Long = 1_000,
    val boardPoint: ScreenPoint = ScreenPoint(540, 900),
    val shopPoint: ScreenPoint = ScreenPoint(540, 1_600),
    val deployPoint: ScreenPoint = ScreenPoint(540, 900),
    val sellPoint: ScreenPoint = ScreenPoint(100, 1_500),
    val problemHeroPoint: ScreenPoint = ScreenPoint(540, 900),
)

enum class SaleMode { BENCH_ONLY, ARENA_AND_BENCH }
