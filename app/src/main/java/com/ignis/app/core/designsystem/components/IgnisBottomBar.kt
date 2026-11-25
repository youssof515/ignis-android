package com.ignis.app.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ignis.app.ui.theme.BottomBarSurface
import com.ignis.app.ui.theme.EmberGlow
import com.ignis.app.ui.theme.EmberGradient
import com.ignis.app.ui.theme.GlassBorder
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.ui.theme.TextMuted

data class BottomItem(val label: String, val icon: ImageVector)

private val BarShape = RoundedCornerShape(24.dp)
private val PillShape = RoundedCornerShape(18.dp)

@Composable
fun IgnisBottomBar(
    items: List<BottomItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 14.dp, end = 14.dp, bottom = 18.dp)
            .height(70.dp)
            .clip(BarShape)
            .background(BottomBarSurface)
            .border(1.dp, GlassBorder, BarShape),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        items.forEachIndexed { index, item ->
            BottomBarItem(
                item = item,
                selected = index == selectedIndex,
                onClick = { onSelect(index) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BottomBarItem(
    item: BottomItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .fillMaxSize()
            .pressFeedback(interactionSource)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        val content: @Composable () -> Unit = {
            val tint = if (selected) MaterialTheme.colorScheme.onPrimary else TextMuted
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(item.icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.sp),
                    color = tint,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
        }
        if (selected) {
            Box(
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .fillMaxWidth()
                    .height(52.dp)
                    .shadow(12.dp, PillShape, ambientColor = EmberGlow, spotColor = EmberGlow)
                    .clip(PillShape)
                    .background(EmberGradient),
                contentAlignment = Alignment.Center,
            ) { content() }
        } else {
            content()
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505)
@Composable
private fun IgnisBottomBarPreview() {
    IgnisTheme {
        IgnisBottomBar(
            items = listOf(
                BottomItem("Home", Icons.Outlined.Home),
                BottomItem("Athletes", Icons.Outlined.Group),
                BottomItem("Training", Icons.Outlined.FitnessCenter),
                BottomItem("Nutrition", Icons.Outlined.Restaurant),
                BottomItem("Analytics", Icons.Outlined.BarChart),
            ),
            selectedIndex = 0,
            onSelect = {},
        )
    }
}