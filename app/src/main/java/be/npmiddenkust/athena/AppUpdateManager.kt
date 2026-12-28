package be.npmiddenkust.athena

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.pm.PackageInfoCompat
import okhttp3.CacheControl
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

internal data class AvailableAppUpdate(
    val versionName: String,
    val buildNumber: Long,
    val downloadUrl: String,
    val sha256: String?
)

internal data class ReleaseAsset(
    val name: String,
    val label: String,
    val downloadUrl: String,
    val digest: String?
)

internal sealed interface UpdateCheckResult {
    data class Available(val update: AvailableAppUpdate) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data object Skipped : UpdateCheckResult
}

internal object AppUpdateManager {
    private const val API_BASE = "https://api.github.com/repos/YvedD/Athena"
    private const val RELEASE_API = "$API_BASE/releases/tags/1.03"
    private const val ASSETS_PAGE_SIZE = 100
    private const val MAX_ASSET_PAGES = 20
    private const val APK_NAME = "Athena.apk"
    private val displayAssetPattern =
        Regex("^Athena ([0-9]+(?:\\.[0-9]+)*) build (\\d+)\\.apk$")
    private val githubAssetPattern =
        Regex("^Athena\\.([0-9]+(?:\\.[0-9]+)*)\\.build\\.(\\d+)\\.apk$")
    private val sha256Pattern = Regex("(?i)[0-9a-f]{64}")
    private const val CHECK_INTERVAL_MS = 60 * 60 * 1000L

    fun checkForUpdate(context: Context, force: Boolean = false): UpdateCheckResult {
        val appContext = context.applicationContext
        val preferences = appContext.getSharedPreferences("app_updates", Context.MODE_PRIVATE)
        val lastCheck = preferences.getLong("last_check", 0L)
        if (!force && System.currentTimeMillis() - lastCheck < CHECK_INTERVAL_MS) {
            return UpdateCheckResult.Skipped
        }

        val response = fetchGitHubJson(appContext, RELEASE_API)
        val release = JSONObject(response)
        val assets = collectReleaseAssets(appContext, release).map { it.toReleaseAsset() }
        preferences.edit().putLong("last_check", System.currentTimeMillis()).apply()

        val installedVersion = PackageInfoCompat.getLongVersionCode(
            appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        )
        val latestUpdate = selectLatestUpdate(assets, installedVersion)
            ?: return UpdateCheckResult.UpToDate

        return UpdateCheckResult.Available(latestUpdate)
    }

    internal fun selectLatestUpdate(
        assets: List<ReleaseAsset>,
        installedVersion: Long
    ): AvailableAppUpdate? {
        val latestAsset = assets
            .mapNotNull { asset ->
                val match = displayAssetPattern.matchEntire(asset.label)
                    ?: githubAssetPattern.matchEntire(asset.name)
                    ?: return@mapNotNull null
                val versionName = match.groupValues[1]
                val buildNumber = match.groupValues[2].toLongOrNull()
                    ?: return@mapNotNull null
                Triple(asset, versionName, buildNumber)
            }
            .maxByOrNull { it.third }
            ?: return null
        val (apk, versionName, buildNumber) = latestAsset
        if (buildNumber <= installedVersion) return null

        if (apk.downloadUrl.isBlank()) return null

        val digest = apk.digest
            ?.removePrefix("sha256:")
            ?.takeIf { it.matches(sha256Pattern) }

        return AvailableAppUpdate(
            versionName = versionName,
            buildNumber = buildNumber,
            downloadUrl = apk.downloadUrl,
            sha256 = digest
        )
    }

    private fun JSONObject.toReleaseAsset(): ReleaseAsset =
        ReleaseAsset(
            name = optString("name"),
            label = optString("label"),
            downloadUrl = optString("browser_download_url"),
            digest = optString("digest").takeIf { it.isNotBlank() }
        )

