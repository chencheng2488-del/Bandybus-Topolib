#!/usr/bin/env python3
"""Publish the 1.0.0 GitHub Release jars into the local Maven repo.

JitPack collects ~/.m2/repository after `install:`; this makes all 23 adapter
jars available without needing each standalone ForgeGradle toolchain on the
JitPack worker. The pure Java Graph/API/Core modules are still built from
source by the preceding Gradle command.
"""

import os
import pathlib
import re
import shutil
import subprocess
import urllib.request


def detect_version() -> str:
    override = os.environ.get("JITPACK_VERSION")
    if override:
        return override
    try:
        tag = subprocess.check_output(
            ["git", "describe", "--tags", "--exact-match"],
            stderr=subprocess.DEVNULL,
            text=True,
        ).strip()
        if tag:
            return tag
    except Exception:
        pass
    return "v1.0.2-fix"


VERSION = detect_version()
RELEASE_TAG = "v1.0.2-fix"
GROUP = "com.github.chencheng2488-del.Bandybus-Topolib"
REPO = "chencheng2488-del/Bandybus-Topolib"
LOCAL_RELEASE = pathlib.Path("release/1.0.2-fix")
M2 = pathlib.Path.home() / ".m2" / "repository" / "com" / "github" / "chencheng2488-del" / "Bandybus-Topolib"

ASSET_RE = re.compile(
    r"^BandyBus_Topolib_(?P<mc>.+)-(?P<loader>Forge|Fabric|NeoForge)-1\.0\.0\.jar$"
)


def artifact_for(asset_name: str) -> str:
    m = ASSET_RE.match(asset_name)
    if not m:
        raise ValueError(f"unrecognised release asset: {asset_name}")
    return f"topolib-{m.group('loader').lower()}-{m.group('mc')}"


def download_assets(dest: pathlib.Path) -> list[pathlib.Path]:
    dest.mkdir(parents=True, exist_ok=True)
    local = [p for p in LOCAL_RELEASE.glob("*.jar") if ASSET_RE.match(p.name)]
    if len(local) >= 23:
        print(f"using local release assets: {len(local)}")
        return sorted(local)

    manifest = pathlib.Path("tools/jitpack/release-assets.txt")
    names = [line.strip() for line in manifest.read_text(encoding="ascii").splitlines() if line.strip()]
    print(f"downloading {len(names)} release assets for {VERSION}")
    paths = []
    base = f"https://github.com/{REPO}/releases/download/{RELEASE_TAG}"
    for name in names:
        if not ASSET_RE.match(name):
            raise ValueError(f"bad manifest entry: {name}")
        target = dest / name
        if not target.exists():
            print(f"  {name}")
            with urllib.request.urlopen(f"{base}/{name}", timeout=120) as response:
                target.write_bytes(response.read())
        paths.append(target)
    return sorted(paths)


def write_artifact(jar: pathlib.Path) -> None:
    module = artifact_for(jar.name)
    out = M2 / module / VERSION
    out.mkdir(parents=True, exist_ok=True)
    shutil.copy2(jar, out / f"{module}-{VERSION}.jar")
    (out / f"{module}-{VERSION}.pom").write_text(
        f"""<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <groupId>{GROUP}</groupId>
  <artifactId>{module}</artifactId>
  <version>{VERSION}</version>
  <packaging>jar</packaging>
  <name>Topolib {module}</name>
  <description>Topolib Minecraft adapter for {module}.</description>
  <url>https://github.com/{REPO}</url>
</project>
""",
        encoding="utf-8",
    )
    print(f"published {module}")


def main() -> None:
    tmp = pathlib.Path("build/jitpack-release")
    assets = download_assets(tmp)
    if len(assets) < 23:
        raise SystemExit(f"expected 23 adapter jars, found {len(assets)}")
    for jar in assets:
        write_artifact(jar)
    print(f"published {len(assets)} adapter jars to {M2}")


if __name__ == "__main__":
    main()
