package dev.floxy.updates

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class ReleaseCheckTest {
    @Test
    fun selectsTheFirstCompatibleApkAndComparesVersionsNumerically() {
        val release = JSONObject("""
            {"tag_name":"v0.10.0","assets":[
                {"name":"update.json"},
                {"name":"Floxy-v0.10.0-arm64-v8a.apk"},
                {"name":"Floxy-v0.10.0-armeabi-v7a.apk"}
            ]}
        """.trimIndent())
        assertEquals(
            ReleaseCheck.Available("v0.10.0", "https://github.com/W0rd3r566/Floxy/releases/download/v0.10.0/Floxy-v0.10.0-arm64-v8a.apk"),
            evaluateRelease(release, "0.9.0", listOf("arm64-v8a", "armeabi-v7a")),
        )
        assertEquals(ReleaseCheck.Current, evaluateRelease(release, "0.10.0", listOf("arm64-v8a")))
        assertEquals(ReleaseCheck.Error, evaluateRelease(release, "0.2.0", listOf("x86_64")))
        assertEquals(ReleaseCheck.NoRelease, evaluateRelease(release.put("prerelease", true), "0.2.0", listOf("arm64-v8a")))
    }
}
