import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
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

android {
    namespace = "dev.floxy"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "dev.floxy.android"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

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

    buildFeatures { compose = true }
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
