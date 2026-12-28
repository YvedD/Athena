import java.util.Properties
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration
import java.util.Base64

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

val appVersionProperties = Properties().apply {
    file("version.properties").inputStream().use { load(it) }
}
val appBuildNumber = appVersionProperties.getProperty("BUILD_NUMBER").toInt()
val appVersionName = appVersionProperties.getProperty("VERSION_NAME")

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun signingProp(name: String): String? =
    System.getenv(name)?.takeIf { it.isNotBlank() }
        ?: localProperties.getProperty(name)?.takeIf { it.isNotBlank() }

fun runReleaseCommand(command: List<String>) {
    val process = ProcessBuilder(command).redirectErrorStream(true).start()
    val output = process.inputStream.bufferedReader().use { it.readText() }
    val exitCode = process.waitFor()
    if (output.isNotBlank()) logger.lifecycle(output.trimEnd())
    if (exitCode != 0) {
        throw GradleException("Command failed with exit code $exitCode: ${command.first()}")
    }
}

fun captureReleaseCommand(command: List<String>): String {
    val process = ProcessBuilder(command).redirectErrorStream(true).start()
    val output = process.inputStream.bufferedReader().use { it.readText() }
    val exitCode = process.waitFor()
    if (exitCode != 0) {
        throw GradleException("Command failed with exit code $exitCode: ${command.first()}")
    }
    return output.trim()
}

val releaseStoreFile = signingProp("ATHENA_SIGNING_STORE_FILE")
val releaseStorePassword = signingProp("ATHENA_SIGNING_STORE_PASSWORD")
val releaseKeyAlias = signingProp("ATHENA_SIGNING_KEY_ALIAS")
val releaseKeyPassword = signingProp("ATHENA_SIGNING_KEY_PASSWORD")

