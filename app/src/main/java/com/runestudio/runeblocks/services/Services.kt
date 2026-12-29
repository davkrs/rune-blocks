package com.runestudio.runeblocks.services

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject

data class SaveData(
    var bestScore: Int = 0,
    var soundEnabled: Boolean = true,
    var vibrationEnabled: Boolean = true,
    var hasActiveGame: Boolean = false,
    var currentScore: Int = 0,
    var comboStreak: Int = 0,
    var movesSinceClear: Int = 0,
    var usedSecondChance: Boolean = false,
    var grid: IntArray = IntArray(64),
    var trayPieceIds: IntArray = IntArray(3),
    var trayColorIndices: IntArray = IntArray(3),
    var trayPlaced: BooleanArray = BooleanArray(3)
)

interface SaveService {
    fun load(): SaveData
    fun save(data: SaveData)
}

class PrefsSaveService(context: Context) : SaveService {
    private val prefs = context.getSharedPreferences("rune_blocks_prefs", Context.MODE_PRIVATE)

    override fun load(): SaveData {
        val raw = prefs.getString("save_json", null) ?: return SaveData()
        return try {
            val obj = JSONObject(raw)
            val data = SaveData(
                bestScore = obj.optInt("bestScore", 0),
                soundEnabled = obj.optBoolean("soundEnabled", true),
                vibrationEnabled = obj.optBoolean("vibrationEnabled", true),
                hasActiveGame = obj.optBoolean("hasActiveGame", false),
                currentScore = obj.optInt("currentScore", 0),
                comboStreak = obj.optInt("comboStreak", 0),
                movesSinceClear = obj.optInt("movesSinceClear", 0),
                usedSecondChance = obj.optBoolean("usedSecondChance", false)
            )
            obj.optJSONArray("grid")?.let { arr ->
                if (arr.length() == 64) {
                    data.grid = IntArray(64) { arr.optInt(it, 0) }
                }
            }
            obj.optJSONArray("trayPieceIds")?.let { arr ->
                if (arr.length() == 3) data.trayPieceIds = IntArray(3) { arr.optInt(it, 0) }
            }
            obj.optJSONArray("trayColorIndices")?.let { arr ->
                if (arr.length() == 3) data.trayColorIndices = IntArray(3) { arr.optInt(it, 1) }
            }
            obj.optJSONArray("trayPlaced")?.let { arr ->
                if (arr.length() == 3) data.trayPlaced = BooleanArray(3) { arr.optBoolean(it, false) }
            }
            data
        } catch (e: Exception) {
            SaveData()
        }
    }

    override fun save(data: SaveData) {
        try {
            val obj = JSONObject().apply {
                put("bestScore", data.bestScore)
                put("soundEnabled", data.soundEnabled)
                put("vibrationEnabled", data.vibrationEnabled)
                put("hasActiveGame", data.hasActiveGame)
                put("currentScore", data.currentScore)
                put("comboStreak", data.comboStreak)
                put("movesSinceClear", data.movesSinceClear)
                put("usedSecondChance", data.usedSecondChance)
                put("grid", JSONArray().apply { data.grid.forEach { put(it) } })
                put("trayPieceIds", JSONArray().apply { data.trayPieceIds.forEach { put(it) } })
                put("trayColorIndices", JSONArray().apply { data.trayColorIndices.forEach { put(it) } })
                put("trayPlaced", JSONArray().apply { data.trayPlaced.forEach { put(it) } })
            }
            prefs.edit().putString("save_json", obj.toString()).apply()
        } catch (_: Exception) {
        }
    }
}

interface AdsService {
    val isRewardedAvailable: Boolean
    fun initialize()
    fun showRewarded(onRewarded: () -> Unit)
    fun showInterstitialIfReady()
}

/**
 * Заглушка для чистого релиза без рекламы.
 * Позже сюда подключается адаптер Яндекс Mobile Ads (РСЯ) или myTarget.
 */
class MockAdsService(override val isRewardedAvailable: Boolean = true) : AdsService {
    override fun initialize() {
        Log.d("RuneBlocks", "[MockAds] Initialized")
    }

    override fun showRewarded(onRewarded: () -> Unit) {
        onRewarded()
    }

    override fun showInterstitialIfReady() {
        // Нет рекламы на MVP
    }
}

interface RuStoreService {
    fun initialize()
    fun checkForUpdate()
    fun requestReview()
}

/**
 * Заглушка под RuStore AppUpdate / Review SDK.
 */
class MockRuStoreService : RuStoreService {
    override fun initialize() {
        Log.d("RuneBlocks", "[MockRuStore] Initialized")
    }

    override fun checkForUpdate() {}
    override fun requestReview() {}
}

class VibrationService(private val context: Context) {
    var enabled: Boolean = true

    fun lightTap() = vibrate(16L)
    fun mediumImpact() = vibrate(38L)

    @Suppress("DEPRECATION")
    private fun vibrate(ms: Long) {
        if (!enabled) return
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                mgr?.defaultVibrator
            } else {
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                vibrator.vibrate(ms)
            }
        } catch (_: Exception) {
        }
    }
}
