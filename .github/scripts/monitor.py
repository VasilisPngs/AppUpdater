#!/usr/bin/env python3
import argparse
import concurrent.futures
from datetime import datetime, timedelta
import hashlib
import json
import os
import re
import subprocess
import sys
import tomllib
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET

OWNER = "VasilisPngs"
ANDROID_REPOS = [
    ("AppUpdater", "appupdater"),
    ("Adblock", "adblock"),
    ("VideoPlayer", "videoplayer"),
]
AGENTS_REPOS = ["AppUpdater", "Adblock", "VideoPlayer", "AdblockDNS", "GymTracker", "News"]

GOOGLE_MAVEN = "https://dl.google.com/dl/android/maven2"
MAVEN_CENTRAL = "https://repo1.maven.org/maven2"
SDK_REPO_XML = "https://dl.google.com/android/repository/repository2-3.xml"
GOOGLE_APIS_XML = "https://dl.google.com/android/repository/sys-img/google_apis/sys-img2-3.xml"
GOOGLE_TV_XML = "https://dl.google.com/android/repository/sys-img/google-tv/sys-img2-3.xml"
CORRETTO_INDEX_URL = "https://corretto.github.io/corretto-downloads/latest_links/indexmap_with_checksum.json"
OSV_BATCH_URL = "https://api.osv.dev/v1/querybatch"
OSV_VULN_URL = "https://api.osv.dev/v1/vulns/{}"
OSV_ID_RE = re.compile(r"^[A-Za-z0-9._-]+$")

ISSUE_TITLE = "Android maintenance report"
ISSUE_LABEL = "maintenance"

EXTRA_WATCH = [
    ("androidx.compose.material3", "material3", GOOGLE_MAVEN),
    ("androidx.media3", "media3-ui-compose-material3", GOOGLE_MAVEN),
    ("com.google.android.material", "material", GOOGLE_MAVEN),
    ("com.android.tools", "sdklib", GOOGLE_MAVEN),
]

VERSION_TO_COORD = {
    "agp": ("com.android.tools.build", "gradle", GOOGLE_MAVEN),
    "kotlin": ("org.jetbrains.kotlin", "kotlin-stdlib", MAVEN_CENTRAL),
    "ksp": ("com.google.devtools.ksp", "symbol-processing-api", MAVEN_CENTRAL),
    "composeBom": ("androidx.compose", "compose-bom", GOOGLE_MAVEN),
    "activityCompose": ("androidx.activity", "activity-compose", GOOGLE_MAVEN),
    "browser": ("androidx.browser", "browser", GOOGLE_MAVEN),
    "navigation3": ("androidx.navigation3", "navigation3-runtime", GOOGLE_MAVEN),
    "navigationEvent": ("androidx.navigationevent", "navigationevent-compose", GOOGLE_MAVEN),
    "lifecycle": ("androidx.lifecycle", "lifecycle-runtime-compose", GOOGLE_MAVEN),
    "datastore": ("androidx.datastore", "datastore-preferences", GOOGLE_MAVEN),
    "room3": ("androidx.room3", "room3-runtime", GOOGLE_MAVEN),
    "sqlite": ("androidx.sqlite", "sqlite-framework", GOOGLE_MAVEN),
    "media3": ("androidx.media3", "media3-exoplayer", GOOGLE_MAVEN),
    "chardet4j": ("com.sigpwned", "chardet4j", MAVEN_CENTRAL),
    "guava": ("com.google.guava", "guava", MAVEN_CENTRAL),
    "okhttp": ("com.squareup.okhttp3", "okhttp", MAVEN_CENTRAL),
    "kotlinxCoroutines": ("org.jetbrains.kotlinx", "kotlinx-coroutines-android", MAVEN_CENTRAL),
    "kotlinxSerialization": ("org.jetbrains.kotlinx", "kotlinx-serialization-core", MAVEN_CENTRAL),
    "gplayapi": ("com.auroraoss", "gplayapi", MAVEN_CENTRAL),
    "junit4": ("junit", "junit", MAVEN_CENTRAL),
    "robolectric": ("org.robolectric", "robolectric", MAVEN_CENTRAL),
    "benchmark": ("androidx.benchmark", "benchmark-macro-junit4", GOOGLE_MAVEN),
    "profileinstaller": ("androidx.profileinstaller", "profileinstaller", GOOGLE_MAVEN),
    "uiautomator": ("androidx.test.uiautomator", "uiautomator", GOOGLE_MAVEN),
    "androidxTestRunner": ("androidx.test", "runner", GOOGLE_MAVEN),
}

BASE_HEADERS = {"User-Agent": "vasilispngs-android-monitor/1.0"}


def github_headers() -> dict[str, str]:
    headers = dict(BASE_HEADERS)
    headers["Accept"] = "application/vnd.github+json"
    token = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN")
    if token:
        headers["Authorization"] = f"Bearer {token}"
    return headers


def fetch_text(url: str, timeout: int = 20, extra_headers: dict[str, str] | None = None) -> str | None:
    headers = dict(BASE_HEADERS)
    if extra_headers:
        headers.update(extra_headers)
    req = urllib.request.Request(url, headers=headers)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            return resp.read().decode("utf-8", errors="replace")
    except (urllib.error.URLError, TimeoutError, OSError):
        return None


def gh_api(endpoint: str, method: str = "GET", payload: dict | None = None, timeout: int = 20):
    token = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN")
    clean_ep = endpoint.lstrip("/")
    if not token and method == "GET" and payload is None:
        try:
            res = subprocess.run(
                ["gh", "api", clean_ep],
                capture_output=True,
                text=True,
                timeout=timeout,
                check=False,
            )
            if res.returncode == 0 and res.stdout.strip():
                return 200, json.loads(res.stdout)
        except (OSError, subprocess.TimeoutExpired, json.JSONDecodeError):
            pass
    url = f"https://api.github.com/{clean_ep}"
    data = json.dumps(payload).encode("utf-8") if payload is not None else None
    headers = github_headers()
    if data is not None:
        headers["Content-Type"] = "application/json"
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            raw = resp.read().decode("utf-8", errors="replace")
            return resp.status, (json.loads(raw) if raw.strip() else None)
    except urllib.error.HTTPError as exc:
        return exc.code, None
    except (urllib.error.URLError, TimeoutError, OSError, json.JSONDecodeError):
        return 0, None


