# Arrays' App

Official desktop & mobile apps for [meter.freshkartbyarrays.store](https://meter.freshkartbyarrays.store/out-of-office/).

## Quick Terminal Install

### Linux (Arch / CachyOS / Ubuntu / Debian / Fedora / any distro) & macOS
```bash
curl -fsSL https://raw.githubusercontent.com/5ourav-dev/arrays-app/main/install.sh | bash
```
- **Linux**: Auto-detects `pacman`, `dpkg`, or installs universally to `~/.local/bin/arrays-app` with `.desktop` entry and icon.
- **macOS**: Auto-detects Apple Silicon (`arm64`) or Intel (`amd64`) and installs `/Applications/Arrays.app`.

### Windows (PowerShell)
```powershell
irm https://raw.githubusercontent.com/5ourav-dev/arrays-app/main/install.ps1 | iex
```
Downloads `Arrays.exe`, installs it to `%LOCALAPPDATA%\Programs\Arrays\Arrays.exe`, creates a Desktop shortcut, and launches it.

## Direct Downloads
All platform builds (`.exe`, `.pkg.tar.zst`, `.deb`, `.tar.gz`, `.app.zip`, `.apk`, and iOS `.mobileconfig`):
- https://github.com/5ourav-dev/arrays-app/releases/latest
