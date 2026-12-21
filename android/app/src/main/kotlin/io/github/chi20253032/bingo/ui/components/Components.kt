package io.github.chi20253032.bingo.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.style.TextDecoration
import io.github.chi20253032.bingo.data.Settings
import io.github.chi20253032.bingo.tr
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import io.github.chi20253032.bingo.core.Bingo
import kotlin.math.sin
import kotlin.random.Random

/** Settings that change how cards and boards are drawn (size, marks). */
val LocalLook = androidx.compose.runtime.staticCompositionLocalOf { Settings() }

/** Big draw display: number inside a morphing Material shape, on a softer backdrop shape. */
@Composable
fun BingoBall(number: Int?, drawnCount: Int, rolling: Boolean, modifier: Modifier = Modifier, max: Int = 75) {
    val cs = MaterialTheme.colorScheme
    val target = if (rolling) MaterialShapes.Gem else BALL_SHAPES[drawnCount % BALL_SHAPES.size]
    val backdrop = if (rolling) MaterialShapes.SoftBurst else listOf(MaterialShapes.Cookie12Sided, MaterialShapes.Sunny, MaterialShapes.Cookie9Sided)[drawnCount % 3]
    val spin = remember { Animatable(0f) }
    LaunchedEffect(rolling) {
        if (rolling) while (true) spin.animateTo(spin.value + 360f, tween(1400, easing = LinearEasing))
        else spin.animateTo(0f, MaterialTheme_spring)
    }
    val desc = number?.let { "${Bingo.letterOf(it, max)} $it" } ?: "READY"
    Box(modifier.aspectRatio(1f).semantics { contentDescription = desc; if (!rolling) liveRegion = LiveRegionMode.Polite }, contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().clip(rememberMorphingShape(backdrop, spin.value / 4)).background(cs.secondaryContainer))
        androidx.compose.foundation.layout.BoxWithConstraints(
            Modifier.fillMaxSize(0.8f).clip(rememberMorphingShape(target, if (rolling) spin.value else 0f)).background(cs.primary),
            contentAlignment = Alignment.Center,
        ) {
            val density = androidx.compose.ui.platform.LocalDensity.current
            val big = with(density) { (maxWidth * 0.42f).toSp() }
            val small = with(density) { (maxWidth * 0.12f).toSp() }
            if (number == null) {
                Text("READY", color = cs.onPrimary, style = MaterialTheme.typography.displayMediumEmphasized.copy(fontSize = small * 1.6f))
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(Bingo.letterOf(number, max).toString(), color = cs.onPrimary.copy(alpha = .85f), style = MaterialTheme.typography.headlineLargeEmphasized.copy(fontSize = small, lineHeight = small))
                    Text(
                        number.toString(), color = cs.onPrimary, fontWeight = FontWeight.Black,
                        style = MaterialTheme.typography.displayLargeEmphasized.copy(fontSize = big, lineHeight = big),
                    )
                }
            }
        }
    }
}

private val MaterialTheme_spring = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.6f, stiffness = 200f)

/** All numbers in five rows, one per letter. */
@Composable
fun HistoryBoard(drawn: List<Int>, modifier: Modifier = Modifier, cell: Dp = 22.dp, max: Int = 75) {
    val look = LocalLook.current
    val w = max / 5
    val textSize = cell.value * (if (max == 75) .42f else .58f) * (if (look.bigNumbers) 1.2f else 1f)
    val cs = MaterialTheme.colorScheme
    val set = drawn.toHashSet()
    val last = drawn.lastOrNull()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (r in 0 until 5) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(cell + 6.dp).clip(CircleShape).background(cs.primaryContainer), contentAlignment = Alignment.Center) {
                    Text(Bingo.LETTERS[r].toString(), color = cs.onPrimaryContainer, fontWeight = FontWeight.Bold, fontSize = (cell.value * .55f).sp)
                }
                for (c in 1..w) {
                    val n = r * w + c
                    val on = n in set
                    val isLast = n == last
                    val scale by animateFloatAsState(if (isLast) (if (max == 75) 1.18f else 1.06f) else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "s")
                    Box(
                        Modifier.weight(1f).aspectRatio(when (max) { 30 -> 2.4f; 50 -> 1.5f; else -> 1f }).scale(scale)
                            .clip(if (!on) CircleShape else if (max == 75) MaterialShapes.Cookie4Sided.toShape() else RoundedCornerShape(10.dp))
                            .background(when { isLast -> cs.tertiary; on -> cs.primary; else -> cs.surfaceContainer }),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(n.toString(), fontSize = textSize.sp, lineHeight = textSize.sp, textDecoration = if (on && look.marks) TextDecoration.Underline else null, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                            color = when { isLast -> cs.onTertiary; on -> cs.onPrimary; else -> cs.onSurfaceVariant })
                    }
                }
            }
        }
    }
}

