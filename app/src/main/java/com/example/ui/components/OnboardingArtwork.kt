package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LightGradientTheme
import com.example.ui.theme.LightTouchTarget

/**
 * Minimalist interactive dot pagination matching the reference wavy onboarding style.
 */
@Composable
fun OnboardingDotIndicators(
    totalSteps: Int,
    currentStep: Int,
    accentColor: Color,
    onSelectStep: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(totalSteps) { index ->
            val selected = index == currentStep
            val dotWidth by animateDpAsState(
                targetValue = if (selected) 20.dp else 8.dp,
                animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
                label = "dotWidth"
            )
            val dotColor by animateColorAsState(
                targetValue = if (selected) accentColor else accentColor.copy(alpha = 0.28f),
                label = "dotColor"
            )
            Box(
                modifier = Modifier
                    .size(width = if (selected) 36.dp else 28.dp, height = LightTouchTarget.minimum)
                    .clip(CircleShape)
                    .clickable { onSelectStep(index) }
                    .testTag("onboarding_dot_$index"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(dotWidth)
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
        }
    }
}

/**
 * Full-bleed flat pastel vector illustration bounded by an organic S-wave.
 * - When [isTopHero] is true (odd steps), the illustration fills the top area and sweeps via an S-wave
 *   into [surfaceColor] at the bottom.
 * - When [isTopHero] is false (even steps), the illustration rises via an S-wave from [surfaceColor]
 *   at the top and anchors the bottom of the screen.
 */
@Composable
fun OnboardingWavyArtwork(
    step: Int,
    isTopHero: Boolean,
    surfaceColor: Color,
    gradient: LightGradientTheme,
    displayName: String,
    professionLabel: String,
    activeHabitsCount: Int,
    notificationsEnabled: Boolean,
    height: Dp = 230.dp,
    modifier: Modifier = Modifier
) {
    val accent = gradient.accentColor

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .testTag("onboarding_wavy_artwork_$step")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // 1. Pastel Sky / Atmospheric Backdrop
            val skyBrush = when (step) {
                0 -> Brush.verticalGradient(
                    listOf(
                        Color(0xFFFDF2F4),
                        Color(0xFFF8E5EE),
                        Color(0xFFE7DEFF)
                    )
                )
                1 -> Brush.verticalGradient(
                    listOf(
                        Color(0xFF63B3FF),
                        Color(0xFF3E8DF5),
                        Color(0xFF2B67D9)
                    )
                )
                2 -> Brush.verticalGradient(
                    listOf(
                        gradient.ambientTop,
                        gradient.startColor.copy(alpha = 0.48f),
                        gradient.midColor.copy(alpha = 0.55f)
                    )
                )
                3 -> Brush.verticalGradient(
                    listOf(
                        Color(0xFF6CD4B5),
                        Color(0xFF3FB899),
                        Color(0xFF288E7B)
                    )
                )
                else -> Brush.verticalGradient(
                    listOf(
                        Color(0xFFF3ECFF),
                        Color(0xFFE8D9FF),
                        Color(0xFFFFD8C9)
                    )
                )
            }
            drawRect(brush = skyBrush)

            // 2. Step-specific flat-vector pastel scenery
            when (step) {
                0 -> drawSunriseValleyScene(w, h, isTopHero, accent)
                1 -> drawSkylineJourneyScene(w, h, isTopHero)
                2 -> drawAuroraPaletteScene(w, h, isTopHero, gradient)
                3 -> drawBotanicalHabitsScene(w, h, isTopHero)
                else -> drawRoadmapJourneyScene(w, h, isTopHero, accent)
            }

            // 3. Organic S-Wave cutout connecting seamlessly to the screen surfaceColor
            if (isTopHero) {
                val bottomCut = Path().apply {
                    moveTo(0f, h * 0.80f)
                    cubicTo(
                        w * 0.28f, h * 0.99f,
                        w * 0.68f, h * 0.65f,
                        w, h * 0.86f
                    )
                    lineTo(w, h + 2f)
                    lineTo(0f, h + 2f)
                    close()
                }
                drawPath(path = bottomCut, color = surfaceColor)
            } else {
                val topCut = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w, 0f)
                    lineTo(w, h * 0.22f)
                    cubicTo(
                        w * 0.66f, h * 0.04f,
                        w * 0.32f, h * 0.36f,
                        0f, h * 0.16f
                    )
                    close()
                }
                drawPath(path = topCut, color = surfaceColor)
            }
        }

        // Subtle live thematic floating pill anchored gracefully inside the illustrated wave
        val badgeAlignment = if (isTopHero) Alignment.BottomStart else Alignment.TopEnd
        val badgePadding = if (isTopHero) {
            Modifier.padding(start = 20.dp, bottom = 36.dp)
        } else {
            Modifier.padding(end = 20.dp, top = 38.dp)
        }

        OnboardingLivePreviewChip(
            step = step,
            accent = accent,
            displayName = displayName,
            professionLabel = professionLabel,
            activeHabitsCount = activeHabitsCount,
            notificationsEnabled = notificationsEnabled,
            themeName = gradient.name,
            modifier = Modifier
                .align(badgeAlignment)
                .then(badgePadding)
        )
    }
}

