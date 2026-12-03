package ru.potolki.draw.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import ru.potolki.draw.ui.theme.PotolkiTheme

@Composable
internal fun aprioriTextFieldColors(): TextFieldColors {
    val colors = PotolkiTheme.app
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colors.form,
        unfocusedContainerColor = colors.form,
        errorContainerColor = colors.form,
        disabledContainerColor = colors.disabledContainer,
        focusedBorderColor = colors.focusOutline,
        unfocusedBorderColor = colors.fieldOutline,
        errorBorderColor = MaterialTheme.colorScheme.error,
        disabledBorderColor = colors.fieldOutline,
        disabledTextColor = colors.disabledInk,
        cursorColor = colors.focusOutline,
        errorCursorColor = MaterialTheme.colorScheme.error,
    )
}

@Composable
internal fun aprioriButtonColors(): ButtonColors = ButtonDefaults.buttonColors(
    disabledContainerColor = PotolkiTheme.app.disabledContainer,
    disabledContentColor = PotolkiTheme.app.disabledInk,
)
