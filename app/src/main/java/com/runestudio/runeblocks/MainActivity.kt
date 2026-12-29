package com.runestudio.runeblocks

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import com.runestudio.runeblocks.services.MockAdsService
import com.runestudio.runeblocks.services.MockRuStoreService
import com.runestudio.runeblocks.services.PrefsSaveService
import com.runestudio.runeblocks.services.RetroSoundEngine
import com.runestudio.runeblocks.services.VibrationService

class MainActivity : Activity() {
    private lateinit var gameView: GameView
    private lateinit var soundEngine: RetroSoundEngine

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        val saveService = PrefsSaveService(applicationContext)
        val adsService = MockAdsService(isRewardedAvailable = true)
        val ruStoreService = MockRuStoreService()
        val vibrationService = VibrationService(applicationContext)
        soundEngine = RetroSoundEngine()

        adsService.initialize()
        ruStoreService.initialize()
        ruStoreService.checkForUpdate()

        gameView = GameView(
            context = this,
            saveService = saveService,
            adsService = adsService,
            ruStoreService = ruStoreService,
            sound = soundEngine,
            vibration = vibrationService
        )
        setContentView(gameView)
    }

    override fun onPause() {
        super.onPause()
        gameView.saveProgress()
    }

    override fun onDestroy() {
        super.onDestroy()
        soundEngine.shutdown()
    }
}
