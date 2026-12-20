package io.github.chi20253032.bingo

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.chi20253032.bingo.core.Bingo
import io.github.chi20253032.bingo.data.Settings
import io.github.chi20253032.bingo.data.Winner
import io.github.chi20253032.bingo.game.HostUi
import io.github.chi20253032.bingo.game.HostViewModel
import io.github.chi20253032.bingo.game.PlayUi
import io.github.chi20253032.bingo.game.PlayViewModel
import io.github.chi20253032.bingo.net.NetState
import io.github.chi20253032.bingo.ui.screens.HomeScreen
import io.github.chi20253032.bingo.ui.screens.HostScreen
import io.github.chi20253032.bingo.ui.screens.PlayScreen
import io.github.chi20253032.bingo.ui.theme.BingoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.random.Random

/**
 * Renders every main screen at phone / phone-landscape / tablet / TV sizes and saves PNGs to
 * app/build/outputs/roborazzi. Also fails if any screen throws while composing at that size.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
abstract class ScreenshotBase(private val device: String, private val tv: Boolean) {
    @get:Rule val rule = createComposeRule()
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val settings = Settings(useWallpaperColor = false, animation = false, sfx = false, voice = false)

    private fun shot(name: String, content: @Composable () -> Unit) {
        rule.setContent { BingoTheme(settings) { content() } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/${device}_$name.png")
    }

    private val drawn = listOf(7, 22, 35, 48, 63, 12, 29, 41, 55, 70, 3, 18)

    @Test fun home() = shot("home") { HomeScreen(tv, {}, {}, {}) }

    @Test fun host() {
        val vm = HostViewModel(app)
        rule.setContent { BingoTheme(settings) { HostScreen(vm, false, tv, settings, {}, {}, {}, { _, _ -> }) } }
        rule.waitForIdle()
        vm.setUiForTest(HostUi(online = true, loaded = true, code = "K7P2QX", drawn = drawn, display = 70, net = NetState.ONLINE, players = 3,
            winners = listOf(Winner("さくら", reach = 1, bingo = 1, at = 11), Winner("たろう", reach = 2))))
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/${device}_host.png")
    }

    @Test fun play() {
        val vm = PlayViewModel(app)
        val card = Bingo.newCard(Random(4))
        val d = drawn + card.filter { it != 0 }.take(4)
        vm.setUiForTest(PlayUi(code = "K7P2QX", name = "さくら", joined = true, card = card, drawn = d,
            eval = Bingo.evaluate(card, d.toSet()), net = NetState.ONLINE))
        shot("play") { PlayScreen(vm, {}, {}, {}, { _, _ -> }) }
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi") class PhoneTest : ScreenshotBase("phone", false)
@Config(qualifiers = "w891dp-h411dp-land-xxhdpi") class PhoneLandTest : ScreenshotBase("phoneLand", false)
@Config(qualifiers = "w1280dp-h800dp-land-mdpi") class TabletTest : ScreenshotBase("tablet", false)
@Config(qualifiers = "w960dp-h540dp-land-television-xhdpi") class TvTest : ScreenshotBase("tv", true)
