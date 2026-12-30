# One-time setup so GitHub can build the signed AAB without the laptop.
# Copies each of the three secrets to the clipboard, one at a time, for you to paste into GitHub.
# It sends nothing anywhere and never shows a secret on screen.
# Run from the project folder:  powershell -ExecutionPolicy Bypass -File scripts\phone-build-setup.ps1
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$page = 'https://github.com/mrudulraval74/fitdecoded.india/settings/secrets/actions/new'

$keyLines = @(Get-Content (Join-Path $root 'keystore.properties'))
$storeLine = $keyLines | Where-Object { $_ -match '^\s*storeFile\s*[=:]' } | Select-Object -First 1
if (-not $storeLine) { throw 'keystore.properties has no storeFile line.' }
# Java properties files write a backslash as two and a colon as "\:".
$store = ($storeLine -replace '^\s*storeFile\s*[=:]\s*', '').Trim().Replace('\\', '/').Replace('\:', ':')
if (-not [IO.Path]::IsPathRooted($store)) { $store = Join-Path $root $store }
if (-not (Test-Path -LiteralPath $store)) { throw "Signing key not found: $store" }

# The SDK path is only for this laptop, and the Gemini key must never leave it.
$localLines = @(Get-Content (Join-Path $root 'local.properties') |
    Where-Object { $_ -notmatch '^\s*#' -and $_ -notmatch '^\s*(sdk\.dir|gemini\.api\.key)\s*[=:]' })

$secrets = @(
    @('KEYSTORE_BASE64', [Convert]::ToBase64String([IO.File]::ReadAllBytes($store))),
    @('KEYSTORE_PROPERTIES', ($keyLines -join "`n")),
    @('LOCAL_PROPERTIES', ($localLines -join "`n"))
)

try {
    foreach ($s in $secrets) {
        Set-Clipboard -Value $s[1]
        Start-Process $page
        Write-Host ''
        Write-Host "Name:   $($s[0])"
        Write-Host 'Secret: already copied. Click the Secret box and press Ctrl+V, then click "Add secret".'
        [void](Read-Host 'Press Enter here after you have added it')
    }
} finally {
    Set-Clipboard -Value ' '
}
Write-Host 'Done. If clipboard history (Win+V) is on, clear it now.'
