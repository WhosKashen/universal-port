#!/usr/bin/env bash
# Usage: scripts/verify-elf-arch.sh <file.so> -- fails unless the ELF is AArch64.
set -euo pipefail
out="$(file -b "$1")"; echo "$out"
echo "$out" | grep -q "ARM aarch64" || { echo "NOT an ARM64 binary"; exit 1; }
