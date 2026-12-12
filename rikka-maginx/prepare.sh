#!/usr/bin/env bash
# Reconstruct the pinned experimental source tree into a NEW directory.
set -euo pipefail
if [ "$#" -lt 1 ] || [ "$#" -gt 2 ]; then
  echo "Usage: $0 NEW_DIRECTORY [verified-upstream-tarball]" >&2; exit 2
fi
root=$(cd "$(dirname "$0")" && pwd)
dest=$1
if [ -e "$dest" ] || [ -L "$dest" ]; then
  echo "Refusing to overwrite an existing path: $dest" >&2; exit 1
fi
sha=c09f7b06758ddf5986275f3d83d2f60c0d1bfe5a04fe4afb08e37cd2b7c7a7eb
if [ "$#" -eq 2 ]; then
  archive=$2
else
  archive=$(mktemp)
  trap 'rm -f "$archive"' EXIT
  curl --fail --location --silent --show-error \
    'https://codeload.github.com/Divinemaginmc/MaginX/tar.gz/f518b50bcc443c346606f48e82e9b49257e37f74' -o "$archive"
fi
printf '%s  %s\n' "$sha" "$archive" | sha256sum -c -
mkdir -p "$dest"
tar -xzf "$archive" --strip-components=1 -C "$dest"
(cd "$dest" && git apply --check "$root/patches/0001-maginx-foundation.patch" && git apply "$root/patches/0001-maginx-foundation.patch")
printf 'Prepared experimental MAGIN X source at %s\n' "$dest"
