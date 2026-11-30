package com.mihaicrisan.busucluj.feature.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mihaicrisan.busucluj.R
import com.mihaicrisan.busucluj.design.Busu
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.design.DS
import com.mihaicrisan.busucluj.feature.plus.PlusBadge
import com.mihaicrisan.busucluj.feature.plus.PlusIcons
import com.mihaicrisan.busucluj.plus.AppIcon
import com.mihaicrisan.busucluj.plus.AppIconStore
import com.mihaicrisan.busucluj.plus.PaywallTrigger
import com.mihaicrisan.busucluj.plus.PlusAccess
import com.mihaicrisan.busucluj.plus.PlusPaywallPresenter
import com.mihaicrisan.busucluj.plus.PlusSlide
import com.mihaicrisan.busucluj.plus.PlusStore

private val ArtSize = 112.dp

/** The gap between the art and the ring around the icon in use. */
private val RingGap = 6.dp
private val RingWidth = 3.dp

/** The art is drawn with iOS's icon corners; the ring follows them. */
private const val CORNER_PERCENT = 22

/**
 * Settings → Appearance → App icon (BUSU-60): every icon as a large tile. A tap
 * wears an icon that's yours, or opens Busu+ on the plan that unlocks it.
 */
@Composable
fun AppIconPage(store: AppIconStore, plus: PlusStore, paywall: PlusPaywallPresenter, onBack: () -> Unit) {
    val current by store.current.collectAsStateWithLifecycle()
    val access by plus.access.collectAsStateWithLifecycle()
    val haptics = LocalHapticFeedback.current
    AppIconGrid(
        current = current,
        access = access,
        // icons to buy only show where Busu+ can be bought
        showsLocked = paywall.isAvailable,
        onSelect = { icon ->
            if (icon.isUnlocked(access)) {
                store.select(icon)
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            } else {
                paywall.present(PaywallTrigger.COSMETIC, plan = icon.unlockingPlan, slide = PlusSlide.ICONS)
            }
        },
        onBack = onBack,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppIconGrid(current: AppIcon, access: PlusAccess, showsLocked: Boolean, onSelect: (AppIcon) -> Unit, onBack: () -> Unit) {
    val icons = AppIcon.entries.filter { showsLocked || it.isUnlocked(access) }
    Scaffold(
        containerColor = Busu.colors.screen,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_app_icons_title)) },
                navigationIcon = { BackButton(onBack) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Busu.colors.screen),
            )
        },
    ) { padding ->
        val direction = LocalLayoutDirection.current
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 140.dp),
            contentPadding = PaddingValues(
                start = padding.calculateStartPadding(direction) + DS.Space.xl,
                end = padding.calculateEndPadding(direction) + DS.Space.xl,
                top = padding.calculateTopPadding() + DS.Space.l,
                bottom = padding.calculateBottomPadding() + DS.Space.l,
            ),
            horizontalArrangement = Arrangement.spacedBy(DS.Space.l),
            verticalArrangement = Arrangement.spacedBy(DS.Space.xl),
        ) {
            items(icons, key = { it.id }) { icon ->
                AppIconTile(
                    icon = icon,
                    isSelected = icon == current,
                    isLocked = !icon.isUnlocked(access),
                    onClick = { onSelect(icon) },
                )
            }
        }
    }
}

/** One icon: its art, its name and who it's for. The one in use wears a ring and a check mark. */
@Composable
private fun AppIconTile(icon: AppIcon, isSelected: Boolean, isLocked: Boolean, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DS.Radii.card))
            .clickable(
                onClickLabel = if (isLocked) stringResource(R.string.plus_opens) else null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) { selected = isSelected }
            .padding(vertical = DS.Space.s),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DS.Space.s),
    ) {
        Art(icon, isSelected)
        Text(
            text = stringResource(icon.nameRes),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        val lock = if (isLocked) PlusIcons.Lock else null
        when (icon.audience) {
            AppIcon.Audience.EVERYONE -> Unit
            AppIcon.Audience.PLUS -> PlusBadge(stringResource(R.string.plus_name), icon = lock)
            AppIcon.Audience.LIFETIME -> PlusBadge(stringResource(R.string.plus_plan_lifetime), isGold = true, icon = lock)
        }
    }
}

@Composable
private fun Art(icon: AppIcon, isSelected: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(CORNER_PERCENT)
    Box {
        Image(
            painter = painterResource(icon.art),
            contentDescription = null,
            modifier = Modifier
                .then(if (isSelected) Modifier.border(RingWidth, accent, shape) else Modifier)
                .padding(RingGap)
                .size(ArtSize)
                // the dark icons need an edge on a dark page
                .border(1.dp, Busu.colors.cardBorder, shape),
        )
        AnimatedVisibility(
            visible = isSelected,
            modifier = Modifier.align(Alignment.BottomEnd),
            enter = scaleIn(DS.Motion.snappy()) + fadeIn(DS.Motion.fade()),
            exit = scaleOut(DS.Motion.snappy()) + fadeOut(DS.Motion.fade()),
        ) {
            Icon(
                imageVector = PlusIcons.Check,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(28.dp).background(Busu.colors.screen, CircleShape),
            )
        }
    }
}

internal val AppIcon.nameRes: Int
    get() = when (this) {
        AppIcon.PURPLE -> R.string.app_icon_purple
        AppIcon.DARK -> R.string.app_icon_dark
        AppIcon.GREEN -> R.string.app_icon_green
        AppIcon.GOLD -> R.string.app_icon_gold
    }

/** The same drawings the paywall shows. */
private val AppIcon.art: Int
    get() = when (this) {
        AppIcon.PURPLE -> R.drawable.plus_icon_purple
        AppIcon.DARK -> R.drawable.plus_icon_dark
        AppIcon.GREEN -> R.drawable.plus_icon_green
        AppIcon.GOLD -> R.drawable.plus_icon_gold
    }

@PreviewLightDark
@Composable
private fun AppIconPagePreview() {
    BusuTheme {
        AppIconGrid(
            current = AppIcon.DARK,
            access = PlusAccess.Gift(java.time.Instant.MAX),
            showsLocked = true,
            onSelect = {},
            onBack = {},
        )
    }
}
