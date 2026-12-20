package io.github.chi20253032.bingo.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon

/** A [Shape] drawn from a [Morph] between two Material shapes at [progress] (0..1). */
class MorphShape(private val morph: Morph, private val progress: Float, private val rotation: Float = 0f) : Shape {
    private val matrix = Matrix()
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path: Path = morph.toPath(progress = progress)
        matrix.reset()
        matrix.scale(size.width, size.height)
        if (rotation != 0f) { matrix.translate(0.5f, 0.5f); matrix.rotateZ(rotation); matrix.translate(-0.5f, -0.5f) }
        path.transform(matrix)
        return Outline.Generic(path)
    }
}

/** Sequence used for the draw ball: one Material 3 Expressive shape per drawn count. */
val BALL_SHAPES: List<RoundedPolygon> = listOf(
    MaterialShapes.Circle, MaterialShapes.Cookie9Sided, MaterialShapes.SoftBurst, MaterialShapes.Cookie12Sided,
    MaterialShapes.Sunny, MaterialShapes.Clover4Leaf, MaterialShapes.Pentagon, MaterialShapes.Cookie7Sided,
)

/**
 * Remembers a shape that morphs (with the theme's expressive spatial spring) to [target]
 * whenever it changes — the M3E "shape morph" pattern.
 */
@Composable
fun rememberMorphingShape(target: RoundedPolygon, rotation: Float = 0f): Shape {
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(target) {
        if (target !== to) {
            from = to; to = target
            progress.snapTo(0f)
            progress.animateTo(1f, spec)
        }
    }
    val morph = remember(from, to) { Morph(from, to) }
    return MorphShape(morph, progress.value, rotation)
}
