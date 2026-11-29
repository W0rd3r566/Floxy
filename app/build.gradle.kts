import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Properties
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose)
}

val xrayVersion = "26.11.9"
val xrayArchiveSha256 = "1b1aa12124a7112af983a6cea74c77f27aadc6b650acf3c5a57019619ba9fa48"
val xrayArchiveUrl = "https://github.com/XTLS/libXray/releases/download/v$xrayVersion/libxray-android.zip"
val localXrayArchive = providers.gradleProperty("floxy.xrayArchive")
val xrayAar = layout.buildDirectory.file("native/libXray-$xrayVersion.aar")

val prepareXray = tasks.register("prepareXray") {
    inputs.property("url", xrayArchiveUrl)
    inputs.property("sha256", xrayArchiveSha256)
    localXrayArchive.orNull?.let { inputs.file(it) }
    outputs.file(xrayAar)
    doLast {
        val archive = temporaryDir.resolve("libxray.zip")
        val localArchive = localXrayArchive.orNull
        if (localArchive != null) {
            file(localArchive).copyTo(archive, overwrite = true)
        } else {
            val connection = URI(xrayArchiveUrl).toURL().openConnection().apply {
                connectTimeout = 30_000
                readTimeout = 120_000
            }
            connection.getInputStream().use { input ->
                archive.outputStream().use { output -> input.copyTo(output) }
            }
        }
        val digest = MessageDigest.getInstance("SHA-256")
        archive.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            var count = input.read(buffer)
            while (count != -1) {
                digest.update(buffer, 0, count)
                count = input.read(buffer)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        check(actual == xrayArchiveSha256) { "Unexpected SHA-256 for libXray $xrayVersion" }
        val target = xrayAar.get().asFile
        target.parentFile.mkdirs()
        ZipFile(archive).use { zip ->
            val entry = checkNotNull(zip.getEntry("libxray-android/libXray.aar")) { "libXray AAR is missing" }
            zip.getInputStream(entry).use { input ->
                Files.copy(input, target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }
        archive.delete()
    }
}

val appVersion = Properties().apply {
    rootProject.file("version.properties").inputStream().use { load(it) }
}
val releaseKeystore = providers.environmentVariable("FLOXY_RELEASE_KEYSTORE").orNull
val releasePassword = providers.environmentVariable("FLOXY_RELEASE_PASSWORD").orNull
check((releaseKeystore == null) == (releasePassword == null)) {
    "Set both FLOXY_RELEASE_KEYSTORE and FLOXY_RELEASE_PASSWORD to sign a release."
}

android {
    namespace = "dev.floxy"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "dev.floxy.android"
        minSdk = 26
        targetSdk = 37
        versionCode = providers.gradleProperty("floxy.testVersionCode").orNull?.toInt()
            ?: appVersion.getProperty("versionCode").toInt()
        versionName = appVersion.getProperty("versionName")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    if (releaseKeystore != null) {
        val stableKey = signingConfigs.create("floxyRelease") {
            storeFile = file(releaseKeystore)
            storeType = "PKCS12"
            storePassword = releasePassword
            keyAlias = "floxy"
            keyPassword = releasePassword
        }
        buildTypes.getByName("release").signingConfig = stableKey
    }

    buildTypes.getByName("debug").applicationIdSuffix = ".debug"

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64", "x86")
            isUniversalApk = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(project(":data"))
    implementation(files(xrayAar).builtBy(prepareXray))
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.coroutines)
    implementation(libs.work)
    implementation(libs.zxing)
    androidTestImplementation(libs.android.test.runner)
    testImplementation(libs.junit)
    testImplementation(libs.json)
}
