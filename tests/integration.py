import io
import os
from pathlib import Path
import sys
import tempfile
from unittest.mock import patch

sys.path.insert(0, sys.argv[1])
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "src"))
import bridge
import tyut_vpn4openconnect_helper as vpn

with tempfile.TemporaryDirectory() as folder:
    fake = Path(folder) / "openconnect"
    fake.write_text("""#!/bin/sh
read -r secret
[ "$secret" = dummy ] || exit 1
echo ok > "$0.ready"
exec sleep 10
""")
    fake.chmod(0o700)
    vpn.OPENCONNECT = str(fake)
    vpn.CAFILE = Path(sys.argv[1]) / "gsrsaovsslca2018.pem"
    vpn.INTERFACE = "lo"  # existing interface, no network changes
    payload = b'{"gateway":"vpn1.tyut.edu.cn","username":"tester","password":"dummy"}\n'
    states = []
    with patch.object(bridge, "send", states.append), patch("sys.stdin", io.TextIOWrapper(io.BytesIO(payload))), patch("select.select", side_effect=lambda *args: (os.path.isfile(str(fake)+".ready"), [], [])):
        bridge.session(vpn)
    assert states == ["connected", "disconnected"], states
    for invalid in [payload.replace(b"vpn1", b"other"), payload.replace(b"dummy", b"")]:
        with patch("sys.stdin", io.TextIOWrapper(io.BytesIO(invalid))):
            try:
                bridge.session(vpn)
            except ValueError:
                continue
            raise AssertionError("invalid login accepted")
