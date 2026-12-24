#!/usr/bin/env bash
set -euo pipefail

REPO="5ourav-dev/arrays-app"
API="https://api.github.com/repos/${REPO}/releases?per_page=15"
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT

OS="$(uname -s)"
ARCH="$(uname -m)"

echo "Installing Arrays' (${OS} / ${ARCH})..."

# Fetch recent releases so Android-only releases never break desktop installs
RELEASES_JSON="$(curl -fsSL "$API")"
get_url() {
  local pattern="$1"
  printf '%s' "$RELEASES_JSON" | python3 -c "
import sys, json, re
releases = json.load(sys.stdin)
for rel in releases:
    for a in rel.get('assets', []):
        if re.search(sys.argv[1], a['name']):
            print(a['browser_download_url'])
            sys.exit(0)
" "$pattern"
}

case "$OS" in
  Linux)
    if [[ "$ARCH" == "aarch64" || "$ARCH" == "arm64" ]]; then
      URL="$(get_url 'Arrays-linux-arm64$')"
      [[ -n "$URL" ]] || { echo "No ARM64 Linux build found."; exit 1; }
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
    [[ -n "$URL" ]] || { echo "No Linux x86_64 build found."; exit 1; }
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
    [[ -n "$URL" ]] || { echo "No macOS build found."; exit 1; }
    curl -fL "$URL" -o "$TMP/arrays.zip"
    unzip -qo "$TMP/arrays.zip" -d "$TMP"
    rm -rf "/Applications/Arrays.app"
    mv "$TMP/Arrays.app" "/Applications/Arrays.app"
    echo "Installed Arrays' to /Applications/Arrays.app"
    ;;

  *)
    echo "Unsupported OS: $OS"
    echo "Download manually: https://github.com/${REPO}/releases"
    exit 1
    ;;
esac
