package me.baumian.stickler.design

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import me.baumian.stickler.settings.Ink
import me.baumian.stickler.settings.Paper

fun Modifier.dotPaper(ink: Color) = drawWithCache {
    val step = 16.dp.toPx()
    val bounds = size
    val points =
        buildList<Offset> {
            var y = step / 2
            while (y < bounds.height) {
                var x = step / 2
                while (x < bounds.width) {
                    add(Offset(x, y))
                    x += step
                }
                y += step
            }
        }
    onDrawBehind {
        drawPoints(
            points,
            PointMode.Points,
            ink.copy(alpha = .19f),
            1.15.dp.toPx(),
            StrokeCap.Round,
        )
    }
}

private val dividers =
    listOf(Color(0xFFFFE899), Color(0xFFD3DDFF), Color(0xFFFFD1C0), Color(0xFFBDEAD7))

@Composable
fun PaperTab(
    label: String,
    index: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < .5f
    val tab = dividers[index % dividers.size]
    val inactive = if (dark) lerp(colors.surface, tab, .23f) else tab
    val shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
    Box(
        modifier
            .heightIn(min = 48.dp)
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .padding(top = if (selected) 1.dp else 6.dp)
            .background(if (selected) colors.primary else inactive, shape)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = if (selected) colors.onPrimary else if (dark) Paper else Ink,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// Cut the silhouette and curl along the same chord, so the paper shows through at the corner.
private class PeeledShape(val circle: Boolean) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val w = size.width
        val h = size.height
        val fold = if (circle) w * .46f else with(density) { 20.dp.toPx() }
        val path =
            Path().apply {
                if (circle) {
                    arcTo(size.toRect(), 85f, 280f, true)
                } else {
                    val r = with(density) { 8.dp.toPx() }
                    moveTo(w - fold, h)
                    lineTo(r, h)
                    quadraticTo(0f, h, 0f, h - r)
                    lineTo(0f, r)
                    quadraticTo(0f, 0f, r, 0f)
                    lineTo(w - r, 0f)
                    quadraticTo(w, 0f, w, r)
                    lineTo(w, h - fold)
                }
                close()
            }
        return Outline.Generic(path)
    }
}

private fun Modifier.curl(circle: Boolean) = drawWithCache {
    val w = size.width
    val h = size.height
    val d = if (circle) w * .46f else 20.dp.toPx()
    val flap =
        Path().apply {
            moveTo(w - d, h)
            cubicTo(w - d * .54f, h - d * .16f, w - d * .99f, h - d * .94f, w, h - d)
            close()
        }
    val shade =
        Brush.linearGradient(
            0f to Color(0xFFA2AAC4),
            .48f to Color.White,
            1f to Color(0xFFD7DCF1),
            start = Offset(w - d * .77f, h - d * .77f),
            end = Offset(w - d * .5f, h - d * .5f),
        )
    onDrawWithContent {
        drawContent()
        drawPath(flap, shade)
    }
}

@Composable
fun ImportButton(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.size(66.dp).semantics { contentDescription = "Add stickers" },
        shape = PeeledShape(true),
        color = MaterialTheme.colorScheme.primary,
        shadowElevation = 4.dp,
    ) {
        val color = MaterialTheme.colorScheme.onPrimary
        Canvas(Modifier.fillMaxSize().curl(true)) {
            val center = center - Offset(1.dp.toPx(), 1.dp.toPx())
            val arm = 13.dp.toPx()
            for (end in listOf(Offset(arm, 0f), Offset(0f, arm))) drawLine(
                color,
                center - end,
                center + end,
                5.dp.toPx(),
                StrokeCap.Round,
            )
        }
    }
}

@Composable
fun PeelButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: (@Composable () -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 54.dp),
        enabled = enabled,
        shape = PeeledShape(false),
        color = if (enabled) colors.primary else colors.surfaceVariant,
        contentColor = if (enabled) colors.onPrimary else colors.onSurfaceVariant,
        shadowElevation = 2.dp,
    ) {
        Row(
            Modifier.curl(false).padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                icon()
                Spacer(Modifier.width(10.dp))
            }
            Text(
                label,
                style = MaterialTheme.typography.titleMedium.copy(letterSpacing = 0.sp),
                textAlign = TextAlign.Center,
            )
        }
    }
}
