package io.github.chi20253032.bingo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.chi20253032.bingo.app
import io.github.chi20253032.bingo.core.Pattern
import io.github.chi20253032.bingo.core.Rules
import io.github.chi20253032.bingo.data.PastGame
import io.github.chi20253032.bingo.label
import io.github.chi20253032.bingo.tr
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun PatternPreview(p: Pattern) {
    val on = p.preview
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        for (r in 0 until 5) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            for (c in 0 until 5) {
                val hit = r * 5 + c in on
                Box(Modifier.size(8.dp).clip(if (hit) CircleShape else RoundedCornerShape(3.dp)).background(LocalContentColor.current.copy(alpha = if (hit) 1f else .2f)))
            }
        }
    }
}

/** Rules and prizes. [onApply] gets the chosen values; the caller decides whether that starts a new game. */
@Composable
fun RulesSheet(rules: Rules, prizes: List<String>, onApply: (Rules, List<String>) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        RulesForm(rules, prizes, onApply)
    }
}

@Composable
fun RulesForm(rules: Rules, prizes: List<String>, onApply: (Rules, List<String>) -> Unit) {
    var draft by remember { mutableStateOf(rules) }
    var text by remember { mutableStateOf(prizes.joinToString("\n")) }
    val cs = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 24.dp).navigationBarsPadding().verticalScroll(rememberScrollState())) {
        Text(tr("ルールと景品", "Rules and prizes"), style = MaterialTheme.typography.headlineSmallEmphasized)
        SectionTitle(tr("そろえる形", "Pattern to complete"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Pattern.entries.forEach { p ->
                val sel = p == draft.pattern
                Surface(
                    onClick = { draft = draft.copy(pattern = p) },
                    modifier = Modifier.width(96.dp).semantics { selected = sel; role = Role.RadioButton },
                    shape = RoundedCornerShape(if (sel) 28.dp else 16.dp),
                    color = if (sel) cs.primary else cs.surfaceBright, contentColor = if (sel) cs.onPrimary else cs.onSurface,
                ) {
                    Column(Modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PatternPreview(p); Text(p.label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
        SectionTitle(tr("1人のカード枚数", "Cards per player"))
        ConnectedChoice((1..Rules.MAX_CARDS).map { Triple(it, tr("${it}枚", "$it"), null) }, draft.cards) { draft = draft.copy(cards = it) }
        SectionTitle(tr("使う数字", "Numbers used"))
        ConnectedChoice(Rules.MAXES.reversed().map { Triple(it, "1–$it", null) }, draft.max) { draft = draft.copy(max = it) }
        SectionTitle(tr("景品", "Prizes"))
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 3, maxLines = 8,
            label = { Text(tr("1行に1つ、ビンゴした順", "One per line, in winning order")) },
            supportingText = { Text(tr("同じ数字で同時にビンゴした場合は、先に参加した人が上の順位になります。", "If several players win on the same number, whoever joined first ranks higher.")) })
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { onApply(draft, text.lines().map { it.trim().take(40) }.filter { it.isNotEmpty() }.take(30)) },
            modifier = Modifier.fillMaxWidth().height(ButtonDefaults.MediumContainerHeight), shapes = ButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight),
        ) { Text(tr("この内容にする", "Apply"), style = MaterialTheme.typography.titleMedium) }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
fun HistorySheet(onDismiss: () -> Unit) {
    val app = LocalContext.current.app
    val scope = rememberCoroutineScope()
    val games by app.store.history.collectAsState(initial = emptyList())
    var confirm by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) { HistoryContent(games) { confirm = true } }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(tr("記録を消しますか?", "Clear history?")) },
        text = { Text(tr("過去のゲームの記録をすべて消します。元に戻せません。", "This removes every saved game and cannot be undone.")) },
        confirmButton = { TextButton(onClick = { confirm = false; scope.launch { app.store.clearHistory() } }) { Text(tr("消す", "Clear")) } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text(tr("キャンセル", "Cancel")) } },
    )
}

@Composable
fun HistoryContent(games: List<PastGame>, onClear: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val firsts = games.mapNotNull { g -> g.winners.minOfOrNull { it.at } }
    val top = games.flatMap { it.drawn }.groupingBy { it }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key }).take(5).map { it.key }
    Column(Modifier.padding(horizontal = 24.dp).navigationBarsPadding().verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("過去のゲーム", "Past games"), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmallEmphasized)
            TextButton(onClick = onClear, enabled = games.isNotEmpty()) { Text(tr("記録を消す", "Clear history")) }
        }
        Row(Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                games.size.toString() to tr("ゲーム", "games"),
                (if (firsts.isEmpty()) "–" else "%.1f".format(firsts.average())) to tr("最初のビンゴ(平均)", "avg. first bingo"),
                (top.joinToString(" ").ifEmpty { "–" }) to tr("よく出る数字", "most drawn"),
            ).forEach { (a, b) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(cs.primaryContainer).padding(12.dp)) {
                    Text(a, style = MaterialTheme.typography.titleMediumEmphasized, color = cs.onPrimaryContainer)
                    Text(b, style = MaterialTheme.typography.labelMedium, color = cs.onPrimaryContainer)
                }
            }
        }
        val df = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
        Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
            if (games.isEmpty()) SegmentedListItem(onClick = {}, shapes = ListItemDefaults.segmentedShapes(0, 1)) { Text(tr("リセットしたゲームがここに残ります", "Finished games appear here"), color = cs.onSurfaceVariant) }
            val shown = games.take(50)
            shown.forEachIndexed { i, g ->
                SegmentedListItem(
                    onClick = {}, shapes = ListItemDefaults.segmentedShapes(i, shown.size),
                    leadingContent = { Icon(if (g.online) Icons.Rounded.Cast else Icons.Rounded.Casino, null) },
                    supportingContent = {
                        val w = g.winners.take(3).joinToString { it.name + (it.prize?.let { p -> " 🎁$p" } ?: "") }
                        Text(tr("${g.drawn.size}個抽選", "${g.drawn.size} drawn") + if (w.isEmpty()) "" else " ・ $w")
                    },
                ) { Text("${df.format(Date(g.at))} ・ ${g.rules.pattern.label}") }
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}
