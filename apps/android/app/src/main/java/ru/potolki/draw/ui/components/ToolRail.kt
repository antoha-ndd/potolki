package ru.potolki.draw.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.potolki.draw.ui.theme.Sizes

/** One tool in the rail or the bottom bar. */
data class ToolItem(
    val key: String,
    val label: String,
    val icon: Int,
    val enabled: Boolean = true,
    val selected: Boolean = false,
)

/**
 * The vertical tool rail used on a landscape tablet (spec §4.3). It costs no canvas height;
 * the horizontal bottom bar takes over on a portrait tablet or a phone.
 */
@Composable
fun ToolRail(
    tools: List<ToolItem>,
    onTool: (String) -> Unit,
    modifier: Modifier = Modifier,
    separatorsAfter: Set<Int> = setOf(6, 8),
) {
    Column(
        modifier = modifier
            .width(Sizes.railWidth)
            .fillMaxHeight()
            .background(MaterialTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(8.dp))
        tools.forEachIndexed { index, tool ->
            RailButton(tool, onTool)
            if (index in separatorsAfter) {
                Box(
                    Modifier
                        .width(32.dp)
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outline),
                )
                Spacer(Modifier.height(4.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun RailButton(tool: ToolItem, onTool: (String) -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    val container = if (tool.selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val tint = when {
        !tool.enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
        tool.selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = Modifier
            .size(Sizes.railButton)
            .then(if (tool.enabled) Modifier.clickable { onTool(tool.key) } else Modifier)
            .background(container, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(tool.icon),
            contentDescription = tool.label,
            tint = tint,
            modifier = Modifier.size(Sizes.railIcon),
        )
    }
}

/** The horizontal tool bar for portrait and phone; five primary tools plus «Ещё» (spec §4.3). */
@Composable
fun BottomToolBar(
    tools: List<ToolItem>,
    onTool: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(Sizes.toolBarHeight)
            .background(MaterialTheme.colorScheme.surface),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tools.forEach { tool ->
            val tint = when {
                !tool.enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                tool.selected -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            val background = if (tool.selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
            Column(
                modifier = Modifier
                    .weight(1f)
                    .then(if (tool.enabled) Modifier.clickable { onTool(tool.key) } else Modifier)
                    .background(background, RoundedCornerShape(8.dp)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(8.dp))
                Icon(
                    painter = painterResource(tool.icon),
                    contentDescription = tool.label,
                    tint = tint,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = tool.label,
                    color = tint,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
