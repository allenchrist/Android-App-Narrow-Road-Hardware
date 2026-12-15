package com.example.smartvehicledashboard.update

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseParserTest {

    private fun release(tag: String, vararg assets: String, draft: Boolean = false) = JSONObject(
        """
        {"tag_name":"$tag","name":"Drive Pulse 2.0.105","body":"Fix the map","draft":$draft,"prerelease":false,
         "assets":[${assets.joinToString(",") { """{"name":"$it","size":1234,"browser_download_url":"https://example.com/$it"}""" }}]}
        """.trimIndent()
    )

    @Test
    fun aNewerBuildIsFound() {
        val info = ReleaseParser.parse(release("build-105", "DrivePulse.apk"), currentVersion = 104, apkName = "DrivePulse.apk")!!
        assertEquals(105, info.versionCode)
        assertEquals("Drive Pulse 2.0.105", info.title)
        assertEquals("Fix the map", info.notes)
        assertEquals("https://example.com/DrivePulse.apk", info.apkUrl)
        assertEquals(1234L, info.apkBytes)
    }

    @Test
    fun theSameOrOlderBuildIsNotAnUpdate() {
        assertNull(ReleaseParser.parse(release("build-105", "DrivePulse.apk"), 105, "DrivePulse.apk"))
        assertNull(ReleaseParser.parse(release("build-90", "DrivePulse.apk"), 105, "DrivePulse.apk"))
    }

    @Test
    fun theNamedApkIsPreferred() {
        val info = ReleaseParser.parse(release("build-110", "other.apk", "DrivePulse.apk"), 105, "DrivePulse.apk")!!
        assertEquals("https://example.com/DrivePulse.apk", info.apkUrl)
    }

    @Test
    fun noApkOrDraftIsNoUpdate() {
        assertNull(ReleaseParser.parse(release("build-110", "notes.txt"), 105, "DrivePulse.apk"))
        assertNull(ReleaseParser.parse(release("build-110", "DrivePulse.apk", draft = true), 105, "DrivePulse.apk"))
    }

    @Test
    fun versionComesFromTheTag() {
        assertEquals(123, ReleaseParser.versionOf("build-123"))
        assertEquals(7, ReleaseParser.versionOf("v7"))
        assertNull(ReleaseParser.versionOf("latest"))
    }
}
