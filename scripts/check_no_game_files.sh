#!/usr/bin/env bash
# Fails if a game image, PS2 BIOS or save is in the given folder's tracked files, by name or by content.
set -euo pipefail
cd "${1:-.}"
bad=0
while IFS= read -r -d '' f; do
	case "${f,,}" in
		*.iso|*.chd|*.cso|*.zso|*.nrg|*.mdf|*.ps2|*.p2s|*.rom0|*.rom1|*.rom2|*.erom|*scph*) echo "not allowed: $f"; bad=1 ;;
	esac
	# A PS2 BIOS is 4 MB and names its RESET/ROMDIR modules near the start; an ISO 9660 image says CD001.
	size=$(stat -c %s -- "$f")
	if (( size >= 4194304 )) && head -c 1048576 -- "$f" | grep -qa 'ROMDIR'; then echo "looks like a BIOS: $f"; bad=1; fi
	if (( size > 40000 )) && [[ "$(dd if="$f" bs=1 skip=32769 count=5 2>/dev/null | tr -d '\0')" == CD001 ]]; then echo "looks like an ISO: $f"; bad=1; fi
done < <(git ls-files -z)
exit "$bad"
