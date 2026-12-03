package ru.potolki.draw.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import ru.potolki.draw.update.GitHubRelease
import ru.potolki.draw.update.ReleaseCheckException
import ru.potolki.draw.update.ReleaseVersion
import ru.potolki.draw.update.downloadUpdate
import ru.potolki.draw.update.installUpdate
import ru.potolki.draw.update.latestRelease
import java.io.IOException

@Composable
internal fun AppUpdatesSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val installed = remember(context) { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    val installedVersion = remember(installed) { ReleaseVersion.parse(installed) }
    var release by remember { mutableStateOf<GitHubRelease?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }

    fun downloadAndInstall(target: GitHubRelease) {
        busy = true
        scope.launch {
            try {
                status = "Скачиваем обновление…"
                installUpdate(context, downloadUpdate(context, target))
                status = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = if (e is IOException) e.message else "Не удалось запустить установку."
            } finally {
                busy = false
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val target = release
        if (context.packageManager.canRequestPackageInstalls() && target?.apk != null) {
            downloadAndInstall(target)
        } else {
            status = "Для установки разрешите обновление приложения в настройках Android."
        }
    }

    Text("Обновления приложения", style = MaterialTheme.typography.titleLarge)
    Text("Установленная версия: ${installed.ifBlank { "не определена" }}")
    Text("Версия на GitHub: ${release?.version ?: "—"}")
    OutlinedButton(enabled = !busy, onClick = {
        busy = true
        release = null
        scope.launch {
            try {
                status = "Проверяем обновления…"
                val latest = latestRelease()
                release = latest
                status = when {
                    latest == null -> "В GitHub пока нет релиза с файлом potolki.apk."
                    installedVersion == null -> "Не удалось определить установленную версию."
                    latest.version <= installedVersion -> "Установлена актуальная версия."
                    latest.apk == null -> "В новом релизе отсутствует APK для установки."
                    else -> null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ReleaseCheckException) {
                status = e.message
            } catch (_: Exception) {
                status = "Не удалось проверить обновления. Проверьте подключение к интернету и попробуйте снова."
            } finally {
                busy = false
            }
        }
    }) { Text("Проверить обновления") }

    val available = release
    if (available?.apk != null && installedVersion != null && available.version > installedVersion) {
        Button(enabled = !busy, onClick = {
            if (context.packageManager.canRequestPackageInstalls()) {
                downloadAndInstall(available)
            } else {
                try {
                    permissionLauncher.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null)))
                } catch (_: android.content.ActivityNotFoundException) {
                    status = "На устройстве недоступна настройка разрешения установки."
                }
            }
        }, colors = aprioriButtonColors()) { Text("Обновить приложение") }
    }
    status?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
}
