package ru.potolki.draw.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

private const val REPOSITORY = "antoha-ndd/potolki"
private const val APK = "potolki.apk"
private const val LATEST_APK_URL = "https://github.com/$REPOSITORY/releases/latest/download/$APK"
private const val MAX_APK_BYTES = 200L * 1024 * 1024

internal data class GitHubRelease(val version: ReleaseVersion, val apk: ReleaseApk?)
internal data class ReleaseApk(val url: String, val size: Long? = null, val sha256: String? = null)

internal suspend fun latestRelease(): GitHubRelease? = withContext(Dispatchers.IO) {
    https(LATEST_APK_URL) { connection ->
        connection.instanceFollowRedirects = false
        connection.requestMethod = "HEAD"
        connection.setRequestProperty("User-Agent", "Potolki-Android")
        val status = connection.responseCode
        if (status == 404) return@https null
        if (status !in 300..399) throw ReleaseCheckException("GitHub вернул ошибку $status.")
        val location = connection.getHeaderField("Location")
            ?: throw ReleaseCheckException("GitHub не указал адрес файла релиза.")
        val assetUrl = URL(URL(LATEST_APK_URL), location).toString()
        val version = releaseVersionFromDownloadUrl(assetUrl)
            ?: throw ReleaseCheckException("Не удалось определить версию последнего APK.")
        GitHubRelease(version, ReleaseApk(assetUrl))
    }
}

internal class ReleaseCheckException(message: String) : IOException(message)

@Suppress("DEPRECATION")
internal suspend fun downloadUpdate(context: Context, release: GitHubRelease): File = withContext(Dispatchers.IO) {
    val apk = requireNotNull(release.apk)
    val directory = File(context.cacheDir, "updates").apply { mkdirs() }
    val file = File.createTempFile("potolki-", ".apk", directory)
    var ready = false
    try {
        val digest = MessageDigest.getInstance("SHA-256")
        val downloadScope = this
        https(apk.url) { connection ->
            if (connection.responseCode != 200) throw IOException("Не удалось скачать APK с GitHub.")
            var size = 0L
            connection.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        downloadScope.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        size += count
                        if (size > MAX_APK_BYTES || (apk.size != null && size > apk.size)) {
                            throw IOException("Размер APK превышает допустимый.")
                        }
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                    }
                }
            }
            if (apk.size != null && size != apk.size) throw IOException("Загрузка APK не завершена.")
        }
        val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
        if (apk.sha256 != null && apk.sha256 != actualHash) throw IOException("Контрольная сумма APK не совпадает.")
        val pm = context.packageManager
        val installed = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        val candidate = pm.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNATURES)
            ?: throw IOException("Скачанный файл не является APK.")
        if (candidate.packageName != context.packageName || ReleaseVersion.parse(candidate.versionName.orEmpty()) != release.version ||
            PackageInfoCompat.getLongVersionCode(candidate) <= PackageInfoCompat.getLongVersionCode(installed)
        ) throw IOException("APK не соответствует версии обновления.")
        if (installed.signers().isEmpty() || candidate.signers() != installed.signers()) {
            throw IOException("APK подписан другим ключом. Для обновления нужна подпись установленной версии.")
        }
        ready = true
        file
    } finally {
        if (!ready) file.delete()
    }
}

@Suppress("DEPRECATION")
private fun PackageInfo.signers() = signatures.orEmpty().toSet()

internal fun installUpdate(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
    context.startActivity(Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    })
}

private inline fun <T> https(url: String, block: (HttpsURLConnection) -> T): T {
    val connection = URL(url).openConnection() as HttpsURLConnection
    try {
        connection.connectTimeout = 12_000
        connection.readTimeout = 20_000
        return block(connection)
    } finally {
        connection.disconnect()
    }
}
