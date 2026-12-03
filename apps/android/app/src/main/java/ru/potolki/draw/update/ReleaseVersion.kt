package ru.potolki.draw.update

import java.net.URI

internal data class ReleaseVersion(val major: Int, val minor: Int, val patch: Int) : Comparable<ReleaseVersion> {
    override fun compareTo(other: ReleaseVersion): Int =
        compareValuesBy(this, other, ReleaseVersion::major, ReleaseVersion::minor, ReleaseVersion::patch)

    override fun toString() = "$major.$minor.$patch"

    companion object {
        private val pattern = Regex("v?([0-9]+)\\.([0-9]+)\\.([0-9]+)")

        fun parse(value: String): ReleaseVersion? {
            val (_, major, minor, patch) = pattern.matchEntire(value)?.groupValues ?: return null
            return ReleaseVersion(major.toIntOrNull() ?: return null, minor.toIntOrNull() ?: return null, patch.toIntOrNull() ?: return null)
        }
    }
}

internal fun releaseVersionFromDownloadUrl(value: String): ReleaseVersion? {
    val uri = runCatching { URI(value) }.getOrNull() ?: return null
    if (uri.scheme != "https" || uri.host != "github.com" || uri.userInfo != null || uri.port !in listOf(-1, 443)) return null
    val segments = uri.path.split('/')
    if (segments.size != 7 || segments[1] != "antoha-ndd" || segments[2] != "potolki" ||
        segments[3] != "releases" || segments[4] != "download" || segments[6] != "potolki.apk"
    ) return null
    return ReleaseVersion.parse(segments[5])
}