def fetch_json(url: str, timeout: int = 20):
    if url.startswith("https://api.github.com/"):
        _, data = gh_api(url[len("https://api.github.com/") :], timeout=timeout)
        return data
    raw = fetch_text(url, timeout=timeout)
    if not raw:
        return None
    try:
        return json.loads(raw)
    except json.JSONDecodeError:
        return None


def fetch_raw(repo: str, path: str) -> str | None:
    return fetch_text(f"https://raw.githubusercontent.com/{OWNER}/{repo}/main/{path}")


def check_url_status(url: str) -> int:
    req = urllib.request.Request(url, headers={**BASE_HEADERS, "Range": "bytes=0-0"})
    try:
        with urllib.request.urlopen(req, timeout=20) as resp:
            return resp.status
    except urllib.error.HTTPError as exc:
        return exc.code
    except (urllib.error.URLError, TimeoutError, OSError):
        return 0


def version_key(v: str):
    cleaned = re.sub(r"-(?:android|jre)$", "", v.strip(), flags=re.I).lstrip("v").replace("robolectric-", "")
    m = re.match(r"^([0-9][0-9.]*)(?:[-._]?([A-Za-z]+)([0-9]*))?(?:[-._]?([A-Za-z0-9]+))?$", cleaned)
    if not m:
        nums = tuple(int(x) for x in re.findall(r"\d+", cleaned))
        return (nums, 0, 0, cleaned)
    nums = tuple(int(x) for x in m.group(1).split(".") if x.isdigit())
    stage = (m.group(2) or "").lower()
    stage_num = int(m.group(3)) if m.group(3) else 0
    if not stage:
        rank = 100
    elif stage in ("canary", "dev", "snapshot"):
        rank = 10
    elif stage in ("alpha", "a"):
        rank = 20
    elif stage in ("beta", "b"):
        rank = 30
    elif stage in ("milestone", "m"):
        rank = 40
    elif stage in ("rc", "cr"):
        rank = 50
    else:
        rank = 5
    return (nums, rank, stage_num, m.group(4) or "")


def is_clean_version(v: str, suffix: str = "") -> bool:
    if suffix:
        if not v.endswith(suffix):
            return False
        v = v[: -len(suffix)]
    if any(x in v.lower() for x in ("snapshot", "nightly", "dev", "eap")):
        return False
    return bool(re.match(r"^v?\d+(\.\d+)*(-?(alpha|beta|rc|m|milestone|canary|cr)[-._]?\d*)?$", v, re.I))


def check_maven(group: str, artifact: str, base_url: str, suffix: str = "") -> tuple[str | None, str | None]:
    path = f"{group.replace('.', '/')}/{artifact}/maven-metadata.xml"
    xml_text = fetch_text(f"{base_url}/{path}")
    if not xml_text:
        return None, None
    try:
        root = ET.fromstring(xml_text)
    except ET.ParseError:
        return None, None
    versions = [el.text.strip() for el in root.findall(".//versioning/versions/version") if el.text]
    versions = [v for v in versions if is_clean_version(v, suffix)]
    if not versions:
        return None, None
    latest_any = max(versions, key=version_key)
    stables = [v for v in versions if version_key(v)[1] == 100]
    latest_stable = max(stables, key=version_key) if stables else None
    return latest_any, latest_stable


def check_gradle() -> str | None:
    data = fetch_json("https://services.gradle.org/versions/all")
    if not isinstance(data, list):
        return None
    versions = [
        str(item["version"])
        for item in data
        if not item.get("snapshot")
        and not item.get("nightly")
        and item.get("version")
        and version_key(str(item["version"]))[1] == 100
    ]
    return max(versions, key=version_key) if versions else None


def check_jdk() -> str | None:
    data = fetch_json(CORRETTO_INDEX_URL)
    if isinstance(data, dict):
        linux_x64 = data.get("linux", {}).get("x64", {}).get("jdk", {})
        features = [int(k) for k in linux_x64.keys() if k.isdigit()]
        if features:
            return str(max(features))
    return None


def check_mcu() -> str | None:
    data = fetch_json("https://registry.npmjs.org/@material/material-color-utilities/latest")
    return data.get("version") if isinstance(data, dict) else None


def check_action(action: str) -> tuple[str, str | None]:
    slug = "/".join(action.split("@", 1)[0].split("/")[:2])
    data = fetch_json(f"https://api.github.com/repos/{slug}/releases/latest")
    if isinstance(data, dict):
        tag = str(data.get("tag_name") or "")
        if re.match(r"^v\d+(?:\.\d+)*$", tag):
            return action, tag
    tags = fetch_json(f"https://api.github.com/repos/{slug}/tags?per_page=30")
    if isinstance(tags, list) and tags:
        vtags = [str(t["name"]) for t in tags if re.match(r"^v\d+(?:\.\d+)*$", str(t.get("name", "")))]
        if vtags:
            return action, max(vtags, key=version_key)
    return action, None


def check_ffmpeg_branch_head(branch: str) -> tuple[str | None, str | None]:
    _, data = gh_api(f"repos/FFmpeg/FFmpeg/commits/{branch}")
    if isinstance(data, dict) and data.get("sha"):
        date = (data.get("commit") or {}).get("committer", {}).get("date")
        return str(data["sha"])[:12], str(date) if date else None
    return None, None


def check_codeql_support() -> dict[str, str]:
    info: dict[str, str] = {"java_max": "", "kotlin_max": "", "issue_23167": ""}
    html = fetch_text("https://codeql.github.com/docs/codeql-overview/supported-languages-and-frameworks/")
    if html:
        jm = re.search(r"Java\s+\d+\s+to\s+(\d+)", html)
        if jm:
            info["java_max"] = jm.group(1)
        km = re.search(r"Kotlin\s+[\d.]+\s+to\s+([0-9.]+)", html)
        if km:
            info["kotlin_max"] = km.group(1)
    _, issue = gh_api("repos/github/codeql/issues/23167")
    if isinstance(issue, dict) and issue.get("state"):
        info["issue_23167"] = str(issue["state"])
    return info


