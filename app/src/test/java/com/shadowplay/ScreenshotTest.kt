package com.shadowplay

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import com.shadowplay.audio.AudioManager
import com.shadowplay.core.LevelParser
import com.shadowplay.core.PuzzleAction
import com.shadowplay.core.PuzzleConfig
import com.shadowplay.core.Solver
import com.shadowplay.data.Profile
import com.shadowplay.data.SaveManager
import com.shadowplay.engine.Game
import com.shadowplay.engine.GameView
import com.shadowplay.engine.Screen
import com.shadowplay.game.CompleteOverlay
import com.shadowplay.game.GameScreen
import com.shadowplay.screens.AchievementsScreen
import com.shadowplay.screens.CharactersScreen
import com.shadowplay.screens.CollectionScreen
import com.shadowplay.screens.DailyScreen
import com.shadowplay.screens.EventsScreen
import com.shadowplay.screens.HomeScreen
import com.shadowplay.screens.HowToPlayScreen
import com.shadowplay.screens.IntroScreen
import com.shadowplay.screens.LevelSelectScreen
import com.shadowplay.screens.OrbsScreen
import com.shadowplay.screens.SettingsScreen
import com.shadowplay.screens.ShopScreen
import com.shadowplay.screens.SplashScreen
import com.shadowplay.screens.WorldMapScreen
import com.shadowplay.ui.Theme
import com.shadowplay.ui.TouchEvent
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Renders every screen with the real drawing code (Robolectric native graphics) to PNGs in
 * docs/screenshots, and plays Level 1 end-to-end through simulated touches.
 * Run with: ./gradlew testDebugUnitTest -Pscreenshots
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScreenshotTest {
    private val pxW = 1560
    private val pxH = 720
    private lateinit var view: GameView
    private val out = File(System.getProperty("screenshots.dir") ?: "build/screenshots").apply { mkdirs() }

    private fun boot(first: Screen, profile: Profile = Profile()) {
        val ctx = RuntimeEnvironment.getApplication()
        Theme.init(ctx.assets)
        Game.appContext = ctx
        Game.saves = SaveManager(ctx)
        Game.profile = profile
        Game.audio = AudioManager(ctx)
        Game.levels = LevelParser.parseAll(ctx.assets.open("levels.txt").bufferedReader().readText())
        view = GameView(ctx, first)
        Game.view = view
        view.measure(View.MeasureSpec.makeMeasureSpec(pxW, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(pxH, View.MeasureSpec.EXACTLY))
        view.layout(0, 0, pxW, pxH)
    }

    private fun run(seconds: Float) {
        var t = 0f
        while (t < seconds) { view.tick(1f / 30f); t += 1f / 30f }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun go(s: Screen, settle: Float = 1.2f) { Game.go(s); run(settle) }

    private fun shot(name: String) {
        val bmp = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
        view.render(Canvas(bmp))
        FileOutputStream(File(out, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun touch(action: Int, x: Float, y: Float) = view.current().touch(TouchEvent(action, x, y))

    private fun progressed(): Profile = Profile().apply {
        for (i in 0 until 6) progress(Game.levels.getOrNull(i)?.id ?: "W1_L0${i + 1}").apply { completed = true; bestStars = if (i % 2 == 0) 3 else 2; bestTime = 30f; bestMoves = 4 }
        coins = 24580; gems = 320; lastLevel = 6; introSeen = true; bridgesFormed = 18
    }

    @Test
    fun menusAndPages() {
        boot(SplashScreen())
        run(0.9f); shot("01_splash")
        go(IntroScreen()); run(1.5f); shot("02_intro")
        Game.profile = progressed()
        go(HomeScreen()); shot("03_home")
        go(WorldMapScreen()); shot("04_worlds")
        go(LevelSelectScreen()); shot("05_level_select")
        go(HowToPlayScreen()); shot("10_how_to_play")
        go(CharactersScreen()); shot("11_characters")
        go(OrbsScreen()); shot("12_orbs")
        go(CollectionScreen()); shot("13_collection")
        go(DailyScreen()); shot("14_daily")
        go(EventsScreen()); shot("15_events")
        go(AchievementsScreen()); shot("16_achievements")
        go(ShopScreen()); shot("17_shop")
        go(SettingsScreen()); shot("18_settings")
    }

    @Test
    fun playLevelOneEndToEnd() {
        boot(SplashScreen(), Profile().apply { introSeen = true })
        go(GameScreen(0), 3.2f)
        val gs = view.current() as GameScreen
        shot("06_game_level1_start")
        val lv = gs.level
        val plan = Solver(lv).solve(PuzzleConfig.initial(lv), lv.spawn)!!
        val step = plan.steps.first().action as PuzzleAction.MoveLight
        val b = gs.boardForTest
        val (lx, ly) = gs.lightForTest
        val sx = b.sx(lx, ly); val sy = b.sy(lx, ly, lv.lightHeight)
        val tx = b.sx(step.qx / 4f, step.qy / 4f); val ty = b.sy(step.qx / 4f, step.qy / 4f, lv.lightHeight)
        touch(MotionEvent.ACTION_DOWN, sx, sy)
        for (i in 1..10) { touch(MotionEvent.ACTION_MOVE, sx + (tx - sx) * i / 10f, sy + (ty - sy) * i / 10f); run(0.05f) }
        shot("07_game_dragging_light")
        touch(MotionEvent.ACTION_UP, tx, ty)
        run(0.8f)
        shot("08_game_bridge_formed")
        assertTrue("bridge must connect spawn to goal", gs.s.field.component(lv.goal) == gs.s.field.component(gs.s.player))
        // tap the goal tile and walk there
        val gx = b.sx(lv.goal.x + 0.5f, lv.goal.y + 0.5f); val gy = b.sy(lv.goal.x + 0.5f, lv.goal.y + 0.5f)
        touch(MotionEvent.ACTION_DOWN, gx, gy); touch(MotionEvent.ACTION_UP, gx, gy)
        run(1.0f)
        shot("08b_game_walking")
        run(6f)
        assertTrue("level complete overlay shown", gs.overlays.any { it is CompleteOverlay })
        assertTrue("progress saved", Game.profile.levels[lv.id]?.completed == true)
        shot("09_level_complete")
        // pause screen on a later level
        go(GameScreen(3), 3.2f)
        (view.current() as GameScreen).openPause(); run(0.6f)
        shot("19_pause")
        for (i in listOf(6, 10, 15, 19)) { go(GameScreen(i), 3.2f); shot("2${i}_level${i + 1}") }
    }
}
