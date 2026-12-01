package ru.potolki.draw.ui

import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ru.potolki.draw.measurement.RangefinderController
import java.text.NumberFormat

/** Keep this in the editor composition so closing the dialog leaves measurements enabled. */
@Composable
fun rememberRangefinder(onDistanceCm: (Double) -> Unit): RangefinderController {
    val context = LocalContext.current.applicationContext
    val currentOnDistance = rememberUpdatedState(onDistanceCm)
    val controller = remember(context) { RangefinderController(context) { currentOnDistance.value(it) } }
    DisposableEffect(controller) {
        onDispose { controller.dispose() }
    }
    return controller
}

@Composable
fun RangefinderDialog(controller: RangefinderController, onDismiss: () -> Unit) {
    val enableBluetooth = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (controller.isBluetoothEnabled()) controller.startScan()
        else controller.showError("Включите Bluetooth на телефоне.")
    }

    fun beginScan() {
        if (controller.isBluetoothEnabled()) {
            controller.startScan()
        } else {
            try {
                enableBluetooth.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
            } catch (_: ActivityNotFoundException) {
                controller.showError("Включите Bluetooth в настройках телефона.")
            } catch (_: SecurityException) {
                controller.showError("Разрешите подключение Bluetooth.")
            }
        }
    }

    val requestPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (controller.hasPermissions()) beginScan()
        else controller.showError("Разрешите доступ для поиска дальномера в настройках приложения.")
    }

    DisposableEffect(controller) {
        onDispose { controller.stopScan() }
    }

    val format = remember { NumberFormat.getNumberInstance().apply { maximumFractionDigits = 1 } }
    val supported = controller.supportsBluetooth()
    val status = controller.status
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Bluetooth-дальномер") },
        text = {
            Column(
                Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                when (status) {
                    RangefinderController.Status.Idle -> Text(
                        if (supported) "Leica DISTO или Bosch PLR 30 C. Включите Bluetooth и выберите одиночное измерение в метрах."
                        else "Телефон не поддерживает Bluetooth Low Energy.",
                    )
                    RangefinderController.Status.Scanning -> Text("Поиск дальномера…")
                    RangefinderController.Status.Connecting -> Text("Подключение к ${controller.deviceName}…")
                    RangefinderController.Status.Connected -> {
                        Text("Подключён ${controller.deviceName}")
                        Text("Выберите метрические единицы и режим одиночного измерения расстояния. Нажмите кнопку измерения на дальномере.")
                        Text("После закрытия окна измерения продолжат поступать.")
                        controller.lastDistanceCm?.let { Text("Последнее измерение: ${format.format(it)} см") }
                    }
                }

                controller.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (status == RangefinderController.Status.Idle || status == RangefinderController.Status.Scanning) {
                    controller.devices.forEach { device ->
                        val duplicateName = controller.devices.any { it.address != device.address && it.name == device.name }
                        OutlinedButton(onClick = { controller.connect(device) }, modifier = Modifier.fillMaxWidth()) {
                            Text(if (duplicateName) "${device.name} (${device.address.takeLast(5)})" else device.name)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
        dismissButton = {
            when (status) {
                RangefinderController.Status.Idle -> TextButton(
                    enabled = supported,
                    onClick = {
                        if (controller.hasPermissions()) beginScan()
                        else requestPermissions.launch(controller.requiredPermissions)
                    },
                ) { Text("Найти") }
                RangefinderController.Status.Scanning -> TextButton(onClick = controller::stopScan) {
                    Text("Остановить поиск")
                }
                RangefinderController.Status.Connecting -> TextButton(onClick = controller::disconnect) {
                    Text("Отменить")
                }
                RangefinderController.Status.Connected -> TextButton(onClick = controller::disconnect) {
                    Text("Отключить")
                }
            }
        },
    )
}
