#!/bin/zsh
# Installs MTKClient (bkerler/mtkclient) into device/tools with its own venv.
set -euo pipefail
TOOLS=${0:A:h}/../tools
mkdir -p $TOOLS && cd $TOOLS

brew list libusb >/dev/null 2>&1 || brew install libusb
[[ -d mtkclient ]] || git clone --depth 1 https://github.com/bkerler/mtkclient.git
[[ -d venv ]] || /opt/homebrew/bin/python3.11 -m venv venv
./venv/bin/pip install -q --upgrade pip
./venv/bin/pip install -q -r mtkclient/requirements.txt
./venv/bin/pip install -q -e ./mtkclient

# FUSE mount support is optional; without macFUSE the import raises OSError.
H=mtkclient/mtkclient/Library/DA/mtk_da_handler.py
grep -q "Local patch: FUSE" $H || ./venv/bin/python - "$H" <<'PY'
import sys
p = sys.argv[1]
s = open(p).read()
s = s.replace("""from mtkclient.Library.Filesystem.mtkdafs import MtkDaFS

try:
    from mfusepy import FUSE
except ImportError:
    FUSE = None""", """# Local patch: FUSE mount support is optional (no macFUSE installed on this Mac).
try:
    from mtkclient.Library.Filesystem.mtkdafs import MtkDaFS
    from mfusepy import FUSE
except (ImportError, OSError):
    MtkDaFS = None
    FUSE = None""")
open(p, "w").write(s)
PY

${0:A:h}/mtk --help | head -3 && echo "mtkclient ready: ${0:A:h}/mtk"
