#!/usr/bin/env python3
"""Generate latest.json for the GitCode `update-manifest` Release.

The Android app reads this file first and falls back to the GitHub Releases API
only if the manifest cannot be read. Upload the generated file as an asset on
the fixed `update-manifest` Release, and upload the APK on the matching version
Release before publishing the manifest.

Example:
    python tools/update_manifest.py --version 1.8.1 \
        --notes "修复若干问题，建议更新。"
"""

from __future__ import annotations

import argparse
import datetime as _dt
import json
from pathlib import Path

DEFAULT_OWNER = "baibaijun"
DEFAULT_REPO = "kedao-timetable"


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--version", required=True, help="Version without the v prefix, e.g. 1.8.1")
    parser.add_argument("--tag", default=None, help="Release tag; defaults to v<version>")
    parser.add_argument("--name", default=None, help="Release display name; defaults to 课岛 <version>")
    parser.add_argument("--notes", default="", help="Release notes shown in the app")
    parser.add_argument("--published-at", default=None, help="ISO-8601 timestamp; defaults to now (+08:00)")
    parser.add_argument("--owner", default=DEFAULT_OWNER, help="GitCode owner path")
    parser.add_argument("--repo", default=DEFAULT_REPO, help="GitCode repository path")
    parser.add_argument("--output", default="latest.json", help="Output file (default: latest.json)")
    args = parser.parse_args()

    version = args.version.removeprefix("v")
    tag = args.tag or f"v{version}"
    published_at = args.published_at or _dt.datetime.now(_dt.timezone(_dt.timedelta(hours=8))).isoformat(timespec="seconds")
    manifest = {
        "version": version,
        "tag": tag,
        "name": args.name or f"课岛 {version}",
        "notes": args.notes.strip(),
        "releaseUrl": f"https://gitcode.com/{args.owner}/{args.repo}/releases/tag/{tag}",
        "apkUrl": f"https://gitcode.com/{args.owner}/{args.repo}/releases/download/{tag}/kedao-timetable-{version}-release.apk",
        "publishedAt": published_at,
    }
    Path(args.output).write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    print(f"wrote {args.output} for {version}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
