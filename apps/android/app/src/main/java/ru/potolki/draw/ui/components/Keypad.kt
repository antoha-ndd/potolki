package ru.potolki.draw.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.potolki.draw.ui.theme.PotolkiTheme

private const val BACKSPACE = "\u232B"

/**
 * The numeric keypad (spec §5). It only reports presses; the parent owns [KeypadState], so the
 * rules stay in one tested place. The accepted action is the only filled button on the sheet.
 */
@Composable
fun Keypad(
    onPress: (String) -> Unit,
    onAccept: () -> Unit,
    modifier: Modifier = Modifier,
    acceptLabel: String = "Принять →",
    acceptEnabled: Boolean = false,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KeypadKey("1") { onPress("1") }
            KeypadKey("2") { onPress("2") }
            KeypadKey("3") { onPress("3") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KeypadKey("4") { onPress("4") }
            KeypadKey("5") { onPress("5") }
            KeypadKey("6") { onPress("6") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KeypadKey("7") { onPress("7") }
            KeypadKey("8") { onPress("8") }
            KeypadKey("9") { onPress("9") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KeypadKey(".") { onPress(".") }
            KeypadKey("0") { onPress("0") }
            KeypadKey(BACKSPACE) { onPress(BACKSPACE) }
        }
        Button(
            onClick = onAccept,
            enabled = acceptEnabled,
            modifier = Modifier.fillMaxWidth().height(48.dp),
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                disabledContainerColor = PotolkiTheme.app.disabledContainer,
                disabledContentColor = PotolkiTheme.app.disabledInk,
            ),
        ) {
            Text(text = acceptLabel, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun RowScope.KeypadKey(label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.weight(1f).height(44.dp),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, PotolkiTheme.app.fieldOutline),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = MaterialTheme.colorScheme.onSurface,
            containerColor = PotolkiTheme.app.form,
        ),
        contentPadding = PaddingValues(0.dp),
    ) {
        Text(text = label, fontSize = 19.sp, fontWeight = FontWeight.Medium)
    }
}