def check_ffmpeg_releases() -> list[str]:
    try:
        res = subprocess.run(
            ["git", "ls-remote", "--heads", "https://github.com/FFmpeg/FFmpeg.git", "release/*"],
            capture_output=True,
            text=True,
            timeout=20,
            check=False,
        )
        if res.returncode != 0:
            return []
        branches = []
        for line in res.stdout.splitlines():
            parts = line.split("\t")
            if len(parts) == 2 and parts[1].startswith("refs/heads/release/"):
                name = parts[1][len("refs/heads/") :]
                if re.match(r"^release/\d+\.\d+$", name):
                    branches.append(name)
        return sorted(branches, key=lambda s: version_key(s.split("/", 1)[1]))
    except (OSError, subprocess.TimeoutExpired):
        return []


def check_media3_wrapper(media3_version: str) -> str | None:
    raw = fetch_text(
        f"https://raw.githubusercontent.com/androidx/media/{media3_version}/gradle/wrapper/gradle-wrapper.properties"
    )
    if not raw:
        return None
    m = re.search(r"gradle-([0-9A-Za-z.\-]+)-(?:bin|all)\.zip", raw)
    return m.group(1) if m else None


def parse_sdk_repo() -> dict[str, str]:
    out: dict[str, str] = {}
    xml_text = fetch_text(SDK_REPO_XML)
    if not xml_text:
        return out
    try:
        root = ET.fromstring(xml_text)
    except ET.ParseError:
        return out
    ndks: list[str] = []
    cmakes: list[str] = []
    platforms: list[str] = []
    emu_best: tuple[int, ...] = ()
    for pkg in root.findall(".//remotePackage"):
        path = pkg.attrib.get("path", "")
        ch = pkg.find("channelRef")
        channel = ch.attrib.get("ref") if ch is not None else ""
        if path.startswith("ndk;"):
            ver = path.split(";", 1)[1]
            if re.match(r"^\d+\.\d+\.\d+", ver):
                ndks.append(ver)
        elif path.startswith("cmake;"):
            ver = path.split(";", 1)[1]
            if re.match(r"^\d+\.\d+\.\d+", ver):
                cmakes.append(ver)
        elif path == "emulator" and channel == "channel-0":
            rv = pkg.find("revision")
            if rv is not None:
                nums = tuple(int(rv.findtext(k)) for k in ("major", "minor", "micro") if rv.findtext(k))
                if nums > emu_best:
                    emu_best = nums
        elif re.match(r"^platforms;android-\d+(?:\.\d+)?$", path) and channel in ("channel-0", ""):
            platforms.append(path.split("android-", 1)[1])
    if ndks:
        out["ndk_latest"] = max(ndks, key=version_key)
    if cmakes:
        out["cmake_latest"] = max(cmakes, key=version_key)
    if emu_best:
        out["emulator_rev"] = ".".join(map(str, emu_best))
    if platforms:
        out["platform_latest"] = max(platforms, key=version_key)
    return out


def parse_sys_images(url: str, pattern: str) -> dict[str, str]:
    found: dict[str, tuple[int, ...]] = {}
    xml_text = fetch_text(url)
    if not xml_text:
        return {}
    try:
        root = ET.fromstring(xml_text)
    except ET.ParseError:
        return {}
    regex = re.compile(pattern)
    for pkg in root.findall(".//remotePackage"):
        path = pkg.attrib.get("path", "")
        if not regex.match(path):
            continue
        rv = pkg.find("revision")
        if rv is None:
            continue
        nums = tuple(int(rv.findtext(k)) for k in ("major", "minor", "micro") if rv.findtext(k))
        if nums > found.get(path, ()):
            found[path] = nums
    return {k: ".".join(map(str, v)) for k, v in sorted(found.items(), key=lambda kv: version_key(kv[0]))}


def parse_sdk(gradle_text: str) -> dict[str, str]:
    out: dict[str, str] = {}
    for key in ("compileSdk", "minSdk", "targetSdk"):
        m = re.search(rf"{key}\s*\{{[^}}]*release\((\d+)\)(?:\s*\{{[^}}]*minorApiLevel\s*=\s*(\d+))?", gradle_text, re.S)
        if m:
            val = m.group(1) + (f".{m.group(2)}" if m.group(2) else "")
            out[key] = val
    return out


def normalize_shared_kt(content: str) -> str:
    lines = content.splitlines()
    if lines and lines[0].startswith("package "):
        lines = lines[1:]
    normalized = "\n".join(lines).strip()
    normalized = re.sub(
        r"import com\.vasilispngs\.(?:appupdater|adblock|videoplayer)\.R\b",
        "import com.vasilispngs.app.R",
        normalized,
    )
    return re.sub(r"\bfun (?:AppUpdater|Adblock|VideoPlayer)Theme\(", "fun AppTheme(", normalized)


def is_release_ignored(path: str) -> bool:
    return (
        path.endswith(".md")
        or path.startswith(".agents/")
        or path in (".github/workflows/codeql.yml", ".github/workflows/monitor.yml", ".github/scripts/monitor.py")
    )