    private fun collectReleaseAssets(context: Context, release: JSONObject): List<JSONObject> {
        val inlineAssets = release.optJSONArray("assets").toObjectList()
        val releaseId = release.optLong("id", -1L)
        if (inlineAssets.size < ASSETS_PAGE_SIZE || releaseId <= 0L) {
            return inlineAssets
        }

        val allAssets = mutableListOf<JSONObject>()
        for (page in 1..MAX_ASSET_PAGES) {
            val pageUrl = "$API_BASE/releases/$releaseId/assets?per_page=$ASSETS_PAGE_SIZE&page=$page"
            val pageAssets = JSONArray(fetchGitHubJson(context, pageUrl)).toObjectList()
            allAssets += pageAssets
            if (pageAssets.size < ASSETS_PAGE_SIZE) break
        }
        return allAssets.ifEmpty { inlineAssets }
    }

    private fun JSONArray?.toObjectList(): List<JSONObject> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optJSONObject(it) }
    }

    fun downloadApk(context: Context, update: AvailableAppUpdate): File {
        val appContext = context.applicationContext
        val updateDirectory = File(appContext.cacheDir, "updates")
        if (!updateDirectory.exists() && !updateDirectory.mkdirs()) {
            throw IllegalStateException("Kan de update niet opslaan")
        }
        val apkFile = File(updateDirectory, APK_NAME)
        val partialFile = File(updateDirectory, "$APK_NAME.part")
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            val client = AndroidOkHttpClient.clientFor(
                context = appContext,
                readTimeoutSeconds = 60L,
                callTimeoutSeconds = 0L,
                connectTimeoutSeconds = 15L
            )
            val request = Request.Builder()
                .url(update.downloadUrl)
                .header("User-Agent", "Athena-Android")
                .header("Accept", "application/octet-stream")
                .cacheControl(CacheControl.Builder().noStore().build())
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("APK-download mislukt (HTTP ${response.code})")
                }
                val body = response.body
                    ?: throw IllegalStateException("APK-download gaf geen bestand terug")
                body.byteStream().use { input ->
                    partialFile.outputStream().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                        }
                    }
                }
            }

            val downloadedDigest = digest.digest().joinToString("") {
                "%02x".format(it.toInt() and 0xff)
            }
            if (update.sha256 != null && !downloadedDigest.equals(update.sha256, ignoreCase = true)) {
                throw IllegalStateException("De gedownloade APK kon niet worden gecontroleerd")
            }

            val packageInfo = appContext.packageManager.getPackageArchiveInfo(partialFile.absolutePath, 0)
                ?: throw IllegalStateException("Het gedownloade bestand is geen geldige APK")
            if (packageInfo.packageName != appContext.packageName ||
                PackageInfoCompat.getLongVersionCode(packageInfo) != update.buildNumber
            ) {
                throw IllegalStateException("De gedownloade APK heeft een onverwachte app-versie")
            }
            if (apkFile.exists() && !apkFile.delete()) {
                throw IllegalStateException("Kan een vorige update niet vervangen")
            }
            if (!partialFile.renameTo(apkFile)) {
                throw IllegalStateException("Kan de gedownloade update niet opslaan")
            }
            return apkFile
        } catch (error: Exception) {
            partialFile.delete()
            throw error
        }
    }

    fun cleanupDownloadedApk(context: Context) {
        val updateDirectory = File(context.applicationContext.cacheDir, "updates")
        File(updateDirectory, APK_NAME).delete()
        File(updateDirectory, "$APK_NAME.part").delete()
    }

    fun canInstallPackages(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun installSourceSettingsIntent(context: Context): Intent =
        Intent(
            android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        )

    private fun fetchGitHubJson(context: Context, url: String): String {
        val client = AndroidOkHttpClient.clientFor(
            context = context,
            readTimeoutSeconds = 30L,
            callTimeoutSeconds = 45L,
            connectTimeoutSeconds = 15L
        )
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Athena-Android")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("GitHub updatecontrole mislukt (HTTP ${response.code})")
            }
            return response.body?.string()
                ?: throw IllegalStateException("GitHub updatecontrole gaf geen antwoord")
        }
    }
}
