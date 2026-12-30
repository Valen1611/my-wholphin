package com.github.damontecres.wholphin.autoupdate

import com.github.damontecres.wholphin.util.Version
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateRulesTest {
    private val version = Version.fromString("v1.1.2-44-gabc1234")

    @Test
    fun replacesOnlyUpstreamUrl() {
        val upstream = "https://api.github.com/repos/damontecres/Wholphin/releases/latest"
        val custom = "http://192.168.1.2/wholphin.json"
        assertEquals(UpdateRules.UPDATE_URL, UpdateRules.fixUpdateUrl(upstream))
        assertEquals(UpdateRules.UPDATE_URL, UpdateRules.fixUpdateUrl(""))
        assertEquals(UpdateRules.UPDATE_URL, UpdateRules.fixUpdateUrl(UpdateRules.UPDATE_URL))
        assertEquals(custom, UpdateRules.fixUpdateUrl(custom))
    }

    @Test
    fun keepsOnlyWantedFile() {
        val file = UpdateRules.fileName(version)
        assertFalse(UpdateRules.isObsolete(file, version))
        assertTrue(UpdateRules.isObsolete("$file.part", version))
        assertTrue(UpdateRules.isObsolete("v1.1.2-43-gfcab8f4a.apk", version))
        assertTrue(UpdateRules.isObsolete(file, null))
    }

    @Test
    fun releaseNamesAreOrderedByCommits() {
        assertTrue(version.isGreaterThan(Version.fromString("1.1.2-43-gfcab8f4a")))
        assertTrue(Version.fromString("v1.1.2-100-gabc1234").isGreaterThan(version))
    }
}