def check_repo_health(repo: str) -> dict:
    b_status, branch_data = gh_api(f"repos/{OWNER}/{repo}/branches")
    r_status, main_ref = gh_api(f"repos/{OWNER}/{repo}/git/ref/heads/main")
    w_status, runs_data = gh_api(f"repos/{OWNER}/{repo}/actions/workflows/release.yml/runs?branch=main&per_page=1")
    cq_status, cq_data = gh_api(f"repos/{OWNER}/{repo}/actions/workflows/codeql.yml/runs?branch=main&per_page=1")
    rel_status, rel = gh_api(f"repos/{OWNER}/{repo}/releases/tags/{repo}")
    t_status, tag_ref = gh_api(f"repos/{OWNER}/{repo}/git/ref/tags/{repo}")

    if any(s != 200 for s in (b_status, r_status, w_status, cq_status, rel_status, t_status)):
        return {"repo": repo, "api_error": True}

    branches = [b["name"] for b in branch_data] if isinstance(branch_data, list) else []
    stale_branches = [b for b in branches if b != "main"]
    head_sha = main_ref["object"]["sha"] if isinstance(main_ref, dict) and "object" in main_ref else ""

    latest_run = None
    if isinstance(runs_data, dict) and runs_data.get("workflow_runs"):
        r = runs_data["workflow_runs"][0]
        latest_run = {
            "id": r["id"],
            "status": r["status"],
            "conclusion": r["conclusion"],
            "head_sha": r["head_sha"],
        }

    latest_codeql = None
    if isinstance(cq_data, dict) and cq_data.get("workflow_runs"):
        c = cq_data["workflow_runs"][0]
        latest_codeql = {
            "id": c["id"],
            "status": c["status"],
            "conclusion": c["conclusion"],
            "head_sha": c["head_sha"],
        }

    tag_sha = ""
    if isinstance(tag_ref, dict) and "object" in tag_ref:
        tag_sha = tag_ref["object"]["sha"]
        if tag_ref["object"].get("type") == "tag":
            _, deref = gh_api(f"repos/{OWNER}/{repo}/git/tags/{tag_sha}")
            if isinstance(deref, dict) and "object" in deref:
                tag_sha = deref["object"]["sha"]

    ignored_only_ahead = False
    tag_in_sync = bool(head_sha and tag_sha == head_sha)
    if head_sha and tag_sha and not tag_in_sync:
        cmp_status, cmp_data = gh_api(f"repos/{OWNER}/{repo}/compare/{tag_sha}...{head_sha}")
        if cmp_status == 200 and isinstance(cmp_data, dict) and cmp_data.get("status") == "ahead":
            cmp_files = cmp_data.get("files") or []
            if cmp_files and all(is_release_ignored(str(f.get("filename") or "")) for f in cmp_files):
                ignored_only_ahead = True
                tag_in_sync = True

    apk_name = f"{repo}.apk"
    apk_mb = None
    apk_http = 0
    apk_updated_at = None
    if isinstance(rel, dict):
        for asset in rel.get("assets", []):
            if asset.get("name") == apk_name:
                apk_mb = asset["size"] / (1024 * 1024)
                apk_http = check_url_status(asset["browser_download_url"])
                apk_updated_at = asset.get("updated_at")
                break

    return {
        "repo": repo,
        "api_error": False,
        "head_sha": head_sha,
        "tag_sha": tag_sha,
        "tag_in_sync": tag_in_sync,
        "ignored_only_ahead": ignored_only_ahead,
        "latest_run": latest_run,
        "latest_codeql": latest_codeql,
        "apk_mb": apk_mb,
        "apk_http": apk_http,
        "apk_updated_at": apk_updated_at,
        "stale_branches": stale_branches,
    }


def fetch_osv_vuln(vid: str, pkg_name: str, cache: dict[str, dict]) -> dict:
    if vid not in cache:
        data: dict = {}
        if OSV_ID_RE.fullmatch(vid):
            raw = fetch_text(OSV_VULN_URL.format(vid), timeout=15)
            if raw:
                try:
                    data = json.loads(raw)
                except json.JSONDecodeError:
                    data = {}
        cache[vid] = data
    data = cache[vid]
    severity = str((data.get("database_specific") or {}).get("severity") or "UNKNOWN")
    cves = [a for a in (data.get("aliases") or []) if isinstance(a, str) and a.startswith("CVE-")]
    summary = str(data.get("summary") or "").strip()
    fixed: list[str] = []
    for affected in data.get("affected") or []:
        if not isinstance(affected, dict):
            continue
        if (affected.get("package") or {}).get("name") != pkg_name:
            continue
        for rng in affected.get("ranges") or []:
            if not isinstance(rng, dict):
                continue
            for ev in rng.get("events") or []:
                if isinstance(ev, dict) and ev.get("fixed"):
                    val = str(ev["fixed"])
                    if val not in fixed:
                        fixed.append(val)
    return {
        "id": vid,
        "severity": severity,
        "cve": ", ".join(cves),
        "summary": summary,
        "fixed": ", ".join(fixed),
    }


def check_repo_sbom_osv(repo: str) -> dict:
    status, data = gh_api(f"repos/{OWNER}/{repo}/dependency-graph/sbom")
    if status != 200 or not isinstance(data, dict):
        return {"repo": repo, "status": "UNREACHABLE", "pkg_count": 0, "vulns": []}

    pkgs: set[tuple[str, str]] = set()
    for pkg in (data.get("sbom") or {}).get("packages") or []:
        if not isinstance(pkg, dict):
            continue
        name = str(pkg.get("name") or "")
        version = str(pkg.get("versionInfo") or "")
        if not name or not version or name == "org.gradle:gradle-build-tool":
            continue
        for ref in pkg.get("externalRefs") or []:
            if isinstance(ref, dict) and ref.get("referenceType") == "purl":
                if str(ref.get("referenceLocator") or "").startswith("pkg:maven/"):
                    pkgs.add((name, version))
                    break

    maven_pkgs = sorted(pkgs)
    if not maven_pkgs:
        return {"repo": repo, "status": "EMPTY", "pkg_count": 0, "vulns": []}

    vulns: list[dict] = []
    vuln_cache: dict[str, dict] = {}
    for start in range(0, len(maven_pkgs), 500):
        chunk = maven_pkgs[start : start + 500]
        payload = {
            "queries": [
                {"package": {"ecosystem": "Maven", "name": name}, "version": version}
                for name, version in chunk
            ]
        }
        req = urllib.request.Request(
            OSV_BATCH_URL,
            data=json.dumps(payload).encode("utf-8"),
            headers={**BASE_HEADERS, "Content-Type": "application/json"},
            method="POST",
        )
        try:
            with urllib.request.urlopen(req, timeout=20) as resp:
                body = json.loads(resp.read().decode("utf-8", errors="replace"))
        except (urllib.error.URLError, TimeoutError, OSError, json.JSONDecodeError):
            return {"repo": repo, "status": "OSV_UNREACHABLE", "pkg_count": len(maven_pkgs), "vulns": []}

        for (name, version), item in zip(chunk, body.get("results") or []):
            for entry in item.get("vulns") or []:
                vid = str(entry.get("id") or "")
                if not vid:
                    continue
                detail = fetch_osv_vuln(vid, name, vuln_cache)
                vulns.append({"package": name, "version": version, **detail})

    return {
        "repo": repo,
        "status": "OK" if not vulns else "VULNERABLE",
        "pkg_count": len(maven_pkgs),
        "vulns": vulns,
    }


