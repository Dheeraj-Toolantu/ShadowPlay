package com.shadowplay

import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import com.shadowplay.audio.AudioManager
import com.shadowplay.core.LevelParser
import com.shadowplay.data.SaveManager
import com.shadowplay.engine.Game
import com.shadowplay.engine.GameView
import com.shadowplay.screens.SplashScreen
import com.shadowplay.ui.Theme

class MainActivity : Activity() {
    private lateinit var view: GameView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Theme.init(assets)
        Game.appContext = this
        if (Game.levels.isEmpty()) {
            Game.saves = SaveManager(this)
            Game.profile = Game.saves.load()
            Game.audio = AudioManager(applicationContext)
            Game.applySettings()
            Game.levels = LevelParser.parseAll(assets.open("levels.txt").bufferedReader().use { it.readText() })
        }
        view = GameView(this, SplashScreen())
        Game.view = view
        setContentView(view)
        hideSystemUi()
    }

    private fun hideSystemUi() {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.let {
                it.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    override fun onPause() {
        super.onPause()
        view.pause()
        Game.audio.pause()
        Game.save()
    }

    override fun onResume() {
        super.onResume()
        Game.audio.resume()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        view.back()
    }
}
