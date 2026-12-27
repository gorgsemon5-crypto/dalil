package com.youssefhossam.dalil

import org.json.JSONObject

/** What a release publishes about itself: `update.json`, next to the APK and the patch. */
data class UpdateManifest(
    val version: String,
    val apk: String,
    val sha256: String,
    val patchFrom: String?,
    val patchAsset: String?,
    val patchSha256: String?,
)

object UpdateManifestParser {
    /** Reads update.json. Null when the release did not publish a usable one, so the caller keeps the plain download. */
    fun parse(json: String?): UpdateManifest? {
        if (json.isNullOrBlank()) return null
        return try {
            val o = JSONObject(json)
            val version = o.optString("version").takeIf { it.isNotBlank() } ?: return null
            val apk = o.optString("apk").takeIf { it.isNotBlank() } ?: return null
            val sha = o.optString("sha256").takeIf { it.length == 64 } ?: return null
            val patch = o.optJSONObject("patch")
            UpdateManifest(
                version = version,
                apk = apk,
                sha256 = sha,
                patchFrom = patch?.optString("from")?.takeIf { it.isNotBlank() },
                patchAsset = patch?.optString("asset")?.takeIf { it.isNotBlank() },
                patchSha256 = patch?.optString("sha256")?.takeIf { it.length == 64 },
            )
        } catch (t: Throwable) {
            null
        }
    }

    /**
     * True only when the release carries a patch built from exactly the version installed here.
     * Anything else, including a missing or half-written patch entry, means the full download.
     */
    fun patchFits(manifest: UpdateManifest, installedVersion: String): Boolean =
        manifest.patchFrom != null && manifest.patchAsset != null && manifest.patchSha256 != null &&
            manifest.patchFrom == installedVersion
}