/** Participant 5x5 card. */
@Composable
fun CardGrid(card: List<Int>, eval: Bingo.Evaluation?, fresh: Int?, modifier: Modifier = Modifier, goal: List<Int>? = null, compact: Boolean = false, numberSize: Float = if (compact) 15f else 22f) {
    val cs = MaterialTheme.colorScheme
    val look = LocalLook.current
    val gap = if (compact) 3.dp else 6.dp
    val target = goal?.takeIf { it.size < 25 }?.toSet()
    Column(
        modifier.clip(RoundedCornerShape(if (compact) 20.dp else 32.dp)).background(cs.surfaceBright).padding(if (compact) 8.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            Bingo.LETTERS.forEach {
                Text(it.toString(), Modifier.weight(1f).padding(vertical = if (compact) 1.dp else 6.dp), textAlign = TextAlign.Center,
                    color = cs.primary, style = if (compact) MaterialTheme.typography.titleMediumEmphasized else MaterialTheme.typography.headlineMediumEmphasized)
            }
        }
        for (r in 0 until 5) Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            for (c in 0 until 5) {
                val i = r * 5 + c
                val n = card.getOrElse(i) { 0 }
                val open = eval?.open?.getOrNull(i) == true
                val inLine = eval?.lineCells?.contains(i) == true
                val reach = eval?.reachCells?.contains(i) == true
                val free = n == Bingo.FREE
                val shape = when {
                    free -> MaterialShapes.Sunny.toShape()
                    inLine -> MaterialShapes.Cookie9Sided.toShape()
                    open -> CircleShape
                    else -> RoundedCornerShape(if (compact) 10.dp else 16.dp)
                }
                val pop = remember { Animatable(1f) }
                LaunchedEffect(open, fresh) { if (open && n == fresh) { pop.snapTo(.6f); pop.animateTo(1f, MaterialTheme_spring) } }
                val bg = when { free -> cs.tertiary; inLine -> cs.tertiaryContainer; open -> cs.primary; else -> cs.surfaceContainer }
                val fg = when { free -> cs.onTertiary; inLine -> cs.onTertiaryContainer; open -> cs.onPrimary; else -> cs.onSurface }
                Box(
                    Modifier.weight(1f).aspectRatio(1f).graphicsLayer { scaleX = pop.value; scaleY = pop.value }
                        .clip(shape).background(bg)
                        .then(if (reach) Modifier.border(3.dp, cs.tertiary, shape) else Modifier)
                        .clearAndSetSemantics { contentDescription = if (free) "FREE" else "$n" + (if (open) tr(" 開いた", " open") else "") + (if (reach) tr(" リーチ", " one away") else "") },
                    contentAlignment = Alignment.Center,
                ) {
                    val dim = target != null && i !in target && !open
                    val base = numberSize
                    val size = if (free) base * .56f else base * (if (look.bigNumbers) 1.35f else 1f)
                    Text(if (free) "FREE" else n.toString(), color = if (dim) fg.copy(alpha = .4f) else fg, maxLines = 1, softWrap = false,
                        style = MaterialTheme.typography.titleLargeEmphasized.copy(fontSize = size.sp, lineHeight = size.sp, letterSpacing = 0.sp))
                    if (look.marks && open && !free) Text("✓", Modifier.align(Alignment.BottomCenter).padding(bottom = if (compact) 1.dp else 4.dp), color = fg,
                        fontSize = (base * .5f).sp, lineHeight = (base * .55f).sp, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

/** Small number chip used for "recent numbers". */
@Composable
fun MiniBall(n: Int, latest: Boolean) {
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier.size(48.dp).clip(if (latest) MaterialShapes.Cookie6Sided.toShape() else CircleShape)
            .background(if (latest) cs.tertiaryContainer else cs.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
    ) { Text(n.toString(), fontWeight = FontWeight.SemiBold, color = if (latest) cs.onTertiaryContainer else cs.onSurface) }
}

/** QR code image (zxing), black on white for reliable scanning. */
@Composable
fun QrCode(text: String, modifier: Modifier = Modifier) {
    val bmp = remember(text) {
        val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0))
        val px = IntArray(m.width * m.height) { if (m.get(it % m.width, it / m.width)) 0xFF1D1B20.toInt() else 0xFFFFFFFF.toInt() }
        Bitmap.createBitmap(px, m.width, m.height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Box(modifier.clip(RoundedCornerShape(20.dp)).background(Color.White).padding(10.dp)) {
        Image(bmp, tr("参加用QRコード", "QR code to join"), Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds,
            filterQuality = androidx.compose.ui.graphics.FilterQuality.None)
    }
}

/** Confetti burst (canvas), plays once per [key]. */
@Composable
fun Confetti(key: Any, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val colors = listOf(cs.primary, cs.tertiary, cs.secondary, cs.primaryContainer, cs.tertiaryContainer)
    val t = remember(key) { Animatable(0f) }
    LaunchedEffect(key) { t.animateTo(1f, tween(3200, easing = LinearEasing)) }
    val parts = remember(key) {
        val r = Random(key.hashCode())
        List(140) { floatArrayOf(r.nextFloat() - .5f, -r.nextFloat() * 1.2f - .3f, r.nextFloat() * 10 + 6, r.nextFloat() * 6, r.nextInt(5).toFloat()) }
    }
    if (t.value >= 1f) return
    Canvas(modifier.fillMaxSize()) {
        val time = t.value * 3.2f
        parts.forEach { p ->
            val x = size.width / 2 + p[0] * size.width * 1.4f * time
            val y = size.height / 2 + (p[1] * size.height * 0.9f * time) + 0.5f * size.height * 0.6f * time * time
            rotate(p[3] * 57f + time * 300f, Offset(x, y)) {
                drawRect(colors[p[4].toInt()].copy(alpha = (1f - t.value).coerceIn(0f, 1f)), Offset(x - p[2] / 2, y - p[2] / 4),
                    androidx.compose.ui.geometry.Size(p[2], p[2] / 2))
            }
        }
    }
}

/** TV/D-pad friendly focus treatment: scale up and draw an outline while focused. */
fun Modifier.tvFocus(shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(28.dp)): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val s by animateFloatAsState(if (focused) 1.04f else 1f, label = "focus")
    val cs = MaterialTheme.colorScheme
    this.onFocusChanged { focused = it.hasFocus }.scale(s)
        .then(if (focused) Modifier.border(3.dp, cs.primary, shape) else Modifier)
}

/** Emoji reactions that float up and fade out. Add with [add]; drawn over everything else. */
class FloatingReactions {
    internal val items = androidx.compose.runtime.mutableStateListOf<Triple<Long, String, String>>()
    private var next = 0L
    fun add(e: String, name: String) { items += Triple(next++, e, name); if (items.size > 30) items.removeAt(0) }
}

@Composable
fun FloatingReactionsLayer(r: FloatingReactions) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().clearAndSetSemantics {}) {
        val h = maxHeight; val w = maxWidth
        r.items.forEach { item ->
            androidx.compose.runtime.key(item.first) {
                val t = remember { Animatable(0f) }
                val x = remember { Random.nextFloat() * .8f + .04f }
                LaunchedEffect(Unit) { t.animateTo(1f, tween(3000)); r.items.remove(item) }
                Column(
                    Modifier.align(Alignment.BottomStart).graphicsLayer {
                        translationX = (w * x).toPx(); translationY = -(h * .6f).toPx() * t.value
                        alpha = (if (t.value < .1f) t.value * 10 else 1f - (t.value - .1f) / .9f).coerceIn(0f, 1f)
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(item.second, fontSize = 44.sp)
                    if (item.third.isNotEmpty()) Text(item.third, Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.inverseSurface).padding(horizontal = 10.dp, vertical = 2.dp),
                        color = MaterialTheme.colorScheme.inverseOnSurface, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
