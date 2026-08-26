# Saves whatever image is currently on the clipboard into docs\<name>.png
#
# Usage:  .\save-shot.ps1 score
# Capture with Windows+Shift+S first, then run this.
param([Parameter(Mandatory = $true)][string]$Name)

Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing

$img = [System.Windows.Forms.Clipboard]::GetImage()
if ($null -eq $img) {
    Write-Host "No image on the clipboard. Press Windows+Shift+S and capture an area first." -ForegroundColor Red
    exit 1
}

$dir = Join-Path $PSScriptRoot "docs"
if (-not (Test-Path $dir)) { New-Item -ItemType Directory -Path $dir | Out-Null }

$path = Join-Path $dir "screenshot-$Name.png"
$img.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
$img.Dispose()

$kb = [Math]::Round((Get-Item $path).Length / 1KB, 1)
Write-Host "Saved docs\screenshot-$Name.png  ($kb KB)" -ForegroundColor Green