def sync_rolling_issue(repo_slug: str, actionable: list[str], report_md: str) -> None:
    if not os.environ.get("GITHUB_TOKEN"):
        return
    gh_api(
        f"repos/{repo_slug}/labels",
        method="POST",
        payload={"name": ISSUE_LABEL, "color": "0e8a16", "description": "Automated Android maintenance report"},
    )
    _, issues = gh_api(f"repos/{repo_slug}/issues?state=open&labels={ISSUE_LABEL}&per_page=20")
    existing = None
    if isinstance(issues, list):
        for iss in issues:
            if iss.get("title") == ISSUE_TITLE and "pull_request" not in iss:
                existing = iss
                break

    if not actionable:
        if existing:
            num = existing["number"]
            gh_api(
                f"repos/{repo_slug}/issues/{num}/comments",
                method="POST",
                payload={"body": "All automated Android checks are now clean and up to date. Closing automatically."},
            )
            gh_api(f"repos/{repo_slug}/issues/{num}", method="PATCH", payload={"state": "closed"})
        return

    body = "\n".join(
        [
            "Automated daily check across `AppUpdater`, `Adblock`, and `VideoPlayer`.",
            "",
            "### Actionable items",
            *[f"- [ ] {item}" for item in actionable],
            "",
            "<details>",
            "<summary>Full snapshot</summary>",
            "",
            report_md,
            "</details>",
        ]
    )

    if existing:
        if (existing.get("body") or "").strip() != body.strip():
            gh_api(f"repos/{repo_slug}/issues/{existing['number']}", method="PATCH", payload={"body": body})
    else:
        gh_api(
            f"repos/{repo_slug}/issues",
            method="POST",
            payload={"title": ISSUE_TITLE, "body": body, "labels": [ISSUE_LABEL]},
        )


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--sync-issue", action="store_true")
    args = parser.parse_args()

    versions_by_repo: dict[str, dict[str, str]] = {}
    all_keys: dict[str, set[str]] = {}
    wrappers: dict[str, str] = {}
    jdks: dict[str, str] = {}
    actions: set[str] = set()
    sdks: dict[str, dict[str, str]] = {}
    vp_env: dict[str, str] = {}
    tv_image_pkg = ""
    gmd_sdk = "37"

    shared_files: dict[str, dict[str, str]] = {
        "Theme.kt": {},
        "SharedAxisTransitions.kt": {},
        "ThemeMode.kt": {},
        "SelfUpdate.kt": {},
    }
    shared_scripts: dict[str, dict[str, str]] = {
        ".github/scripts/audit.py": {},
        ".github/scripts/audit-screenshots.py": {},
        ".github/scripts/verify-apk.py": {},
        ".github/scripts/sdk-rev.py": {},
        ".github/workflows/codeql.yml": {},
    }
    agents_hashes: dict[str, str] = {}
    actionable: list[str] = []

    with concurrent.futures.ThreadPoolExecutor(max_workers=16) as pool:
        f_agents = {r: pool.submit(fetch_raw, r, "AGENTS.md") for r in AGENTS_REPOS}
        f_repo_files: dict[tuple[str, str], concurrent.futures.Future] = {}
        for repo, pkg in ANDROID_REPOS:
            for key, path in (
                ("toml", "gradle/libs.versions.toml"),
                ("wrapper", "gradle/wrapper/gradle-wrapper.properties"),
                ("app_gradle", "app/build.gradle.kts"),
                ("bp_gradle", "baselineprofile/build.gradle.kts"),
                ("release_yml", ".github/workflows/release.yml"),
                ("Theme.kt", f"app/src/main/kotlin/com/vasilispngs/{pkg}/ui/theme/Theme.kt"),
                ("SharedAxisTransitions.kt", f"app/src/main/kotlin/com/vasilispngs/{pkg}/ui/components/SharedAxisTransitions.kt"),
                ("ThemeMode.kt", f"app/src/main/kotlin/com/vasilispngs/{pkg}/data/ThemeMode.kt"),
                ("SelfUpdate.kt", f"app/src/main/kotlin/com/vasilispngs/{pkg}/data/SelfUpdate.kt"),
                (".github/scripts/audit.py", ".github/scripts/audit.py"),
                (".github/scripts/audit-screenshots.py", ".github/scripts/audit-screenshots.py"),
                (".github/scripts/verify-apk.py", ".github/scripts/verify-apk.py"),
                (".github/scripts/sdk-rev.py", ".github/scripts/sdk-rev.py"),
                (".github/workflows/codeql.yml", ".github/workflows/codeql.yml"),
            ):
                f_repo_files[(repo, key)] = pool.submit(fetch_raw, repo, path)
        f_monitor_yml = pool.submit(fetch_raw, "AppUpdater", ".github/workflows/monitor.yml")
        f_health = {repo: pool.submit(check_repo_health, repo) for repo, _ in ANDROID_REPOS}

        for r, fut in f_agents.items():
            txt = fut.result()
            if txt is not None:
                agents_hashes[r] = hashlib.sha256(txt.encode("utf-8")).hexdigest()[:12]

        for repo, _ in ANDROID_REPOS:
            toml_raw = f_repo_files[(repo, "toml")].result() or ""
            vers = tomllib.loads(toml_raw).get("versions", {}) if toml_raw else {}
            versions_by_repo[repo] = vers
            for k, v in vers.items():
                all_keys.setdefault(k, set()).add(str(v))

            w_raw = f_repo_files[(repo, "wrapper")].result() or ""
            wm = re.search(r"gradle-([0-9A-Za-z.\-]+)-(?:bin|all)\.zip", w_raw)
            wrappers[repo] = wm.group(1) if wm else "unknown"

            app_raw = f_repo_files[(repo, "app_gradle")].result() or ""
            sdks[repo] = parse_sdk(app_raw)

            bp_raw = f_repo_files[(repo, "bp_gradle")].result() or ""
            sm = re.search(r"sdkVersion\s*=\s*(\d+)", bp_raw)
            if sm:
                gmd_sdk = sm.group(1)

            rel_raw = f_repo_files[(repo, "release_yml")].result() or ""
            codeql_raw = f_repo_files[(repo, ".github/workflows/codeql.yml")].result() or ""
            for wf_raw in (rel_raw, codeql_raw):
                for act in re.findall(r"uses:\s*([A-Za-z0-9_.\-]+/[A-Za-z0-9_.\-]+(?:/[A-Za-z0-9_.\-]+)?@[A-Za-z0-9_.\-]+)", wf_raw):
                    actions.add(act)
            tm = re.search(r"system-images;android-\d+(?:\.\d+)?;google-tv-ps16k;x86_64", rel_raw)
            if tm:
                tv_image_pkg = tm.group(0)
            for jm in re.findall(r"java-version:\s*['\"]?(\d+)['\"]?", rel_raw):
                jdks.setdefault(repo, jm)
            if repo == "VideoPlayer":
                for env_k in ("FFMPEG_BRANCH", "NDK_VERSION", "CMAKE_VERSION", "MEDIA3_JAVA_VERSION"):
                    em = re.search(rf"^\s*{env_k}:\s*(.+)$", rel_raw, re.M)
                    if em:
                        vp_env[env_k] = em.group(1).strip()

            for sf in shared_files:
                raw = f_repo_files[(repo, sf)].result()
                if raw is not None:
                    shared_files[sf][repo] = hashlib.sha256(normalize_shared_kt(raw).encode("utf-8")).hexdigest()[:12]

            for sc in shared_scripts:
                raw = f_repo_files[(repo, sc)].result()
                if raw is not None:
                    shared_scripts[sc][repo] = hashlib.sha256(raw.encode("utf-8")).hexdigest()[:12]

        mon_raw = f_monitor_yml.result() or ""
        for act in re.findall(r"uses:\s*([A-Za-z0-9_.\-]+/[A-Za-z0-9_.\-]+(?:/[A-Za-z0-9_.\-]+)?@[A-Za-z0-9_.\-]+)", mon_raw):
            actions.add(act)

        health_by_repo = {repo: fut.result() for repo, fut in f_health.items()}

    if any(h.get("api_error") for h in health_by_repo.values()):
        print("Transient GitHub API error while checking repository health; aborting without modifying issues.", file=sys.stderr)
        return 1

    media3_cur = versions_by_repo.get("VideoPlayer", {}).get("media3", "")
    cur_ff = vp_env.get("FFMPEG_BRANCH", "")

    with concurrent.futures.ThreadPoolExecutor(max_workers=16) as pool:
        tasks: dict[str, tuple[str, concurrent.futures.Future]] = {}
        for key, (g, a, repo_url) in VERSION_TO_COORD.items():
            if key in all_keys:
                cur_val = sorted(all_keys[key])[0]
                suffix = "-android" if cur_val.endswith("-android") else ("-jre" if cur_val.endswith("-jre") else "")
                tasks[f"dep:{key}"] = ("maven", pool.submit(check_maven, g, a, repo_url, suffix))
        for g, a, repo_url in EXTRA_WATCH:
            tasks[f"extra:{g}:{a}"] = ("extra", pool.submit(check_maven, g, a, repo_url))
        for repo, _ in ANDROID_REPOS:
            tasks[f"sbom:{repo}"] = ("sbom", pool.submit(check_repo_sbom_osv, repo))
        tasks["gradle"] = ("scalar", pool.submit(check_gradle))
        tasks["jdk"] = ("scalar", pool.submit(check_jdk))
        tasks["mcu"] = ("scalar", pool.submit(check_mcu))
        for act in sorted(actions):
            tasks[f"act:{act}"] = ("action", pool.submit(check_action, act))
        tasks["ffmpeg_branches"] = ("list", pool.submit(check_ffmpeg_releases))
        if cur_ff:
            tasks["ffmpeg_head"] = ("tuple", pool.submit(check_ffmpeg_branch_head, cur_ff))
        tasks["codeql_support"] = ("dict", pool.submit(check_codeql_support))
        tasks["sdk_repo"] = ("dict", pool.submit(parse_sdk_repo))
        tasks["gmd_images"] = ("dict", pool.submit(parse_sys_images, GOOGLE_APIS_XML, r"^system-images;android-\d+(?:\.\d+)?;google_apis_ps16k;x86_64$"))
        tasks["tv_images"] = ("dict", pool.submit(parse_sys_images, GOOGLE_TV_XML, r"^system-images;android-\d+(?:\.\d+)?;google-tv-ps16k;x86_64$"))
        if media3_cur:
            tasks["media3_wrapper"] = ("scalar", pool.submit(check_media3_wrapper, media3_cur))
        results = {k: (kind, fut.result()) for k, (kind, fut) in tasks.items()}

    for k, vals in sorted(all_keys.items()):
        if len(vals) > 1:
            detail = ", ".join(f"{r}={versions_by_repo[r].get(k, '-')}" for r, _ in ANDROID_REPOS)
            actionable.append(f"Catalog version drift for `{k}`: {detail}")

    if len(set(agents_hashes.values())) > 1 or len(agents_hashes) != len(AGENTS_REPOS):
        actionable.append(f"`AGENTS.md` parity mismatch across 6 repos: {agents_hashes}")

    for sf, hashes in shared_files.items():
        if len(set(hashes.values())) > 1 or len(hashes) != len(ANDROID_REPOS):
            actionable.append(f"Cross-repo parity mismatch for `{sf}`: {hashes}")

    for sc, hashes in shared_scripts.items():
        if len(set(hashes.values())) > 1 or len(hashes) != len(ANDROID_REPOS):
            actionable.append(f"Cross-repo CI file drift for `{sc}`: {hashes}")

    dep_rows: list[str] = []
    unreachable_deps = 0
    for key in sorted(all_keys):
        cur = sorted(all_keys[key])[0]
        m_res = results.get(f"dep:{key}", (None, (None, None)))[1]
        latest_any, latest_stable = m_res if m_res else (None, None)
        status = "OK"
        if not latest_any and not latest_stable:
            status = "UNREACHABLE"
            unreachable_deps += 1
        elif latest_stable and version_key(latest_stable) > version_key(cur):
            status = "UPDATE"
            actionable.append(f"Stable update available: `{key}` `{cur}` -> `{latest_stable}`")
        dep_rows.append(f"| `{key}` | `{cur}` | `{latest_stable or '-'}` | `{latest_any or '-'}` | {status} |")

    sdk_repo = results["sdk_repo"][1]
    tv_images = results["tv_images"][1]
    g_latest = results["gradle"][1]
    j_latest = results["jdk"][1]
    plat_latest = sdk_repo.get("platform_latest") if isinstance(sdk_repo, dict) else None

    for repo, _ in ANDROID_REPOS:
        gw = wrappers[repo]
        if g_latest and gw != "unknown" and version_key(g_latest) > version_key(gw):
            actionable.append(f"`{repo}` Gradle wrapper `{gw}` -> `{g_latest}`")
        if j_latest and jdks.get(repo) and int(j_latest) > int(jdks[repo]):
            actionable.append(f"`{repo}` Corretto JDK `{jdks[repo]}` -> `{j_latest}`")
        cur_csdk = sdks[repo].get("compileSdk", "")
        if plat_latest and cur_csdk and version_key(plat_latest) > version_key(cur_csdk):
            actionable.append(f"`{repo}` finished Android SDK `compileSdk {cur_csdk}` -> `{plat_latest}`")

    if isinstance(tv_images, dict) and tv_images and tv_image_pkg:
        newest_tv = list(tv_images.keys())[-1]
        if newest_tv != tv_image_pkg and version_key(newest_tv) > version_key(tv_image_pkg):
            actionable.append(f"Newer Google TV 4K 16KB image: `{tv_image_pkg}` -> `{newest_tv}`")

    for act in sorted(actions):
        _, latest_tag = results[f"act:{act}"][1]
        cur_tag = act.split("@", 1)[1]
        if not latest_tag:
            continue
        is_newer = (
            version_key(latest_tag)[0][:1] > version_key(cur_tag)[0][:1]
            if re.match(r"^v\d+$", cur_tag)
            else version_key(latest_tag) > version_key(cur_tag)
        )
        if is_newer:
            actionable.append(f"GitHub Action update: `{act}` -> `{latest_tag}`")

    ff_branches = results["ffmpeg_branches"][1]
    latest_ff = ff_branches[-1] if isinstance(ff_branches, list) and ff_branches else None
    if latest_ff and cur_ff and version_key(latest_ff.split("/", 1)[1]) > version_key(cur_ff.split("/", 1)[1]):
        actionable.append(f"`VideoPlayer` FFmpeg branch `{cur_ff}` -> `{latest_ff}`")

    ff_head_sha, ff_head_date = results.get("ffmpeg_head", (None, (None, None)))[1]
    vp_apk_updated = health_by_repo["VideoPlayer"].get("apk_updated_at")
    if ff_head_date and vp_apk_updated:
        try:
            ff_dt = datetime.fromisoformat(ff_head_date.replace("Z", "+00:00"))
            apk_dt = datetime.fromisoformat(vp_apk_updated.replace("Z", "+00:00"))
            if ff_dt > apk_dt + timedelta(hours=2):
                actionable.append(
                    f"`VideoPlayer` FFmpeg `{cur_ff}` has newer upstream commit `{ff_head_sha}` ({ff_head_date}) than published APK ({vp_apk_updated})"
                )
        except ValueError:
            pass

    codeql_info = results["codeql_support"][1]
    cur_kotlin = sorted(all_keys.get("kotlin", {""}))[0]
    cur_jdk = jdks.get("AppUpdater", "")
    cq_java = codeql_info.get("java_max", "")
    cq_kotlin = codeql_info.get("kotlin_max", "")
    cq_issue = codeql_info.get("issue_23167", "")
    if cq_java and cur_jdk and int(cq_java) >= int(cur_jdk):
        kotlin_ready = (cq_kotlin and cur_kotlin and version_key(cq_kotlin) >= version_key(cur_kotlin)) or cq_issue == "closed"
        if kotlin_ready:
            actionable.append(
                f"CodeQL now supports Kotlin `{cur_kotlin}` and JDK `{cur_jdk}` — enable `java-kotlin` in `.github/workflows/codeql.yml`"
            )

    ndk_latest = sdk_repo.get("ndk_latest") if isinstance(sdk_repo, dict) else None
    cur_ndk = vp_env.get("NDK_VERSION", "")
    if ndk_latest and cur_ndk and version_key(ndk_latest) > version_key(cur_ndk):
        actionable.append(f"`VideoPlayer` NDK `{cur_ndk}` -> `{ndk_latest}`")

    cmake_latest = sdk_repo.get("cmake_latest") if isinstance(sdk_repo, dict) else None
    cur_cmake = vp_env.get("CMAKE_VERSION", "")
    if cmake_latest and cur_cmake and version_key(cmake_latest) > version_key(cur_cmake):
        actionable.append(f"`VideoPlayer` CMake `{cur_cmake}` -> `{cmake_latest}`")

    health_rows: list[str] = []
    for repo, _ in ANDROID_REPOS:
        h = health_by_repo[repo]
        run = h["latest_run"]
        run_str = f"#{run['id']} `{run['status']}/{run['conclusion']}`" if run else "none"
        expected_sha = h["tag_sha"] if h["ignored_only_ahead"] else h["head_sha"]
        if not run or run["status"] != "completed" or run["conclusion"] != "success" or run["head_sha"] != expected_sha:
            if not (run and run["status"] in ("queued", "in_progress")):
                actionable.append(f"`{repo}` latest Release run not green on release HEAD ({run_str})")
        cq = h["latest_codeql"]
        cq_str = f"#{cq['id']} `{cq['status']}/{cq['conclusion']}`" if cq else "none"
        if not cq:
            actionable.append(f"`{repo}` has no CodeQL workflow run on `main`")
        elif cq["status"] == "completed" and cq["conclusion"] != "success":
            actionable.append(f"`{repo}` latest CodeQL run failed ({cq_str})")
        if not h["tag_in_sync"]:
            actionable.append(f"`{repo}` release tag `{repo}` out of sync with `main` (`{h['head_sha'][:7]}` vs `{h['tag_sha'][:7]}`)")
        if h["apk_http"] not in (200, 206):
            actionable.append(f"`{repo}` Release APK download returned HTTP `{h['apk_http']}`")
        if h["stale_branches"]:
            actionable.append(f"`{repo}` stale non-main branch(es): {', '.join(h['stale_branches'])}")
        apk_str = f"{h['apk_mb']:.2f} MB (HTTP {h['apk_http']})" if h["apk_mb"] is not None else "missing"
        health_rows.append(
            f"| `{repo}` | `{h['head_sha'][:7]}` | {run_str} | {cq_str} | `{'IN_SYNC' if h['tag_in_sync'] else 'OUT_OF_SYNC'}` | {apk_str} | {len(h['stale_branches'])} |"
        )

    security_rows: list[str] = []
    for repo, _ in ANDROID_REPOS:
        sec = results[f"sbom:{repo}"][1]
        if sec["status"] in ("UNREACHABLE", "OSV_UNREACHABLE"):
            unreachable_deps += 1
        elif sec["status"] == "EMPTY":
            actionable.append(f"`{repo}` dependency graph SBOM has 0 runtime Maven packages")
        for v in sec["vulns"]:
            cve_part = f" ({v['cve']})" if v["cve"] else ""
            fix_part = f" [fixed: `{v['fixed']}`]" if v["fixed"] else ""
            actionable.append(
                f"`{repo}` runtime vulnerability [{v['severity']}]: `{v['package']}@{v['version']}` — `{v['id']}`{cve_part} {v['summary']}{fix_part}"
            )
        security_rows.append(
            f"| `{repo}` | {sec['pkg_count']} | {len(sec['vulns'])} | `{sec['status']}` |"
        )

    watch_rows = []
    for g, a, _ in EXTRA_WATCH:
        latest_any, latest_stable = results[f"extra:{g}:{a}"][1]
        watch_rows.append(f"| `{g}:{a}` | `{latest_stable or '-'}` | `{latest_any or '-'}` |")
    watch_rows.append(
        f"| `CodeQL java-kotlin` | `Java <= {cq_java or '?'}, Kotlin <= {cq_kotlin or '?'}` | `github/codeql#23167 ({cq_issue or '?'})` |"
    )

    ff_head_str = f"`{ff_head_sha}` @ `{ff_head_date}`" if ff_head_sha else "offline"
    report_lines = [
        "### Release & Repo Health",
        "",
        "| Repo | HEAD | Latest Release Run | CodeQL | Tag Sync | APK | Stale Branches |",
        "| --- | --- | --- | --- | --- | --- | ---: |",
        *health_rows,
        "",
        "### Runtime Security (SBOM + OSV)",
        "",
        "| Repo | Runtime Maven Pkgs | Vulnerabilities | Status |",
        "| --- | ---: | ---: | --- |",
        *security_rows,
        "",
        "### Cross-Repo Parity",
        "",
        f"- `AGENTS.md` (6 repos): {'OK' if len(set(agents_hashes.values())) == 1 and len(agents_hashes) == len(AGENTS_REPOS) else 'MISMATCH'}",
        *[
            f"- `{sf}` (3 Android repos): {'OK' if len(set(hs.values())) == 1 and len(hs) == len(ANDROID_REPOS) else 'MISMATCH'}"
            for sf, hs in shared_files.items()
        ],
        *[
            f"- `{sc}` (3 Android repos): {'OK' if len(set(hs.values())) == 1 and len(hs) == len(ANDROID_REPOS) else 'MISMATCH'}"
            for sc, hs in shared_scripts.items()
        ],
        "",
        "### Toolchain & SDK Snapshot",
        "",
        f"- Gradle stable: `{g_latest or 'offline'}` | Corretto JDK GA: `{j_latest or 'offline'}` | Finished Android SDK: `{plat_latest or 'offline'}`",
        f"- Emulator rev: `{sdk_repo.get('emulator_rev', '-')}` | MCU npm: `{results['mcu'][1] or 'offline'}`",
        f"- VideoPlayer: `FFMPEG_BRANCH={cur_ff}` (latest `{latest_ff or '-'}`, HEAD {ff_head_str}), `NDK={cur_ndk}` (latest `{ndk_latest or '-'}`), `CMake={cur_cmake}` (latest `{cmake_latest or '-'}`), Media3 wrapper Gradle `{results.get('media3_wrapper', (None, '-'))[1] or '-'}`",
        "",
        "### Dependency Versions (Stable-Only + Frozen RCs)",
        "",
        "| Key | Current | Latest Stable | Latest Any | Status |",
        "| --- | --- | --- | --- | --- |",
        *dep_rows,
        "",
        "### Watchlist",
        "",
        "| Artifact | Latest Stable | Latest Any |",
        "| --- | --- | --- |",
        *watch_rows,
    ]
    report_md = "\n".join(report_lines)

    summary_path = os.environ.get("GITHUB_STEP_SUMMARY")
    if summary_path:
        with open(summary_path, "a", encoding="utf-8") as fh:
            fh.write("## Daily Android Monitor\n\n")
            if actionable:
                fh.write(f"**{len(actionable)} actionable item(s):**\n" + "\n".join(f"- {a}" for a in actionable) + "\n\n")
            else:
                fh.write("**All checks green and up to date (0 actionable items).**\n\n")
            fh.write(report_md + "\n")

    if args.sync_issue:
        if unreachable_deps > 0 and not actionable:
            print(f"Skipping issue sync: {unreachable_deps} dependency registry lookup(s) unreachable.", file=sys.stderr)
        else:
            repo_slug = os.environ.get("GITHUB_REPOSITORY", f"{OWNER}/AppUpdater")
            sync_rolling_issue(repo_slug, actionable, report_md)

    print(f"Actionable items: {len(actionable)}")
    for item in actionable:
        print(f"  - {item}")
    print("\n" + report_md)
    return 0


if __name__ == "__main__":
    sys.exit(main())
