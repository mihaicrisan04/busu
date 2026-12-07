package com.mihaicrisan.busucluj.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.design.SettingsIcons

@Composable
internal fun BackButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(imageVector = SettingsIcons.ArrowBack, contentDescription = stringResource(R.string.settings_back))
    }
}

/**
 * A settings page: [title] in a top bar with a back button, both on the screen
 * colour. With a [scrollBehavior] the bar lifts onto the card surface once
 * content scrolls under it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsPageScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        modifier = if (scrollBehavior != null) modifier.nestedScroll(scrollBehavior.nestedScrollConnection) else modifier,
        containerColor = Busu.colors.screen,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { BackButton(onBack) },
                actions = actions,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Busu.colors.screen,
                    scrolledContainerColor = MaterialTheme.colorScheme.surface,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
        content = content,
    )
}

/** The rows of one settings section, collected so each knows its place in the group. */
internal class SettingsGroup {
    val rows = mutableListOf<@Composable () -> Unit>()

    fun row(content: @Composable () -> Unit) {
        rows += content
    }
}

/**
 * A Material 3 Expressive settings section, as in Android 16's Settings: a
 * primary-coloured caption over the section's rows, each on its own segment of
 * one rounded group — large outer corners, small inner ones, a 2dp gap where
 * iOS would draw a hairline. An optional [footer] reads under the group.
 */
internal fun LazyListScope.section(
    titleRes: Int,
    footer: (@Composable () -> Unit)? = null,
    rows: SettingsGroup.() -> Unit,
) {
    item(key = titleRes) { SettingsSection(Modifier.padding(horizontal = DS.Space.l), titleRes, footer, rows) }
}

/** A group with no caption, [top] under what's above it: the Busu+ card, the Developer row. */
internal fun LazyListScope.card(key: String, top: Dp = DS.Space.xl, rows: SettingsGroup.() -> Unit) {
    item(key = key) { SettingsSection(Modifier.padding(start = DS.Space.l, end = DS.Space.l, top = top), rows = rows) }
}

/** [section] outside a lazy list. */
@Composable
internal fun SettingsSection(
    modifier: Modifier = Modifier,
    titleRes: Int? = null,
    footer: (@Composable () -> Unit)? = null,
    rows: SettingsGroup.() -> Unit,
) {
    val group = SettingsGroup().apply(rows)
    Column(modifier) {
        if (titleRes != null) SectionCaption(stringResource(titleRes))
        Column(verticalArrangement = Arrangement.spacedBy(SegmentGap)) {
            group.rows.forEachIndexed { index, row ->
                SettingsSegment(segmentShape(index, group.rows.lastIndex)) { row() }
            }
        }
        if (footer != null) {
            Box(Modifier.padding(start = DS.Space.l, end = DS.Space.l, top = DS.Space.s)) { footer() }
        }
    }
}

/** A section's primary-coloured caption, inset to line up with its rows' text. */
@Composable
internal fun SectionCaption(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = DS.Space.l, top = DS.Space.xl, bottom = DS.Space.s),
    )
}

@Composable
internal fun SettingsSegment(shape: Shape, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(shape).background(Busu.colors.cardInterior)) { content() }
}

/** Outer corners round the whole group; the joins between rows stay tight. */
internal fun segmentShape(index: Int, lastIndex: Int) = RoundedCornerShape(
    topStart = if (index == 0) SegmentOuterRadius else SegmentInnerRadius,
    topEnd = if (index == 0) SegmentOuterRadius else SegmentInnerRadius,
    bottomStart = if (index == lastIndex) SegmentOuterRadius else SegmentInnerRadius,
    bottomEnd = if (index == lastIndex) SegmentOuterRadius else SegmentInnerRadius,
)

private val SegmentOuterRadius = 20.dp
private val SegmentInnerRadius = 4.dp
private val SegmentGap = 2.dp

/**
 * One plain row: monochrome icon, title, and a trailing [value], a [trailing]
 * glyph (both, for a value that opens a page), or a custom [trailingContent].
 */
@Composable
internal fun SettingsRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    subtitleColor: Color = Color.Unspecified,
    value: String? = null,
    trailing: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    ListItem(
        headlineContent = { Text(title) },
        modifier = modifier.then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        supportingContent = subtitle?.let { { Text(it, color = subtitleColor) } },
        leadingContent = { Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp)) },
        trailingContent = trailingContent ?: if (value != null || trailing != null) {
            {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(DS.Space.xs)) {
                    if (value != null) Text(value, style = MaterialTheme.typography.bodyMedium)
                    if (trailing != null) Icon(trailing, contentDescription = null, modifier = Modifier.size(20.dp))
                }
            }
        } else {
            null
        },
        colors = ListItemDefaults.colors(
            containerColor = Color.Transparent,
            leadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            trailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    )
}

@Composable
internal fun SwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitleColor: Color = Color.Unspecified,
) {
    SettingsRow(
        icon = icon,
        title = title,
        modifier = modifier,
        subtitle = subtitle,
        subtitleColor = subtitleColor,
        onClick = { onCheckedChange(!checked) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onCheckedChange) },
    )
}
