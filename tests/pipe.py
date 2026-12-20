"""Run the isolated bridge with a local stand-in for the upstream VPN process."""
import json
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile

with tempfile.TemporaryDirectory() as temp:
    root = Path(temp)
    source = Path(sys.argv[1])
    for filename in ["bridge.py", "gsrsaovsslca2018.pem", "tyut_vpn4openconnect_helper.py"]:
        shutil.copyfile(source / filename, root / filename)
    # Only the temporary test copy has a simulated executable and interface.
    with (root / "tyut_vpn4openconnect_helper.py").open("a") as file:
        file.write("\nOPENCONNECT = str(Path(__file__).with_name('fake'))\nINTERFACE = 'lo'\n")
    fake = root / "fake"
    fake.write_text("""#!/bin/sh
read -r secret
[ "$secret" = dummy ] || exit 1
echo "sensitive mock output"
exec sleep 10
""")
    fake.chmod(0o700)
    login = {"gateway": "vpn3.tyut.edu.cn", "username": "student", "password": "dummy"}
    with subprocess.Popen([sys.executable, "-I", root / "bridge.py"], text=True,
                          stdin=subprocess.PIPE, stdout=subprocess.PIPE,
                          stderr=subprocess.PIPE) as proc:
        assert json.loads(proc.stdout.readline()) == {"state": "ready"}
        print(json.dumps(login), file=proc.stdin, flush=True)
        assert json.loads(proc.stdout.readline()) == {"state": "connected"}
        proc.stdin.close()
        assert proc.wait(timeout=12) == 0
        assert json.loads(proc.stdout.read()) == {"state": "disconnected"}
        assert not proc.stderr.read()
