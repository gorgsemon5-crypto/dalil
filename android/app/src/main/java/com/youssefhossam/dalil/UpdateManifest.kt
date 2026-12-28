package com.youssefhossam.dalil

import org.json.JSONObject

/** One delta built from a specific installed version. */
data class PatchEntry(val from: String, val asset: String, val sha256: String)

/** What a release publishes about itself: `update.json`, next to the APK and the patches. */
data class UpdateManifest(
    val version: String,
    val apk: String,
    val sha256: String,
    val patches: List<PatchEntry>,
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
            // Newer releases list one patch per base version; older ones carry a single "patch".
            val entries = ArrayList<PatchEntry>()
            o.optJSONArray("patches")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val e = arr.optJSONObject(i) ?: continue
                    val from = e.optString("from").takeIf { it.isNotBlank() } ?: continue
                    val asset = e.optString("asset").takeIf { it.isNotBlank() } ?: continue
                    val sha = e.optString("sha256").takeIf { it.length == 64 } ?: continue
                    entries += PatchEntry(from, asset, sha)
                }
            }
            o.optJSONObject("patch")?.let { e ->
                val from = e.optString("from").takeIf { it.isNotBlank() }
                val asset = e.optString("asset").takeIf { it.isNotBlank() }
                val sha = e.optString("sha256").takeIf { it.length == 64 }
                if (from != null && asset != null && sha != null && entries.none { it.from == from }) {
                    entries += PatchEntry(from, asset, sha)
                }
            }
            UpdateManifest(version = version, apk = apk, sha256 = sha, patches = entries)
        } catch (t: Throwable) {
            null
        }
    }

    /** The patch built from exactly the version installed here, or null when the release has none. */
    fun patchFor(manifest: UpdateManifest, installedVersion: String): PatchEntry? =
        manifest.patches.firstOrNull { it.from == installedVersion }
}
