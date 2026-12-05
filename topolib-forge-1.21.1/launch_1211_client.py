"""Launch the local Forge 1.21.1 dev client without the official launcher.

Builds the classpath from the installed version JSONs, then starts
net.minecraftforge.bootstrap.ForgeBootstrap with --launchTarget forge_client.
"""

import json
import os
import pathlib
import subprocess
import sys

HOME = pathlib.Path(__file__).resolve().parent / "client"  # topolib-forge-1.21.1/client
VERSIONS = HOME / "versions"
LIBS = HOME / "libraries"
NATIVES = HOME / "natives"
GAME_DIR = HOME
ASSETS = HOME / "assets"
JAVA = r"D:\Java\jdk-21\bin\java.exe"


def load(name):
    with open(VERSIONS / name / f"{name}.json", encoding="utf-8-sig") as handle:
        return json.load(handle)


def library_path(lib):
    downloads = lib.get("downloads", {})
    artifact = downloads.get("artifact") or {}
    path = artifact.get("path")
    if not path:
        return None
    return LIBS / path


def main():
    base = load("1.21.1")
    forge = load("1.21.1-forge-52.1.21")

    classpath = []
    seen = set()

    def add(path):
        if path and path not in seen:
            seen.add(path)
            classpath.append(str(path))

    for source in (base, forge):
        for lib in source.get("libraries", []):
            candidate = library_path(lib)
            if candidate is None:
                continue
            if not candidate.exists():
                print(f"MISSING {candidate}", file=sys.stderr)
                continue
            add(candidate)

    add(VERSIONS / "1.21.1" / "1.21.1.jar")
    if not (VERSIONS / "1.21.1" / "1.21.1.jar").exists():
        print("missing vanilla client jar", file=sys.stderr)
        return 2

    def flatten(args):
        result = []
        for item in args or []:
            if isinstance(item, str):
                result.append(item)
            elif isinstance(item, list):
                result.extend(item)
        return result

    replacements = {
        "auth_player_name": "Dev",
        "version_name": "1.21.1-forge-52.1.21",
        "game_directory": str(GAME_DIR),
        "assets_root": str(ASSETS),
        "assets_index_name": base["assetIndex"]["id"],
        "auth_uuid": "00000000000000000000000000000000",
        "auth_access_token": "0",
        "clientid": "0",
        "auth_xuid": "0",
        "user_type": "legacy",
        "version_type": "release",
        "resolution_width": "854",
        "resolution_height": "480",
    }

    def substitute(value):
        for key, replacement in replacements.items():
            value = value.replace("${" + key + "}", replacement)
        return value

    game_args = []
    for source in (base, forge):
        game_args.extend(flatten(source.get("arguments", {}).get("game")))
    game_args = [substitute(value) for value in game_args]

    jvm_args = [
        "-Xmx2G",
        "-Djava.library.path=" + str(NATIVES),
        "-Dorg.lwjgl.librarypath=" + str(NATIVES),
        "-Djna.tmpdir=" + str(NATIVES),
        "-Dfml.ignoreInvalidMinecraftCertificates=true",
        "-Dtopolib.gui1211=true",
        "-Dtopolib.quickplay=true",
        "-Dminecraft.launcher.brand=topolib-dev",
        "-Dminecraft.launcher.version=1",
        "-cp",
        os.pathsep.join(classpath),
    ]

    # quick play to the standalone server when requested
    if "--multiplayer" in sys.argv:
        game_args.extend(["--quickPlayMultiplayer", "127.0.0.1:25575"])

    command = [JAVA] + jvm_args + [forge["mainClass"]] + game_args
    print("LAUNCH", " ".join(command[:8]), "...")
    return subprocess.call(command, cwd=str(HOME))


if __name__ == "__main__":
    raise SystemExit(main())
