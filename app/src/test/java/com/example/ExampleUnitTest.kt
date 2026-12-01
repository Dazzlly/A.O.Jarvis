package com.example

import com.example.cloud.FirebaseRuntimeConfig
import com.example.data.normalizeSupportedGeminiModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun addition_isCorrect() {
        assertEquals(4, 2 + 2)
    }

    @Test
    fun detectsSha1RegisteredUnderWrongFirebasePackage() {
        val rawOtherPackages =
            "com.aistudio.openjarvis.vk=BF:28:7D:77:56:66:C0:C2:8E:B8:64:09:86:87:E2:B6:15:74:4D:80"
        val parsedMap = FirebaseRuntimeConfig.parseOtherPackageSha1Map(rawOtherPackages)

        val wrongPkg = FirebaseRuntimeConfig.findWrongPackageForSha1(
            apkSha1 = "bf287d775666c0c28eb864098687e2b615744d80",
            otherPackageSha1s = parsedMap
        )
        assertEquals("com.aistudio.openjarvis.vk", wrongPkg)

        val noMatch = FirebaseRuntimeConfig.findWrongPackageForSha1(
            apkSha1 = "41:30:76:9F:F5:34:34:07:2D:62:A0:32:C1:25:0B:08:7A:80:3B:2A",
            otherPackageSha1s = parsedMap
        )
        assertNull(noMatch)
    }

    @Test
    fun normalizesSha1AndLegacyGeminiModels() {
        assertEquals(
            "BF:28:7D:77:56:66:C0:C2:8E:B8:64:09:86:87:E2:B6:15:74:4D:80",
            FirebaseRuntimeConfig.normalizeSha1("bf287d775666c0c28eb864098687e2b615744d80")
        )
        assertEquals("gemini-3.8-flash", normalizeSupportedGeminiModel("gemini-2.0-flash"))
        assertEquals("gemini-3.8-flash", normalizeSupportedGeminiModel("gemini-2.5-flash"))
        assertEquals("gemini-3.8-flash", normalizeSupportedGeminiModel("gemini-1.5-pro"))
        assertEquals("gemini-3.8-flash", normalizeSupportedGeminiModel(""))
        assertEquals("gemini-4-argon", normalizeSupportedGeminiModel("gemini-4-argon"))
    }
}
