package ru.potolki.draw.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.potolki.draw.ui.theme.Sizes
import ru.potolki.draw.ui.theme.PotolkiTheme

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
    showLabels: Boolean = true,
    onToggleLabels: () -> Unit = {},
    onBack: () -> Unit,
) {
    Column(
        modifier = modifier
            .width(if (showLabels) 150.dp else Sizes.railWidth)
            .fillMaxHeight()
            .background(PotolkiTheme.drawingPanels.toolbar),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(8.dp))
        androidx.compose.material3.TextButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = "Вернуться в заказ" }) {
            Text(if (showLabels) "‹ Заказ" else "‹", maxLines = 1)
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            tools.forEachIndexed { index, tool ->
                RailButton(tool, onTool, showLabels)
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
        }
        androidx.compose.material3.TextButton(onClick = onToggleLabels, modifier = Modifier.semantics { contentDescription = if (showLabels) "Свернуть меню" else "Развернуть меню" }) {
            Text(if (showLabels) "‹ Скрыть" else "›", maxLines = 1)
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun RailButton(tool: ToolItem, onTool: (String) -> Unit, showLabels: Boolean) {
    val shape = RoundedCornerShape(10.dp)
    val container = if (tool.selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val tint = when {
        !tool.enabled -> PotolkiTheme.app.disabledInk
        tool.selected -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .then(if (showLabels) Modifier.fillMaxWidth().height(Sizes.railButton).padding(horizontal = 8.dp) else Modifier.size(Sizes.railButton))
            .then(if (tool.enabled) Modifier.clickable { onTool(tool.key) } else Modifier)
            .background(container, shape),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (showLabels) androidx.compose.foundation.layout.Arrangement.Start else androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(tool.icon),
            contentDescription = tool.label,
            tint = tint,
            modifier = Modifier.size(Sizes.railIcon),
        )
        if (showLabels) {
            Spacer(Modifier.width(10.dp))
            Text(tool.label, color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The horizontal tool bar for portrait and phone; five primary tools plus «Ещё» (spec §4.3). */
@Composable
fun BottomToolBar(
    tools: List<ToolItem>,
    onTool: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
    val scrollable = maxWidth < 72.dp * tools.size
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(Sizes.toolBarHeight)
            .background(PotolkiTheme.drawingPanels.toolbar)
            .then(if (scrollable) Modifier.horizontalScroll(rememberScrollState()) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tools.forEach { tool ->
            val tint = when {
                !tool.enabled -> PotolkiTheme.app.disabledInk
                tool.selected -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            }
            val background = if (tool.selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
            Column(
                modifier = Modifier
                    .then(if (scrollable) Modifier.width(72.dp) else Modifier.weight(1f))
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
}
