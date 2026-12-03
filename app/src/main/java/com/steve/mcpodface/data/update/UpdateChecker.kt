package com.steve.mcpodface.data.update

import com.steve.mcpodface.BuildConfig
import com.steve.mcpodface.core.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton

/** A published release, as `version.json` beside the APK in the latest GitHub Release describes it. */
@Serializable
data class AppRelease(
    val versionCode: Int,
    val versionName: String = "",
    val apkUrl: String = "",
    val notes: String = "",
)

/**
 * Checks for a newer sideloaded version at most once a day (per app run), from the latest GitHub
 * Release's `version.json` (scripts/release.sh uploads it). Release builds only: the Dev app is a
 * different package, so it is never "updated" by the release APK. There is no in-app installer: the
 * Download button opens [AppRelease.apkUrl] in the browser and Android installs it over this app.
 */
@Singleton
class UpdateChecker @Inject constructor(
    private val client: OkHttpClient,
    private val clock: Clock,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private var lastCheck = 0L
    private var last: AppRelease? = null

    /** The newer release, or null if up to date, a dev build, offline, or [dismissedVersionCode]. */
    suspend fun newerRelease(dismissedVersionCode: Int): AppRelease? {
        if (!BuildConfig.UPDATE_CHECK) return null
        val now = clock.now()
        if (last == null || now - lastCheck > DAY_MS) {
            last = fetch()
            lastCheck = now
        }
        return last?.takeIf { isNewer(it, BuildConfig.VERSION_CODE, dismissedVersionCode) }
    }

    private suspend fun fetch(): AppRelease? = withContext(Dispatchers.IO) {
        runCatching {
            client.newCall(Request.Builder().url(VERSION_URL).build()).execute().use { r ->
                if (!r.isSuccessful) null else parse(r.body.string())
            }
        }.getOrNull()
    }

    companion object {
        private const val DAY_MS = 24L * 60 * 60 * 1000

        /** Always the newest release's files: share [APK_URL] to install, [VERSION_URL] to check. */
        const val LATEST_DOWNLOAD = "https://github.com/stevesutt89-web/mcpodface/releases/latest/download/"
        const val APK_URL = LATEST_DOWNLOAD + "McPodface.apk"
        const val VERSION_URL = LATEST_DOWNLOAD + "version.json"

        private val parser = Json { ignoreUnknownKeys = true }

        fun parse(body: String): AppRelease? = runCatching { parser.decodeFromString(AppRelease.serializer(), body) }.getOrNull()

        fun isNewer(release: AppRelease, installed: Int, dismissed: Int): Boolean =
            release.versionCode > installed && release.versionCode != dismissed && release.apkUrl.isNotBlank()
    }
}
