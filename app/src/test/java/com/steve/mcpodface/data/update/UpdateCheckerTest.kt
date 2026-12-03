package com.steve.mcpodface.data.update

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class UpdateCheckerTest {
    private val release = AppRelease(versionCode = 10100, versionName = "1.1.0", apkUrl = UpdateChecker.APK_URL)

    @Test fun newerReleaseIsOffered() =
        assertThat(UpdateChecker.isNewer(release, installed = 10000, dismissed = 0)).isTrue()

    @Test fun sameOrOlderIsNot() {
        assertThat(UpdateChecker.isNewer(release, installed = 10100, dismissed = 0)).isFalse()
        assertThat(UpdateChecker.isNewer(release, installed = 10200, dismissed = 0)).isFalse()
    }

    @Test fun dismissedReleaseIsNot() =
        assertThat(UpdateChecker.isNewer(release, installed = 10000, dismissed = 10100)).isFalse()

    @Test fun releaseWithoutALinkIsNot() =
        assertThat(UpdateChecker.isNewer(release.copy(apkUrl = ""), installed = 10000, dismissed = 0)).isFalse()

    @Test fun parsesVersionJsonFromReleaseScript() {
        val body = """{"versionCode": 10001, "versionName": "1.0.1", "apkUrl": "${UpdateChecker.APK_URL}", "notes": "Fixes", "extra": 1}"""
        assertThat(UpdateChecker.parse(body)).isEqualTo(AppRelease(10001, "1.0.1", UpdateChecker.APK_URL, "Fixes"))
        assertThat(UpdateChecker.parse("<html>not found</html>")).isNull()
    }
}
