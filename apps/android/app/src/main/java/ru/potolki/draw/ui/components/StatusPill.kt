package ru.potolki.draw.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.potolki.draw.ui.theme.OrderStatusColors
import ru.potolki.draw.ui.theme.Sizes

/**
 * A stage pill. Text and tint come from [OrderStatusColors]; only the current stage is coloured
 * (spec §3.1), but every stage has a readable row because any stage can be current.
 */
@Composable
fun StatusPill(
    status: String,
    modifier: Modifier = Modifier,
    darkTheme: Boolean = isSystemInDarkTheme(),
) {
    val text = OrderStatusColors.textColor(status, darkTheme)
    val tint = OrderStatusColors.tintColor(status, darkTheme)
    androidx.compose.foundation.layout.Box(
        modifier = modifier
            .background(color = tint, shape = RoundedCornerShape(Sizes.pillRadius))
            .padding(horizontal = 10.dp, vertical = 3.dp),
    ) {
        Text(
            text = status.ifBlank { "Не указан" },
            color = text,
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

/** A neutral placeholder for an empty stage, so a missing status still reads as a value. */
@Composable
fun StatusPlaceholder(modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    val effective = if (color == Color.Unspecified) {
        androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant
    } else color
    Text(text = "—", color = effective, fontSize = 13.sp, modifier = modifier)
}
