#!/usr/bin/env python3
"""Publish the metadata the in-app updater reads, and the patch from the previous release.

Runs in the release workflow after the APK is built:

    python3 tools/release_update.py android/Dalil.apk android/Dalil.apk.sha256 android

Writes, next to the APK:
    update.json                      version, APK name, SHA-256, and the patch entry when there is one
    patch-<from>-to-<to>.bin         the delta from the newest published release to this build
    patch-<from>-to-<to>.bin.sha256  its checksum

Nothing here fails the release: when there is no previous APK to compare against, or the download
fails, the release simply ships without a patch and the app keeps using the full APK.
"""
import hashlib
import json
import os
import re
import subprocess
import sys
import urllib.request

HERE = os.path.dirname(os.path.abspath(__file__))
# How many published versions get a delta. Two keeps recent users on a small download.
MAX_PATCH_BASES = 2
GRADLE = os.path.join(HERE, "..", "android", "app", "build.gradle.kts")


def version_name():
    text = open(GRADLE, encoding="utf-8").read()
    m = re.search(r'versionName\s*=\s*"([^"]+)"', text)
    return m.group(1) if m else ""


def api(url, token, raw=False):
    req = urllib.request.Request(url, headers={
        "Authorization": "Bearer " + token,
        "Accept": "application/octet-stream" if raw else "application/vnd.github+json",
        "User-Agent": "dalil-release",
    })
    with urllib.request.urlopen(req, timeout=120) as r:
        return r.read() if raw else json.loads(r.read() or b"{}")


def main():
    apk_path, sha_path, out_dir = sys.argv[1], sys.argv[2], sys.argv[3]
    token = os.environ.get("GITHUB_TOKEN", "")
    repo = os.environ.get("GITHUB_REPOSITORY", "")
    tag = os.environ.get("TAG", "").lstrip("v")
    version = tag or version_name()

    apk_sha = hashlib.sha256(open(apk_path, "rb").read()).hexdigest()
    manifest = {"version": version, "apk": os.path.basename(apk_path), "sha256": apk_sha}

    patches = []
    if token and repo:
        try:
            releases = api("https://api.github.com/repos/%s/releases?per_page=20" % repo, token)
            bases = []
            for rel in releases:
                if rel.get("draft") or rel.get("tag_name", "").lstrip("v") == version:
                    continue
                assets = {a["name"]: a for a in rel.get("assets", [])}
                if "Dalil.apk" in assets:
                    bases.append((rel, assets["Dalil.apk"]))
                if len(bases) >= MAX_PATCH_BASES:
                    break
            for rel, asset in bases:
                from_tag = rel["tag_name"].lstrip("v")
                old_apk = os.path.join(out_dir, "previous-%s.apk" % from_tag)
                data = api(asset["url"], token, raw=True)
                open(old_apk, "wb").write(data)
                patch_name = "patch-%s-to-%s.bin" % (from_tag, version)
                patch_path = os.path.join(out_dir, patch_name)
                try:
                    subprocess.run([sys.executable, os.path.join(HERE, "make_patch.py"),
                                    old_apk, apk_path, patch_path], check=True)
                    # Prove the patch rebuilds this APK before publishing it.
                    check_path = os.path.join(out_dir, "rebuilt-check-%s.apk" % from_tag)
                    digest = subprocess.run([sys.executable, "-c",
                                             "import sys;sys.path.insert(0,%r);import make_patch;"
                                             "print(make_patch.apply_patch(*sys.argv[1:4]))" % HERE,
                                             old_apk, patch_path, check_path],
                                            check=True, capture_output=True, text=True).stdout.strip()
                    if digest != apk_sha:
                        raise RuntimeError("patch from %s rebuilt %s, expected %s" % (from_tag, digest, apk_sha))
                    os.remove(check_path)
                    # A patch that saves nothing is not worth the extra step.
                    if os.path.getsize(patch_path) > 0.6 * os.path.getsize(apk_path):
                        raise RuntimeError("patch from %s is %.0f%% of the APK" % (
                            from_tag, 100.0 * os.path.getsize(patch_path) / os.path.getsize(apk_path)))
                    patch_sha = hashlib.sha256(open(patch_path, "rb").read()).hexdigest()
                    open(patch_path + ".sha256", "w").write("%s  %s\n" % (patch_sha, patch_name))
                    patches.append({
                        "from": from_tag,
                        "asset": patch_name,
                        "sha256": patch_sha,
                        "size": os.path.getsize(patch_path),
                    })
                    print("patch: %s %d bytes (%.1f%% of the %d byte APK)" % (
                        patch_name, os.path.getsize(patch_path),
                        100.0 * os.path.getsize(patch_path) / os.path.getsize(apk_path),
                        os.path.getsize(apk_path)))
                except Exception as exc:  # one bad base must not lose the others
                    print("patch from %s skipped: %s" % (from_tag, exc))
                    if os.path.exists(patch_path):
                        os.remove(patch_path)
                finally:
                    if os.path.exists(old_apk):
                        os.remove(old_apk)
        except Exception as exc:  # a missing patch must never break the release
            print("patches skipped: %s" % exc)

    if patches:
        manifest["patches"] = patches
        # Older app versions only understand the single newest patch entry.
        manifest["patch"] = patches[0]

    open(os.path.join(out_dir, "update.json"), "w").write(json.dumps(manifest, indent=2) + "\n")
    print("update.json:", json.dumps(manifest))


if __name__ == "__main__":
    main()
