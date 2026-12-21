package io.github.chi20253032.bingo

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.chi20253032.bingo.core.Bingo
import io.github.chi20253032.bingo.data.Settings
import io.github.chi20253032.bingo.data.Language
import io.github.chi20253032.bingo.data.PastGame
import io.github.chi20253032.bingo.data.PastWinner
import io.github.chi20253032.bingo.data.ThemeMode
import io.github.chi20253032.bingo.core.Judge
import io.github.chi20253032.bingo.core.Msg
import io.github.chi20253032.bingo.core.Pattern
import io.github.chi20253032.bingo.core.Player
import io.github.chi20253032.bingo.core.Rules
import io.github.chi20253032.bingo.ui.components.LocalLook
import io.github.chi20253032.bingo.ui.screens.HistoryContent
import io.github.chi20253032.bingo.ui.screens.RulesForm
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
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
    @org.junit.Before fun japanese() = Lang.apply(Language.JA)
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val settings = Settings(useWallpaperColor = false, animation = false, sfx = false, voice = false)

    private fun shot(name: String, content: @Composable () -> Unit) {
        rule.setContent { BingoTheme(settings) { content() } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/${device}_$name.png")
    }

    private val drawn = listOf(7, 22, 35, 48, 63, 12, 29, 41, 55, 70, 3, 18)

    @Test fun home() = shot("home") { HomeScreen(tv, {}, {}, {}) }

    private val names = listOf("さくら", "たろう", "はなこ", "けんた")
    private fun players(rules: Rules) = names.mapIndexed { i, n -> Player("p$i", n, i, 0, List(rules.cards) { Bingo.newCard(Random(i * 7 + it), rules.max) }) }

    private fun host(name: String, ui: HostUi) {
        val vm = HostViewModel(app)
        rule.setContent { BingoTheme(settings) { CompositionLocalProvider(LocalLook provides settings) { HostScreen(vm, true, tv, settings, {}, {}, {}, { _, _ -> }) } } }
        rule.waitForIdle()
        vm.setUiForTest(ui); rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/${device}_$name.png")
        vm.stop()
    }

    private fun hostUi(rules: Rules, drawn: List<Int>, prizes: List<String>) = HostUi(online = true, loaded = true, code = "K7P2QX", rules = rules, prizes = prizes, drawn = drawn, display = drawn.last(),
        net = NetState.ONLINE, players = 3, ranking = Judge.standings(players(rules), drawn, rules, prizes), onlinePids = setOf("p0", "p1", "p2"))

    @Test fun host() = host("host", hostUi(Rules(), drawn, emptyList()))

    @Test fun hostRules() {
        val r = Rules(Pattern.CORNERS, 2, 30)
        host("hostRules", hostUi(r, (1..30).shuffled(Random(3)).take(22), listOf("ケーキ", "お菓子の詰め合わせ")))
    }

    private fun playUi(rules: Rules, k: Int): PlayUi {
        val cards = List(rules.cards) { Bingo.newCard(Random(4 + it), rules.max) }
        val d = (1..rules.max).shuffled(Random(9)).take(k)
        return PlayUi(code = "K7P2QX", name = "さくら", joined = true, rules = rules, cards = cards, drawn = d, evals = cards.map { Judge.evaluate(it, d, rules.pattern) }, net = NetState.ONLINE, canReact = true)
    }

    private fun play(name: String, ui: PlayUi, s: Settings = settings) {
        val vm = PlayViewModel(app); vm.setUiForTest(ui)
        rule.setContent { BingoTheme(s) { CompositionLocalProvider(LocalLook provides s) { PlayScreen(vm, {}, {}, {}, { _, _ -> }) } } }
        rule.waitForIdle(); rule.onRoot().captureRoboImage("build/outputs/roborazzi/${device}_$name.png")
    }

    @Test fun play() = play("play", playUi(Rules(), 40))
    @Test fun play4() = play("play4", playUi(Rules(Pattern.X, 4, 50), 28))
    @Test fun playDarkBigMarksEnglish() {
        Lang.apply(Language.EN)
        try { play("playDark", playUi(Rules(Pattern.LINE2), 40).copy(won = Msg.Prize(1, "Cake")), settings.copy(mode = ThemeMode.DARK, bigNumbers = true, marks = true)) } finally { Lang.apply(Language.JA) }
    }
    @Test fun display() {
        val r = Rules(Pattern.HEART)
        play("display", playUi(r, 41).copy(display = true, cards = emptyList(), evals = emptyList(),
            roster = Judge.standings(players(r), (1..75).shuffled(Random(9)).take(41), r, listOf("ケーキ")).map { Msg.Roster.Row(it.name, it.bingo, it.reach, it.at, it.rank, it.prize) }))
    }
    @Test fun rules() = shot("rules") { Surface { RulesForm(Rules(Pattern.HEART, 2, 50), listOf("ケーキ")) { _, _ -> } } }
    @Test fun history() = shot("history") {
        Surface { HistoryContent(listOf(PastGame(1_790_000_000_000, true, Rules(Pattern.FULL), drawn, 4, listOf(PastWinner("さくら", 12, "ケーキ"))), PastGame(1_780_000_000_000, false, Rules(), drawn, 0, emptyList()))) {} }
    }
}

@Config(qualifiers = "w411dp-h891dp-port-xxhdpi") class PhoneTest : ScreenshotBase("phone", false)
@Config(qualifiers = "w891dp-h411dp-land-xxhdpi") class PhoneLandTest : ScreenshotBase("phoneLand", false)
@Config(qualifiers = "w1280dp-h800dp-land-mdpi") class TabletTest : ScreenshotBase("tablet", false)
@Config(qualifiers = "w960dp-h540dp-land-television-xhdpi") class TvTest : ScreenshotBase("tv", true)
