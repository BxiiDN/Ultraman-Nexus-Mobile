#!/usr/bin/env bash
# Makes a small disc image with a SYSTEM.CNF naming the Ultraman Nexus boot file, to test that the app
# reads an ISO and its serial. It holds no game code or data: the boot file is a line of text.
set -euo pipefail
OUT="$1"; D="$(mktemp -d)"; trap 'rm -rf "$D"' EXIT
printf 'BOOT2 = cdrom0:\\SLPS_204.20;1\r\nVER = 1.00\r\nVMODE = NTSC\r\n' > "$D/SYSTEM.CNF"
echo "Test disc for Ultraman Nexus PS2. Not a game." > "$D/SLPS_204.20"
head -c 3000000 /dev/zero > "$D/PADDING.DAT"
genisoimage -quiet -iso-level 1 -V NEXUS_TEST -o "$OUT" "$D"
