$ErrorActionPreference = "Stop"
$Repo = "5ourav-dev/arrays-app"
$Releases = Invoke-RestMethod "https://api.github.com/repos/$Repo/releases?per_page=15"
$Asset = $null
foreach ($Rel in $Releases) {
    $Found = $Rel.assets | Where-Object { $_.name -like "*windows*.exe" } | Select-Object -First 1
    if ($Found) { $Asset = $Found; break }
}

if (-not $Asset) {
    Write-Error "Could not find Windows .exe in recent releases."
    exit 1
}

$Dir = Join-Path $env:LOCALAPPDATA "Programs\Arrays"
New-Item -ItemType Directory -Force -Path $Dir | Out-Null
$Exe = Join-Path $Dir "Arrays.exe"

Write-Host "Downloading $($Asset.name)..."
Invoke-WebRequest -Uri $Asset.browser_download_url -OutFile $Exe

$WshShell = New-Object -ComObject WScript.Shell
$Shortcut = $WshShell.CreateShortcut((Join-Path ([Environment]::GetFolderPath("Desktop")) "Arrays.lnk"))
$Shortcut.TargetPath = $Exe
$Shortcut.WorkingDirectory = $Dir
$Shortcut.IconLocation = $Exe
$Shortcut.Save()

Write-Host "Installed Arrays' to $Exe and added a Desktop shortcut!" -ForegroundColor Green
Start-Process $Exe
