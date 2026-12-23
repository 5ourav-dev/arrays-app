#!/usr/bin/env bash
set -euo pipefail

REPO="5ourav-dev/arrays-app"
API="https://api.github.com/repos/${REPO}/releases/latest"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

OS="$(uname -s)"
ARCH="$(uname -m)"

echo "Installing Arrays' (${OS} / ${ARCH})..."

# Fetch latest release tag & asset URL
RELEASE_JSON="$(curl -fsSL "$API")"
get_url() {
  local pattern="$1"
  printf '%s' "$RELEASE_JSON" | python3 -c "
import sys, json, re
d = json.load(sys.stdin)
for a in d.get('assets', []):
    if re.search(sys.argv[1], a['name']):
        print(a['browser_download_url'])
        break
" "$pattern"
}

case "$OS" in
  Linux)
    if [[ "$ARCH" == "aarch64" || "$ARCH" == "arm64" ]]; then
      URL="$(get_url 'Arrays-linux-arm64$')"
      mkdir -p "$HOME/.local/bin"
      curl -fL "$URL" -o "$HOME/.local/bin/arrays-app"
      chmod +x "$HOME/.local/bin/arrays-app"
      echo "Installed to $HOME/.local/bin/arrays-app"
      exit 0
    fi

    if command -v pacman >/dev/null 2>&1; then
      URL="$(get_url 'linux-x86_64\.pkg\.tar\.zst$')"
      if [[ -n "$URL" ]]; then
        curl -fL "$URL" -o "$TMP/arrays.pkg.tar.zst"
        sudo pacman -U --noconfirm "$TMP/arrays.pkg.tar.zst"
        echo "Installed Arrays' via pacman!"
        exit 0
      fi
    elif command -v dpkg >/dev/null 2>&1; then
      URL="$(get_url 'linux-x86_64\.deb$')"
      if [[ -n "$URL" ]]; then
        curl -fL "$URL" -o "$TMP/arrays.deb"
        sudo dpkg -i "$TMP/arrays.deb" || true
        echo "Installed Arrays' via dpkg!"
        exit 0
      fi
    fi

    URL="$(get_url 'linux-x86_64\.tar\.gz$')"
    curl -fL "$URL" -o "$TMP/arrays.tar.gz"
    tar -xzf "$TMP/arrays.tar.gz" -C "$TMP"
    cd "$TMP"/Arrays-*
    bash ./install.sh
    ;;

  Darwin)
    if [[ "$ARCH" == "arm64" ]]; then
      URL="$(get_url 'Arrays-macos-arm64\.app\.zip$')"
    else
      URL="$(get_url 'Arrays-macos-amd64\.app\.zip$')"
    fi
    curl -fL "$URL" -o "$TMP/arrays.zip"
    unzip -qo "$TMP/arrays.zip" -d "$TMP"
    rm -rf "/Applications/Arrays.app"
    mv "$TMP/Arrays.app" "/Applications/Arrays.app"
    echo "Installed Arrays' to /Applications/Arrays.app"
    ;;

  *)
    echo "Unsupported OS: $OS"
    echo "Download manually: https://github.com/${REPO}/releases/latest"
    exit 1
    ;;
esac
