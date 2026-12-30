package com.github.damontecres.wholphin.autoupdate

import com.github.damontecres.wholphin.util.Version

/**
 * Fork: the decisions of the automatic updates, without Android. See FORK_NOTES.md
 */
object UpdateRules {
    const val UPDATE_URL = "https://api.github.com/repos/Valen1611/my-wholphin/releases/latest"

    private const val UPSTREAM_UPDATE_URL =
        "https://api.github.com/repos/damontecres/Wholphin/releases/latest"

    private const val FILE_SUFFIX = ".apk"

    /** Upstream's releases have another signature, so they could never be installed over this app */
    fun fixUpdateUrl(url: String): String = if (url.isBlank() || url.trim() == UPSTREAM_UPDATE_URL) UPDATE_URL else url

    fun fileName(version: Version): String = "$version$FILE_SUFFIX"

    /** Whether a downloaded file can be deleted: anything but the APK of [wanted] */
    fun isObsolete(
        fileName: String,
        wanted: Version?,
    ): Boolean = wanted == null || fileName != fileName(wanted)
}