android {
    namespace = "be.npmiddenkust.athena"
    compileSdk {
        version = release(37)
    }

    signingConfigs {
        create("release") {
            if (!releaseStoreFile.isNullOrBlank()) {
                storeFile = file(releaseStoreFile)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    defaultConfig {
        applicationId = "be.npmiddenkust.athena"
        minSdk = 26
        targetSdk = 37
        versionCode = appBuildNumber
        versionName = appVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        javaCompileOptions {
            annotationProcessorOptions {
                arguments += mapOf("room.schemaLocation" to "$projectDir/schemas")
            }
        }
    }

    buildTypes {
        release {
            if (!releaseStoreFile.isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("release")
            }
            optimization {
                enable = true
            }
        }
    }
    buildFeatures {
        viewBinding = true
        compose = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":composeApp"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.documentfile:documentfile:1.0.1")
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    annotationProcessor(libs.androidx.room.compiler)
    annotationProcessor(libs.kotlin.metadata.jvm)
    implementation("org.osmdroid:osmdroid-android:6.1.20")
    implementation("mil.nga:mgrs:2.1.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}

val uploadReleaseToGitHub = tasks.register("uploadReleaseToGitHub") {
    group = "publishing"
    description = "Upload a verified signed release APK to the Athena GitHub repository"
    notCompatibleWithConfigurationCache(
        "Publishing invokes local tools and updates the version properties file."
    )

    onlyIf {
        val releaseState = tasks.named("assembleRelease").get().state
        releaseState.failure == null && (!releaseState.skipped || releaseState.upToDate)
    }

    doLast {
        if (releaseStoreFile.isNullOrBlank() ||
            releaseStorePassword.isNullOrBlank() ||
            releaseKeyAlias.isNullOrBlank() ||
            releaseKeyPassword.isNullOrBlank()
        ) {
            throw GradleException("Release signing must be configured before publishing.")
        }
        if (!file(releaseStoreFile).isFile) {
            throw GradleException("The configured release keystore does not exist.")
        }

        val apk = layout.buildDirectory.file("outputs/apk/release/app-release.apk").get().asFile
        if (!apk.isFile) {
            throw GradleException("The signed release APK was not produced.")
        }

        val sdkDirectory = localProperties.getProperty("sdk.dir")
            ?.let(::file)
            ?: System.getenv("ANDROID_SDK_ROOT")?.let(::file)
            ?: System.getenv("ANDROID_HOME")?.let(::file)
            ?: throw GradleException("Android SDK location is not configured.")
        val apksigner = sdkDirectory.resolve("build-tools")
            .listFiles()
            .orEmpty()
            .map { it.resolve("lib/apksigner.jar") }
            .filter { it.isFile }
            .maxByOrNull { it.parentFile.parentFile.name }
            ?: throw GradleException("Could not find the Android APK signature verifier.")
        val javaExecutable = File(
            System.getProperty("java.home"),
            "bin${File.separator}java${if (System.getProperty("os.name").startsWith("Windows")) ".exe" else ""}"
        )
        runReleaseCommand(
            listOf(
                javaExecutable.absolutePath,
                "-jar",
                apksigner.absolutePath,
                "verify",
                "--verbose",
                apk.absolutePath
            )
        )

        val uploadApk = file("release/Athena.apk")
        uploadApk.parentFile.mkdirs()
        apk.copyTo(uploadApk, overwrite = true)

        val versionFile = file("version.properties")
        val currentProperties = Properties().apply {
            versionFile.inputStream().use { load(it) }
        }
        if (currentProperties.getProperty("BUILD_NUMBER")?.toIntOrNull() != appBuildNumber) {
            throw GradleException("BUILD_NUMBER changed during the release build; refusing to publish.")
        }
        val buildNumberPattern = Regex("(?m)^BUILD_NUMBER=\\d+$")
        val versionContents = versionFile.readText()
        if (buildNumberPattern.findAll(versionContents).count() != 1) {
            throw GradleException("version.properties must contain exactly one BUILD_NUMBER.")
        }

        val token = captureReleaseCommand(listOf("gh", "auth", "token", "--hostname", "github.com"))
        if (token.isBlank()) {
            throw GradleException("GitHub CLI is not authenticated.")
        }

        val apiBase = "https://api.github.com/repos/YvedD/Athena"
        val client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(30))
            .build()
        fun apiRequest(uri: URI) = HttpRequest.newBuilder(uri)
            .timeout(Duration.ofMinutes(2))
            .header("Accept", "application/vnd.github+json")
            .header("Authorization", "Bearer $token")
            .header("User-Agent", "Athena-Gradle-Publisher")
            .header("X-GitHub-Api-Version", "2022-11-28")
        val releaseTitle = "Athena $appVersionName"
        val releaseTag = "1.03"
        val releaseUri = URI.create("$apiBase/releases/tags/$releaseTag")
        val releaseResponse = client.send(
            apiRequest(releaseUri).GET().build(),
            HttpResponse.BodyHandlers.ofString()
        )
        val releaseBody = when (releaseResponse.statusCode()) {
            200 -> releaseResponse.body()
            404 -> {
                val createRequest = apiRequest(URI.create("$apiBase/releases"))
                    .header("Content-Type", "application/json")
                    .POST(
                        HttpRequest.BodyPublishers.ofString(
                            """{"tag_name":"$releaseTag","name":${groovy.json.JsonOutput.toJson(releaseTitle)},"body":"Signed APK builds for the Athena app updater.","target_commitish":"master","draft":false,"prerelease":false}"""
                        )
                    )
                    .build()
                val createResponse = client.send(
                    createRequest,
                    HttpResponse.BodyHandlers.ofString()
                )
                if (createResponse.statusCode() != 201) {
                    throw GradleException(
                        "Could not create '$releaseTitle' (tag $releaseTag, HTTP ${createResponse.statusCode()})."
                    )
                }
                createResponse.body()
            }
            else -> throw GradleException(
                "Could not check '$releaseTitle' (tag $releaseTag, HTTP ${releaseResponse.statusCode()})."
            )
        }

        val releaseId = Regex("\"id\"\\s*:\\s*(\\d+)")
            .find(releaseBody)
            ?.groupValues
            ?.get(1)
            ?: throw GradleException("GitHub did not return an ID for '$releaseTitle'.")
        val currentReleaseTitle = Regex("\"name\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"")
            .find(releaseBody)
            ?.groupValues
            ?.get(1)
        if (currentReleaseTitle != releaseTitle) {
            val renameRequest = apiRequest(URI.create("$apiBase/releases/$releaseId"))
                .header("Content-Type", "application/json")
                .method(
                    "PATCH",
                    HttpRequest.BodyPublishers.ofString(
                        """{"name":${groovy.json.JsonOutput.toJson(releaseTitle)}}"""
                    )
                )
                .build()
            val renameResponse = client.send(
                renameRequest,
                HttpResponse.BodyHandlers.ofString()
            )
            if (renameResponse.statusCode() != 200) {
                throw GradleException(
                    "Could not set the GitHub release title to '$releaseTitle' (HTTP ${renameResponse.statusCode()})."
                )
            }
            logger.lifecycle("Updated GitHub release title to '$releaseTitle' (tag $releaseTag).")
        }

        val assetName = "Athena $appVersionName build $appBuildNumber.apk"
        val normalizedAssetName = assetName.replace(" ", ".")
        val displayAssetPattern = Regex("^Athena ([0-9]+(?:\\.[0-9]+)*) build (\\d+)\\.apk$")
        val githubAssetPattern = Regex("^Athena\\.([0-9]+(?:\\.[0-9]+)*)\\.build\\.(\\d+)\\.apk$")

        fun fetchAllReleaseAssets(): List<Map<String, Any?>> {
            val slurper = groovy.json.JsonSlurper()
            val all = mutableListOf<Map<String, Any?>>()
            for (page in 1..20) {
                val assetsUri = URI.create("$apiBase/releases/$releaseId/assets?per_page=100&page=$page")
                val assetsResponse = client.send(
                    apiRequest(assetsUri).GET().build(),
                    HttpResponse.BodyHandlers.ofString()
                )
                if (assetsResponse.statusCode() != 200) {
                    throw GradleException(
                        "Could not list assets for '$releaseTitle' (HTTP ${assetsResponse.statusCode()})."
                    )
                }
                @Suppress("UNCHECKED_CAST")
                val pageItems = (slurper.parseText(assetsResponse.body()) as? List<Map<String, Any?>>).orEmpty()
                all += pageItems
                if (pageItems.size < 100) break
            }
            return all
        }

        val existingAssets = fetchAllReleaseAssets()
        val assetAlreadyExists = existingAssets.any { asset ->
            val name = asset["name"] as? String
            val label = asset["label"] as? String
            name == assetName || name == normalizedAssetName ||
                label == assetName || label == normalizedAssetName
        }
        if (assetAlreadyExists) {
            throw GradleException("The asset '$assetName' already exists; BUILD_NUMBER was not changed.")
        }

        val uploadTemplate = Regex("\"upload_url\"\\s*:\\s*\"([^\"]+)\"")
            .find(releaseBody)
            ?.groupValues?.get(1)
            ?.substringBefore("{")
            ?: throw GradleException("GitHub did not return an upload URL for the fixed release.")
        val encodedAssetName = URLEncoder.encode(assetName, StandardCharsets.UTF_8)
            .replace("+", "%20")
        val uploadUri = URI.create("$uploadTemplate?name=$encodedAssetName&label=$encodedAssetName")
        val uploadRequest = apiRequest(uploadUri)
            .header("Content-Type", "application/vnd.android.package-archive")
            .POST(HttpRequest.BodyPublishers.ofFile(uploadApk.toPath()))
            .build()
        val uploadResponse = client.send(
            uploadRequest,
            HttpResponse.BodyHandlers.ofString()
        )
        if (uploadResponse.statusCode() != 201) {
            throw GradleException(
                "GitHub rejected '$assetName' (HTTP ${uploadResponse.statusCode()})."
            )
        }
        logger.lifecycle("Uploaded '$assetName' to '$releaseTitle' (tag $releaseTag).")

        val maxRetainedAssets = 3
        val updatedAssets = fetchAllReleaseAssets()
            .mapNotNull { asset ->
                val id = (asset["id"] as? Number)?.toLong() ?: return@mapNotNull null
                val label = asset["label"] as? String ?: ""
                val name = asset["name"] as? String ?: ""
                val match = displayAssetPattern.matchEntire(label)
                    ?: githubAssetPattern.matchEntire(name)
                    ?: return@mapNotNull null
                val build = match.groupValues[2].toLongOrNull() ?: return@mapNotNull null
                Triple(id, name.ifBlank { label }, build)
            }
            .sortedByDescending { it.third }
        updatedAssets.drop(maxRetainedAssets).forEach { (assetId, oldName, _) ->
            val deleteResponse = client.send(
                apiRequest(URI.create("$apiBase/releases/assets/$assetId")).DELETE().build(),
                HttpResponse.BodyHandlers.ofString()
            )
            if (deleteResponse.statusCode() in 200..299) {
                logger.lifecycle("Removed older release asset '$oldName'.")
            } else {
                logger.warn("Could not remove older release asset '$oldName' (HTTP ${deleteResponse.statusCode()}).")
            }
        }

        versionFile.writeText(
            buildNumberPattern.replaceFirst(versionContents, "BUILD_NUMBER=${appBuildNumber + 1}")
        )
    }
}

tasks.matching { it.name == "assembleRelease" }.configureEach {
    finalizedBy(uploadReleaseToGitHub)
}