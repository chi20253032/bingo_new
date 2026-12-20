package io.github.chi20253032.bingo.ui.screens

import android.content.Intent
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.chi20253032.bingo.app
import io.github.chi20253032.bingo.audio.BUILTIN_TRACKS
import io.github.chi20253032.bingo.data.Settings
import io.github.chi20253032.bingo.data.ThemeMode
import io.github.chi20253032.bingo.data.ThemeStyle
import io.github.chi20253032.bingo.data.UserTrack
import io.github.chi20253032.bingo.ui.theme.SEED_PRESETS
import io.github.chi20253032.bingo.ui.theme.supportsWallpaperColor
import kotlinx.coroutines.launch

/** Connected button group (M3E) for a single choice. */
@Composable
fun <T> ConnectedChoice(options: List<Triple<T, String, ImageVector>>, selected: T, onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { i, (value, label, icon) ->
            ToggleButton(
                checked = value == selected,
                onCheckedChange = { onSelect(value) },
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
                shapes = when (i) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                },
            ) {
                Icon(if (value == selected) Icons.Rounded.Check else icon, null, Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) =
    Text(text, style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))

@Composable
fun ThemeSheet(settings: Settings, onDismiss: () -> Unit) {
    val app = LocalContext.current.app
    val scope = rememberCoroutineScope()
    fun set(f: (Settings) -> Settings) = scope.launch { app.store.update(f) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp).navigationBarsPadding().verticalScroll(rememberScrollState())) {
            Text("テーマ", style = MaterialTheme.typography.headlineSmallEmphasized)
            if (supportsWallpaperColor) {
                Spacer(Modifier.height(16.dp))
                SegmentedListItem(
                    onClick = { set { it.copy(useWallpaperColor = !it.useWallpaperColor) } },
                    shapes = ListItemDefaults.segmentedShapes(0, 1),
                    leadingContent = { Icon(Icons.Rounded.Wallpaper, null) },
                    supportingContent = { Text("Material You:壁紙から色を作る") },
                    trailingContent = { Switch(settings.useWallpaperColor, null) },
                ) { Text("壁紙の色を使う") }
            }
            if (!settings.useWallpaperColor || !supportsWallpaperColor) {
                SectionTitle("カラー")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SEED_PRESETS.forEach { seed ->
                        val sel = seed == settings.seed
                        val shape = if (sel) MaterialShapes.Cookie9Sided.toShape() else MaterialShapes.Circle.toShape()
                        Box(
                            Modifier.size(56.dp).clip(shape).background(Color(seed))
                                .clickable(role = Role.RadioButton) { set { it.copy(seed = seed) } }
                                .semantics { contentDescription = "色 ${"%06X".format(seed and 0xFFFFFF)}" },
                            contentAlignment = Alignment.Center,
                        ) { if (sel) Icon(Icons.Rounded.Check, null, tint = Color.White) }
                    }
                }
                SectionTitle("スタイル")
                ConnectedChoice(
                    listOf(Triple(ThemeStyle.TONAL, "標準", Icons.Rounded.Contrast), Triple(ThemeStyle.VIBRANT, "ビビッド", Icons.Rounded.Bolt),
                        Triple(ThemeStyle.EXPRESSIVE, "Expressive", Icons.Rounded.AutoAwesome)),
                    settings.style,
                ) { v -> set { it.copy(style = v) } }
            }
            SectionTitle("モード")
            ConnectedChoice(
                listOf(Triple(ThemeMode.SYSTEM, "自動", Icons.Rounded.BrightnessAuto), Triple(ThemeMode.LIGHT, "ライト", Icons.Rounded.LightMode),
                    Triple(ThemeMode.DARK, "ダーク", Icons.Rounded.DarkMode)),
                settings.mode,
            ) { v -> set { it.copy(mode = v) } }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
fun BgmSheet(settings: Settings, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val scope = rememberCoroutineScope()
    val now by app.audio.now.collectAsState()
    val tracks by app.store.tracks.collectAsState(initial = emptyList())
    var vol by remember(settings.bgmVolume) { mutableFloatStateOf(settings.bgmVolume) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val added = uris.map { uri ->
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }?.substringBeforeLast('.') ?: "マイファイル"
            UserTrack(uri.toString(), name)
        }
        val all = (tracks + added).distinctBy { it.uri }
        scope.launch { app.store.saveTracks(all) }
        app.audio.playUser(added.last())
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = 24.dp).navigationBarsPadding().verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("BGM", style = MaterialTheme.typography.headlineSmallEmphasized)
                    val title = BUILTIN_TRACKS.firstOrNull { it.id == now.id }?.name ?: tracks.firstOrNull { it.uri == now.id }?.name ?: ""
                    Text(if (now.playing) "再生中:$title" else "停止中", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilledIconButton(
                    onClick = { app.audio.toggle(tracks) },
                    modifier = Modifier.size(IconButtonDefaults.mediumContainerSize()),
                    shapes = IconButtonDefaults.shapes(),
                ) { Icon(if (now.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (now.playing) "停止" else "再生") }
            }
            Spacer(Modifier.height(16.dp))
            val count = BUILTIN_TRACKS.size + tracks.size
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                BUILTIN_TRACKS.forEachIndexed { i, t ->
                    SegmentedListItem(
                        selected = now.id == t.id,
                        onClick = { app.audio.playBuiltin(t.id) },
                        shapes = ListItemDefaults.segmentedShapes(i, count),
                        leadingContent = { Icon(when (t.id) { "chill" -> Icons.Rounded.LocalCafe; "game" -> Icons.Rounded.SportsEsports; else -> Icons.Rounded.Celebration }, null) },
                        supportingContent = { Text(t.desc) },
                    ) { Text(t.name) }
                }
                tracks.forEachIndexed { j, t ->
                    SegmentedListItem(
                        selected = now.id == t.uri,
                        onClick = { app.audio.playUser(t) },
                        shapes = ListItemDefaults.segmentedShapes(BUILTIN_TRACKS.size + j, count),
                        leadingContent = { Icon(Icons.Rounded.AudioFile, null) },
                        supportingContent = { Text("マイファイル") },
                        trailingContent = {
                            IconButton(onClick = {
                                if (now.id == t.uri) app.audio.stop()
                                scope.launch { app.store.saveTracks(tracks - t) }
                            }) { Icon(Icons.Rounded.Delete, "削除") }
                        },
                    ) { Text(t.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
            Spacer(Modifier.height(16.dp))
            FilledTonalButton(onClick = { picker.launch(arrayOf("audio/*")) }) {
                Icon(Icons.Rounded.UploadFile, null); Spacer(Modifier.size(8.dp)); Text("音楽ファイルを追加")
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Rounded.VolumeDown, null)
                Slider(
                    value = vol, onValueChange = { vol = it; app.audio.setVolume(it) },
                    onValueChangeFinished = { scope.launch { app.store.update { s -> s.copy(bgmVolume = vol) } } },
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp).semantics { contentDescription = "音量" },
                )
                Icon(Icons.AutoMirrored.Rounded.VolumeUp, null)
            }
            Spacer(Modifier.height(8.dp))
            SettingSwitches(
                listOf(
                    SwitchRow("抽選中は音量を下げる", "ドラムロールを聞きやすく", settings.bgmDuck) { v -> scope.launch { app.store.update { it.copy(bgmDuck = v) } } },
                    SwitchRow("ループ再生", null, settings.bgmLoop) { v -> scope.launch { app.store.update { it.copy(bgmLoop = v) } } },
                ),
            )
            Spacer(Modifier.height(32.dp))
        }
    }
}

data class SwitchRow(val title: String, val subtitle: String?, val checked: Boolean, val icon: ImageVector? = null, val onChange: (Boolean) -> Unit)

/** Segmented list of switches (Android 16 settings style). */
@Composable
fun SettingSwitches(rows: List<SwitchRow>, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        rows.forEachIndexed { i, r ->
            SegmentedListItem(
                onClick = { r.onChange(!r.checked) },
                shapes = ListItemDefaults.segmentedShapes(i, rows.size),
                leadingContent = r.icon?.let { { Icon(it, null) } },
                supportingContent = r.subtitle?.let { { Text(it) } },
                trailingContent = { Switch(r.checked, null) },
            ) { Text(r.title) }
        }
    }
}

@Suppress("unused") private fun Modifier.outline(c: Color) = border(1.dp, c)
