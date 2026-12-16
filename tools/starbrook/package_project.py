"""Create a standalone Godot project ZIP alongside the staged macOS app."""
import argparse
from hashlib import sha256
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZIP_STORED, ZipFile


LAUNCHER = "launch/macos/星涧驿.command"


def private_file(path: Path) -> bool:
    """Keep local notes, player data and credentials out of distribution ZIPs."""
    name = path.name.casefold()
    return (name in {"agents.md", "handoff.md", "architecture.md", "续接.md",
                     "desktop.prefs", "journey.json", "graphics.cfg", "arena-reception.cfg",
                     "export_credentials.cfg", ".env"}
            or name.startswith(".env.") or ".team." in name
            or name.endswith((".team", ".log", ".bak", ".bundle", ".pem", ".key",
                              ".p12", ".pfx", ".jks", ".keystore")))


def project_files(root: Path) -> dict[str, Path]:
    """Share one clean project file list between both release formats."""
    skip = {".godot", ".DS_Store", ".git", ".godot_export", "export_credentials.cfg"}
    entries = {}
    for path in root.rglob("*"):
        name = path.relative_to(root)
        if skip.intersection(name.parts) or private_file(path) or path.name.endswith(".tmp"):
            continue
        if path.is_symlink():
            raise ValueError(f"Unexpected symlink in project: {name}")
        if path.is_file():
            entries[name.as_posix()] = path
    for need in ("project.godot", "starbrook.tscn", "map/starbrook.scn", LAUNCHER):
        if need not in entries:
            raise FileNotFoundError(need)
    return entries


def package(root: Path, target: Path) -> None:
    entries = project_files(root)
    if target.resolve().is_relative_to(root):
        raise ValueError("Choose an output outside the project")
    target.parent.mkdir(parents=True, exist_ok=True)
    with ZipFile(target, "x", compression=ZIP_DEFLATED, compresslevel=7) as archive:
        for name, path in sorted(entries.items()):
            method = ZIP_STORED if name.endswith((".png", ".scn")) else ZIP_DEFLATED
            archive.write(path, name, compress_type=method)
    with ZipFile(target) as archive:
        if archive.testzip() or archive.namelist() != sorted(entries):
            raise ValueError("Invalid ZIP contents")
        for name, path in entries.items():
            if archive.read(name) != path.read_bytes():
                raise ValueError(f"ZIP differs from project: {name}")
        if not ((archive.getinfo(LAUNCHER).external_attr >> 16) & 0o111):
            raise ValueError("Launcher lost execute permission")
    print(f"{len(entries)} files, {target.stat().st_size} bytes, SHA-256 {sha256(target.read_bytes()).hexdigest()}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path, help="Path for a new .zip file")
    args = parser.parse_args()
    package(Path(__file__).resolve().parents[2] / "godot", args.output)
