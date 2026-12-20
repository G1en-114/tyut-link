#!/usr/bin/python3 -I
"""One authorized session. EOF from the desktop always requests cleanup."""
import contextlib
import json
import os
from pathlib import Path
import select
import sys
import time


def send(state):
    print(json.dumps({"state": state}), file=sys.__stdout__, flush=True)


def session(vpn):
    manager = vpn.VPNManager()
    try:
        data = json.loads(sys.stdin.buffer.readline(16384))
        gateway = data["gateway"]
        if gateway not in ("vpn1.tyut.edu.cn", "vpn3.tyut.edu.cn"):
            raise ValueError
        method = data.get("method", vpn.DEFAULT_METHOD)
        result = manager.start(gateway=gateway,
                               username=vpn.validate_username(data["username"]),
                               password=vpn.validate_password(data["password"]),
                               method=vpn.validate_method(method))
        del data
        if "error" in result:
            raise RuntimeError
        previous = None
        deadline = time.monotonic() + 60
        while True:
            state = manager.status()["state"]
            if state != previous:
                send(state)
                previous = state
            if state in ("error", "disconnected"):
                return
            if state == "connecting" and time.monotonic() > deadline:
                send("timeout")
                return
            if select.select([sys.stdin], [], [], 0.4)[0]:
                break
    finally:
        manager.stop()
    send("disconnected")


if __name__ == "__main__":
    base = Path(__file__).resolve().parent
    os.environ.clear()
    os.environ.update(PATH="/usr/sbin:/usr/bin:/sbin:/bin", LANG="C.UTF-8")
    sys.path.insert(0, str(base))
    with open(os.devnull, "w") as sink, contextlib.redirect_stdout(sink):
        import tyut_vpn4openconnect_helper as vpn
        vpn.CAFILE = base / "gsrsaovsslca2018.pem"
        if not vpn.CAFILE.is_file():
            sys.exit(1)
        try:
            send("ready")
            session(vpn)
        except (ValueError, TypeError, KeyError, RuntimeError, OSError):
            sys.exit(1)
