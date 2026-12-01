package ru.potolki.draw.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.potolki.draw.ui.theme.NumericText

/**
 * The readout in the corner of the canvas (spec §4.3): the area large, the perimeter and corner
 * count under it. It hides into the input sheet header when that sheet is open, so it is passed
 * as a plain composable rather than pinned to the canvas.
 */
@Composable
fun SummaryChip(
    areaText: String,
    detailText: String,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    areaColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
    Column(
        modifier = modifier
            .background(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.End,
    ) {
        Text(
            text = areaText,
            color = if (error) MaterialTheme.colorScheme.error else areaColor,
            style = NumericText.display,
        )
        if (detailText.isNotBlank()) {
            Text(
                text = detailText,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
