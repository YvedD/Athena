package be.npmiddenkust.athena

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.pm.PackageInfoCompat
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

internal data class AvailableAppUpdate(
    val versionName: String,
    val buildNumber: Long,
    val downloadUrl: String,
    val sha256: String?
)

internal object AppUpdateManager {
    private const val RELEASE_API =
        "https://api.github.com/repos/YvedD/Athena/releases/tags/1.03"
    private const val APK_NAME = "Athena.apk"
    private val displayAssetPattern =
        Regex("^Athena ([0-9]+(?:\\.[0-9]+)*) build (\\d+)\\.apk$")
    private val githubAssetPattern =
        Regex("^Athena\\.([0-9]+(?:\\.[0-9]+)*)\\.build\\.(\\d+)\\.apk$")
    private const val CHECK_INTERVAL_MS = 60 * 60 * 1000L

    fun checkForUpdate(context: Context, force: Boolean = false): AvailableAppUpdate? {
        val preferences = context.getSharedPreferences("app_updates", Context.MODE_PRIVATE)
        val lastCheck = preferences.getLong("last_check", 0L)
        if (!force && System.currentTimeMillis() - lastCheck < CHECK_INTERVAL_MS) return null

        val response = withConnection(RELEASE_API) { connection ->
            val statusCode = connection.responseCode
            if (statusCode !in 200..299) {
                throw IllegalStateException("GitHub updatecontrole mislukt (HTTP $statusCode)")
            }
            connection.inputStream.bufferedReader().use { it.readText() }
        }
        preferences.edit().putLong("last_check", System.currentTimeMillis()).apply()

        val release = JSONObject(response)
        val latestAsset = release.getJSONArray("assets")
            .let { assets ->
                (0 until assets.length())
                    .map { assets.getJSONObject(it) }
                    .mapNotNull { asset ->
                        val match = displayAssetPattern.matchEntire(asset.optString("label"))
                            ?: githubAssetPattern.matchEntire(asset.optString("name"))
                            ?: return@mapNotNull null
                        val versionName = match.groupValues[1]
                        val buildNumber = match.groupValues[2].toLongOrNull()
                            ?: return@mapNotNull null
                        Triple(asset, versionName, buildNumber)
                    }
            }
            .maxByOrNull { it.third }
            ?: return null
        val (apk, versionName, buildNumber) = latestAsset

        val installedVersion = PackageInfoCompat.getLongVersionCode(
            context.packageManager.getPackageInfo(context.packageName, 0)
        )
        if (buildNumber <= installedVersion) return null
        val digest = apk.optString("digest").removePrefix("sha256:")
            .takeIf { it.matches(Regex("(?i)[0-9a-f]{64}")) }

        return AvailableAppUpdate(
            versionName = versionName,
            buildNumber = buildNumber,
            downloadUrl = apk.getString("browser_download_url"),
            sha256 = digest
        )
    }

    fun downloadApk(context: Context, update: AvailableAppUpdate): File {
        val updateDirectory = File(context.cacheDir, "updates")
        if (!updateDirectory.exists() && !updateDirectory.mkdirs()) {
            throw IllegalStateException("Kan de update niet opslaan")
        }
        val apkFile = File(updateDirectory, APK_NAME)
        val partialFile = File(updateDirectory, "$APK_NAME.part")
        val digest = MessageDigest.getInstance("SHA-256")
        try {
            withConnection(update.downloadUrl) { connection ->
                val statusCode = connection.responseCode
                if (statusCode !in 200..299) {
                    throw IllegalStateException("APK-download mislukt (HTTP $statusCode)")
                }
                connection.inputStream.use { input ->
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

            val packageInfo = context.packageManager.getPackageArchiveInfo(partialFile.absolutePath, 0)
                ?: throw IllegalStateException("Het gedownloade bestand is geen geldige APK")
            if (packageInfo.packageName != context.packageName ||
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

    fun canInstallPackages(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun installSourceSettingsIntent(context: Context): Intent =
        Intent(
            android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        )

    private inline fun <T> withConnection(url: String, action: (HttpURLConnection) -> T): T {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "Athena-Android")
            setRequestProperty("Accept", "application/vnd.github+json")
        }
        return try {
            action(connection)
        } finally {
            connection.disconnect()
        }
    }
}