@Composable
private fun OnboardingLivePreviewChip(
    step: Int,
    accent: Color,
    displayName: String,
    professionLabel: String,
    activeHabitsCount: Int,
    notificationsEnabled: Boolean,
    themeName: String,
    modifier: Modifier = Modifier
) {
    val (icon, title, subtitle) = when (step) {
        0 -> Triple(
            Icons.Rounded.AutoAwesome,
            displayName.ifBlank { "Votre espace Light" },
            "Profil personnalisé"
        )
        1 -> Triple(
            Icons.Rounded.RocketLaunch,
            professionLabel,
            "Modules adaptés"
        )
        2 -> Triple(
            Icons.Rounded.Palette,
            themeName,
            "Thème en direct"
        )
        3 -> Triple(
            Icons.Rounded.CheckCircle,
            "$activeHabitsCount habitude(s)",
            "Rituels quotidiens"
        )
        else -> Triple(
            if (notificationsEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
            if (notificationsEnabled) "Rappels actifs" else "Mode silencieux",
            "Prêt à démarrer"
        )
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.22f)),
        shadowElevation = 5.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

private fun DrawScope.drawSunriseValleyScene(w: Float, h: Float, isTopHero: Boolean, accent: Color) {
    val yOffset = if (isTopHero) -h * 0.05f else h * 0.08f

    // Warm sun
    drawCircle(
        color = Color(0xFFFFE566),
        radius = h * 0.17f,
        center = Offset(w * 0.64f, h * 0.42f + yOffset)
    )
    drawCircle(
        color = Color(0xFFFFF3B0).copy(alpha = 0.35f),
        radius = h * 0.24f,
        center = Offset(w * 0.64f, h * 0.42f + yOffset)
    )

    // Drifting clouds
    drawStylizedCloud(Offset(w * 0.18f, h * 0.36f + yOffset), w * 0.13f, Color.White.copy(alpha = 0.85f))
    drawStylizedCloud(Offset(w * 0.78f, h * 0.32f + yOffset), w * 0.11f, Color.White.copy(alpha = 0.80f))

    // Pastel city/campus silhouettes in distance
    val skylineColor = Color(0xFFB1B2FF).copy(alpha = 0.62f)
    val buildings = listOf(0.06f to 0.34f, 0.16f to 0.42f, 0.27f to 0.32f, 0.37f to 0.46f, 0.49f to 0.36f, 0.76f to 0.40f, 0.86f to 0.30f)
    buildings.forEach { (xFrac, topFrac) ->
        drawRoundRect(
            color = skylineColor,
            topLeft = Offset(w * xFrac, h * topFrac + yOffset),
            size = Size(w * 0.085f, h * 0.45f),
            cornerRadius = CornerRadius(10.dp.toPx())
        )
    }

    // Back green hill
    val backHill = Path().apply {
        moveTo(0f, h * 0.72f)
        cubicTo(w * 0.3f, h * 0.56f, w * 0.62f, h * 0.80f, w, h * 0.62f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(backHill, color = Color(0xFFA7E37A))

    // Foreground meadow wave
    val frontHill = Path().apply {
        moveTo(0f, h * 0.76f)
        cubicTo(w * 0.35f, h * 0.65f, w * 0.70f, h * 0.88f, w, h * 0.74f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(
        frontHill,
        brush = Brush.verticalGradient(listOf(Color(0xFF7FD665), Color(0xFF55BD66)))
    )

    // Stylized geometric trees
    drawStylizedTree(Offset(w * 0.14f, h * 0.78f), h * 0.22f, Color(0xFFF6F27E), Color(0xFF5E4BA8))
    drawStylizedTree(Offset(w * 0.84f, h * 0.74f), h * 0.25f, Color(0xFF9DF0A3), accent)
}

private fun DrawScope.drawSkylineJourneyScene(w: Float, h: Float, isTopHero: Boolean) {
    // Drifting clouds
    drawStylizedCloud(Offset(w * 0.20f, h * 0.26f), w * 0.12f, Color(0xFFD9EEFF).copy(alpha = 0.85f))
    drawStylizedCloud(Offset(w * 0.72f, h * 0.22f), w * 0.14f, Color(0xFFD9EEFF).copy(alpha = 0.85f))

    // Dashed flight / trajectory arc
    val arcPath = Path().apply {
        moveTo(w * 0.12f, h * 0.34f)
        cubicTo(w * 0.32f, h * 0.42f, w * 0.50f, h * 0.18f, w * 0.78f, h * 0.24f)
    }
    drawPath(
        path = arcPath,
        color = Color.White.copy(alpha = 0.65f),
        style = Stroke(
            width = 2.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f))
        )
    )

    // City / university skyline towers with warm lit windows
    val towerDark = Color(0xFF0A4B8C)
    val towerMid = Color(0xFF1363AD)
    val towerSpecs = listOf(
        Triple(0.03f, 0.34f, 0.11f),
        Triple(0.15f, 0.24f, 0.12f),
        Triple(0.28f, 0.38f, 0.10f),
        Triple(0.41f, 0.26f, 0.13f),
        Triple(0.56f, 0.36f, 0.11f),
        Triple(0.70f, 0.25f, 0.13f),
        Triple(0.85f, 0.32f, 0.12f)
    )
    towerSpecs.forEachIndexed { idx, (xF, topF, wF) ->
        val left = w * xF
        val top = h * topF
        val tw = w * wF
        drawRoundRect(
            color = if (idx % 2 == 0) towerDark else towerMid,
            topLeft = Offset(left, top),
            size = Size(tw, h * 0.62f),
            cornerRadius = CornerRadius(6.dp.toPx())
        )
        // Lit windows
        for (row in 0..3) {
            for (col in 0..1) {
                drawRect(
                    color = Color(0xFFFFDF73).copy(alpha = 0.85f),
                    topLeft = Offset(left + tw * (0.24f + col * 0.36f), top + 14.dp.toPx() + row * 16.dp.toPx()),
                    size = Size(tw * 0.18f, 8.dp.toPx())
                )
            }
        }
    }

    // Soft blue rolling foreground wave
    val blueHill = Path().apply {
        moveTo(0f, h * 0.66f)
        cubicTo(w * 0.36f, h * 0.56f, w * 0.68f, h * 0.78f, w, h * 0.64f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(
        blueHill,
        brush = Brush.verticalGradient(listOf(Color(0xFF67B9FF), Color(0xFF4CA3F7)))
    )

    // Stylized mint tree on right
    drawStylizedTree(Offset(w * 0.83f, h * 0.66f), h * 0.28f, Color(0xFFC2F7B0), Color(0xFF19589E))
}

private fun DrawScope.drawAuroraPaletteScene(w: Float, h: Float, isTopHero: Boolean, gradient: LightGradientTheme) {
    val yOff = if (isTopHero) 0f else h * 0.08f
    // Luminous pastel spheres representing live gradient colors
    drawCircle(gradient.startColor.copy(alpha = 0.55f), h * 0.20f, Offset(w * 0.24f, h * 0.42f + yOff))
    drawCircle(gradient.midColor.copy(alpha = 0.60f), h * 0.24f, Offset(w * 0.52f, h * 0.38f + yOff))
    drawCircle(gradient.endColor.copy(alpha = 0.55f), h * 0.18f, Offset(w * 0.78f, h * 0.44f + yOff))

    drawStylizedCloud(Offset(w * 0.20f, h * 0.30f + yOff), w * 0.11f, Color.White.copy(alpha = 0.78f))
    drawStylizedCloud(Offset(w * 0.76f, h * 0.28f + yOff), w * 0.12f, Color.White.copy(alpha = 0.78f))

    val hill1 = Path().apply {
        moveTo(0f, h * 0.68f)
        cubicTo(w * 0.32f, h * 0.50f, w * 0.68f, h * 0.78f, w, h * 0.58f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(hill1, color = gradient.accentColor.copy(alpha = 0.42f))

    val hill2 = Path().apply {
        moveTo(0f, h * 0.78f)
        cubicTo(w * 0.40f, h * 0.64f, w * 0.74f, h * 0.86f, w, h * 0.72f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(hill2, color = gradient.accentColor.copy(alpha = 0.75f))
}

private fun DrawScope.drawBotanicalHabitsScene(w: Float, h: Float, isTopHero: Boolean) {
    drawStylizedCloud(Offset(w * 0.22f, h * 0.26f), w * 0.12f, Color.White.copy(alpha = 0.68f))
    drawStylizedCloud(Offset(w * 0.74f, h * 0.24f), w * 0.14f, Color.White.copy(alpha = 0.68f))

    // Distant teal ridge
    val backRidge = Path().apply {
        moveTo(0f, h * 0.56f)
        cubicTo(w * 0.25f, h * 0.42f, w * 0.60f, h * 0.68f, w, h * 0.48f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(backRidge, color = Color(0xFF1F7A6B).copy(alpha = 0.52f))

    // Fresh meadow foreground
    val meadow = Path().apply {
        moveTo(0f, h * 0.66f)
        cubicTo(w * 0.35f, h * 0.56f, w * 0.68f, h * 0.78f, w, h * 0.62f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(meadow, color = Color(0xFF9DEBC2))

    // Stepping stones path
    listOf(0.32f to 0.74f, 0.46f to 0.70f, 0.60f to 0.72f, 0.74f to 0.67f).forEach { (xf, yf) ->
        drawOval(
            color = Color.White.copy(alpha = 0.72f),
            topLeft = Offset(w * xf, h * yf),
            size = Size(22.dp.toPx(), 10.dp.toPx())
        )
    }

    drawStylizedTree(Offset(w * 0.18f, h * 0.65f), h * 0.26f, Color(0xFFD5F9D2), Color(0xFF1B5E53))
    drawStylizedTree(Offset(w * 0.85f, h * 0.63f), h * 0.24f, Color(0xFFF3F8A2), Color(0xFF1B5E53))
}

private fun DrawScope.drawRoadmapJourneyScene(w: Float, h: Float, isTopHero: Boolean, accent: Color) {
    val yOff = if (isTopHero) 0f else h * 0.08f
    drawStylizedCloud(Offset(w * 0.18f, h * 0.34f + yOff), w * 0.11f, Color.White.copy(alpha = 0.85f))
    drawStylizedCloud(Offset(w * 0.80f, h * 0.30f + yOff), w * 0.13f, Color.White.copy(alpha = 0.85f))

    // Folded study roadmap card in center-right (inspired by screen 3 of reference)
    val mapW = w * 0.42f
    val mapH = h * 0.36f
    val mapLeft = w * 0.36f
    val mapTop = h * 0.30f + yOff
    drawRoundRect(
        color = Color(0xFFFFD8A8),
        topLeft = Offset(mapLeft, mapTop),
        size = Size(mapW, mapH),
        cornerRadius = CornerRadius(12.dp.toPx())
    )
    drawRoundRect(
        color = Color(0xFFFFECD1),
        topLeft = Offset(mapLeft + mapW * 0.33f, mapTop + 4.dp.toPx()),
        size = Size(mapW * 0.33f, mapH - 8.dp.toPx()),
        cornerRadius = CornerRadius(4.dp.toPx())
    )
    // Coral pin on map
    val pinCenter = Offset(mapLeft + mapW * 0.68f, mapTop + mapH * 0.35f)
    drawCircle(color = Color(0xFFE64965), radius = 11.dp.toPx(), center = pinCenter)
    drawCircle(color = Color.White, radius = 4.dp.toPx(), center = pinCenter)

    // Stylized magnifier motif on left (echoing screen 3 of reference)
    val lensCenter = Offset(w * 0.28f, h * 0.48f + yOff)
    drawLine(
        color = Color(0xFF1F2B50),
        start = Offset(lensCenter.x - 8.dp.toPx(), lensCenter.y + 14.dp.toPx()),
        end = Offset(lensCenter.x - 20.dp.toPx(), lensCenter.y + 34.dp.toPx()),
        strokeWidth = 5.dp.toPx(),
        cap = StrokeCap.Round
    )
    drawCircle(color = Color(0xFFCDE9F6).copy(alpha = 0.72f), radius = 18.dp.toPx(), center = lensCenter)
    drawCircle(color = accent, radius = 18.dp.toPx(), center = lensCenter, style = Stroke(width = 4.dp.toPx()))

    // Sunset hills
    val warmHill = Path().apply {
        moveTo(0f, h * 0.74f)
        cubicTo(w * 0.32f, h * 0.62f, w * 0.66f, h * 0.84f, w, h * 0.68f)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(
        warmHill,
        brush = Brush.verticalGradient(listOf(Color(0xFFF3AC72), Color(0xFFDF7E72)))
    )

    drawStylizedTree(Offset(w * 0.14f, h * 0.75f), h * 0.24f, Color(0xFF9DF0B8), Color(0xFF283E70))
    drawStylizedTree(Offset(w * 0.86f, h * 0.71f), h * 0.26f, Color(0xFF9DF0B8), Color(0xFF283E70))
}

private fun DrawScope.drawStylizedCloud(center: Offset, width: Float, color: Color) {
    val r = width * 0.28f
    drawCircle(color = color, radius = r, center = Offset(center.x - r * 0.9f, center.y))
    drawCircle(color = color, radius = r * 1.25f, center = Offset(center.x, center.y - r * 0.28f))
    drawCircle(color = color, radius = r * 0.95f, center = Offset(center.x + r * 0.95f, center.y))
    drawRoundRect(
        color = color,
        topLeft = Offset(center.x - r * 1.6f, center.y - r * 0.1f),
        size = Size(r * 3.3f, r * 1.05f),
        cornerRadius = CornerRadius(r)
    )
}

private fun DrawScope.drawStylizedTree(base: Offset, height: Float, canopyColor: Color, trunkColor: Color) {
    val trunkTop = base.y - height * 0.55f
    drawLine(
        color = trunkColor,
        start = base,
        end = Offset(base.x, trunkTop),
        strokeWidth = 2.6.dp.toPx(),
        cap = StrokeCap.Round
    )
    drawOval(
        color = canopyColor,
        topLeft = Offset(base.x - height * 0.26f, base.y - height),
        size = Size(height * 0.52f, height * 0.72f)
    )
    drawLine(
        color = trunkColor.copy(alpha = 0.55f),
        start = Offset(base.x, base.y - height * 0.52f),
        end = Offset(base.x - height * 0.14f, base.y - height * 0.68f),
        strokeWidth = 1.6.dp.toPx(),
        cap = StrokeCap.Round
    )
    drawLine(
        color = trunkColor.copy(alpha = 0.55f),
        start = Offset(base.x, base.y - height * 0.62f),
        end = Offset(base.x + height * 0.14f, base.y - height * 0.76f),
        strokeWidth = 1.6.dp.toPx(),
        cap = StrokeCap.Round
    )
}
