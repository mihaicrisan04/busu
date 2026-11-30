package com.mihaicrisan.busucluj.design

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** A CTA's corners: the app's card radius, or a full capsule (What's New). */
enum class CtaShape {
    Rounded,
    Capsule,
    ;

    internal val shape: Shape
        get() = when (this) {
            Rounded -> RoundedCornerShape(DS.Radii.card)
            Capsule -> CircleShape
        }
}

/** The full-width primary CTA: one flat fill, no gradient, no glow; only a press scale. */
@Composable
fun PrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    shape: CtaShape = CtaShape.Rounded,
    height: Dp = 56.dp,
    content: @Composable RowScope.() -> Unit,
) {
    PressableCta(onClick, modifier, enabled, containerColor, contentColor, shape, height, content)
}

/**
 * The quiet twin: a flat card-coloured fill, the brand's deep ink, same height
 * and press scale as [PrimaryButton]. No border, gradient or glow.
 */
@Composable
fun SecondaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 56.dp,
    content: @Composable RowScope.() -> Unit,
) {
    PressableCta(onClick, modifier, true, Busu.colors.cardInterior, Busu.colors.deep, CtaShape.Capsule, height, content)
}

@Composable
private fun PressableCta(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    containerColor: Color,
    contentColor: Color,
    shape: CtaShape,
    height: Dp,
    content: @Composable RowScope.() -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, DS.Motion.snappy(), label = "press")
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactions,
        shape = shape.shape,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            // a disabled CTA keeps its fill; whatever disables it dims the surface around it
            disabledContainerColor = containerColor,
            disabledContentColor = contentColor,
        ),
        modifier = modifier.fillMaxWidth().height(height).scale(scale),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(DS.Space.s),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}
