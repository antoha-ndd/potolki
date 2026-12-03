package ru.potolki.draw.update

import org.junit.Assert.*
import org.junit.Test

class ReleaseVersionTest {
    @Test fun comparesNumerically() {
        assertTrue(ReleaseVersion.parse("v0.10.0")!! > ReleaseVersion.parse("0.9.9")!!)
        assertEquals(ReleaseVersion.parse("v0.2.0"), ReleaseVersion.parse("0.2.0"))
        assertTrue(ReleaseVersion.parse("1.0.0")!! > ReleaseVersion.parse("0.99.99")!!)
    }

    @Test fun rejectsUnsupportedTags() {
        listOf("latest", "v2", "v1.2.3-beta", "v99999999999.0.0").forEach {
            assertNull(ReleaseVersion.parse(it))
        }
    }

    @Test fun parsesVersionFromTheVersionedGitHubAssetUrl() {
        assertEquals(
            ReleaseVersion.parse("0.10.2"),
            releaseVersionFromDownloadUrl("https://github.com/antoha-ndd/potolki/releases/download/v0.10.2/potolki.apk"),
        )
    }

    @Test fun rejectsUnexpectedReleaseAssetUrls() {
        listOf(
            "https://github.com/other/project/releases/download/v1.2.3/potolki.apk",
            "https://github.com/antoha-ndd/potolki/releases/download/v1.2.3/other.apk",
            "http://github.com/antoha-ndd/potolki/releases/download/v1.2.3/potolki.apk",
            "https://github.com.evil.example/antoha-ndd/potolki/releases/download/v1.2.3/potolki.apk",
            "https://github.com/antoha-ndd/potolki/releases/download/latest/potolki.apk",
        ).forEach { assertNull(releaseVersionFromDownloadUrl(it)) }
    }
}
