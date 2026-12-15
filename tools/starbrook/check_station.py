"""Run four independent Godot clients against a loopback Java server."""
import argparse
import os
from pathlib import Path
import shutil
import socket
import subprocess
import tempfile
import time

ROOT = Path(__file__).resolve().parents[2]
ENGINE = os.environ.get("GODOT") or shutil.which("godot") or str(Path.home()/"Downloads/Godot.app/Contents/MacOS/Godot")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--app", type=Path, help="Run the packaged macOS client and its bundled JAR")
    parser.add_argument("--late", action="store_true", help="Leave one traveller behind to check the next train")
    args = parser.parse_args()
    out = Path(tempfile.mkdtemp(prefix="station-", dir=ROOT/"build"))
    print(out, flush=True)
    with socket.socket() as probe:
        probe.bind(("127.0.0.1", 0))
        port = str(probe.getsockname()[1])
    env = {**os.environ, "JAVA_TOOL_OPTIONS": f'-Dstarisles.saves="{out / "saves"}"'}
    jar = ROOT/"build/StarIsles.jar"
    engine = ENGINE
    project = ["--path", str(ROOT/"godot")]
    if args.app:
        contents = args.app.resolve()/"Contents"
        jar = contents/"Resources/StarIsles.jar"
        engine = str(contents/"MacOS/Starbrook")
        project = []
    server = subprocess.Popen(["java", "-cp", str(jar), "arena.server.ServerMain",
                               port, "127.0.0.1"], cwd=ROOT)
    clients = []
    try:
        for n in range(4):
            video = ["--audio-driver", "Dummy"] if str(n) == os.getenv("CAPTURE_SEAT") else ["--headless"]
            with (out / f"{n}.log").open("w") as log:
                cmd = [engine, *video, "--max-fps", "60", *project, "--script",
                       str(ROOT/"godot/tests/verify_station.gd"), "--", str(n), port, str(out)]
                if args.late:
                    cmd.append("late")
                clients.append(subprocess.Popen(cmd, stdout=log, stderr=subprocess.STDOUT, cwd=out, env=env))
        deadline = time.monotonic() + 65
        for n, client in enumerate(clients):
            result = client.wait(timeout=max(1, deadline-time.monotonic()))
            log = (out/f"{n}.log").read_text()
            print(log)
            if result or "ERROR:" in log or f"STATION {n}" not in log:
                raise SystemExit(f"client {n} failed, see {out}")
    finally:
        for proc in clients+[server]:
            if proc.poll() is None:
                proc.terminate()
                proc.wait(timeout=5)


if __name__ == "__main__":
    main()
