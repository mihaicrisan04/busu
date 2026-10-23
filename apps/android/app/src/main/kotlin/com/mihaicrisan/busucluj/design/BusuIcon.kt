package com.mihaicrisan.busucluj.design

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import com.mihaicrisan.busucluj.R

/** The bu/su icon as the store shows it: always the default render, whatever the theme. */
@Composable
fun BusuIcon(size: Dp, modifier: Modifier = Modifier, cornerRadius: Dp = DS.Radii.cardFrame) {
    Image(
        painter = painterResource(R.drawable.busu_icon),
        contentDescription = null,
        modifier = modifier.size(size).clip(RoundedCornerShape(cornerRadius)),
    )
}
