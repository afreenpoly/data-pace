# Run after assembleRelease. The signing identity stays on this Windows account.
[CmdletBinding()]
param([switch]$CreateKey)

$ErrorActionPreference = 'Stop'
if ($env:OS -ne 'Windows_NT') { throw 'This helper needs Windows DPAPI.' }
$root = Split-Path $PSScriptRoot -Parent
$output = Join-Path $root 'app\build\outputs\apk\release'
$apk = Join-Path $output 'app-release-unsigned.apk'
$signed = Join-Path $output 'DataPace.apk'
$tools = Join-Path $env:ANDROID_HOME 'build-tools\35.0.0'
$signer = Join-Path $tools 'apksigner.bat'
$keytool = Join-Path $env:JAVA_HOME 'bin\keytool.exe'
$folder = Join-Path $env:LOCALAPPDATA 'DataPace\Signing'
$store = Join-Path $folder 'release.p12'
$protected = Join-Path $folder 'password.dpapi'

foreach ($path in @($apk, $signer, $keytool)) {
    if (!(Test-Path -LiteralPath $path -PathType Leaf)) { throw "Missing $path" }
}
& "$tools\zipalign.exe" -c -v 4 $apk | Select-Object -Last 1
if ($LASTEXITCODE) { throw 'The release APK is not aligned.' }

try {
    if ($CreateKey) {
        if ((Test-Path -LiteralPath $store) -or (Test-Path -LiteralPath $protected)) {
            throw 'Signing files already exist. Omit -CreateKey to reuse them.'
        }
        New-Item -Path $folder -ItemType Directory -Force | Out-Null
        $random = [byte[]]::new(32)
        $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
        try { $rng.GetBytes($random) } finally { $rng.Dispose() }
        $env:DATAPACE_SIGNING_PASSWORD = [Convert]::ToBase64String($random)
        $secret = ConvertTo-SecureString $env:DATAPACE_SIGNING_PASSWORD -AsPlainText -Force
        ConvertFrom-SecureString $secret | Set-Content -LiteralPath $protected -Encoding ASCII
        & $keytool -genkeypair -keystore $store -storetype PKCS12 -alias datapace `
            -storepass:env DATAPACE_SIGNING_PASSWORD -keyalg RSA -keysize 3072 `
            -dname 'CN=Data Pace' -validity 12000
        if ($LASTEXITCODE) { throw 'Key creation failed.' }
    } else {
        if (!(Test-Path -LiteralPath $store) -or !(Test-Path -LiteralPath $protected)) {
            throw 'Restore the original signing files. Use -CreateKey only for a new identity.'
        }
        $secret = Get-Content -LiteralPath $protected | ConvertTo-SecureString
        $env:DATAPACE_SIGNING_PASSWORD = [Net.NetworkCredential]::new('', $secret).Password
    }
    & $signer sign --ks $store --ks-key-alias datapace --ks-pass env:DATAPACE_SIGNING_PASSWORD `
        --out $signed $apk
    if ($LASTEXITCODE) { throw 'Signing failed.' }
} finally {
    $env:DATAPACE_SIGNING_PASSWORD = $null
    if ($secret) { $secret.Dispose() }
}
& $signer verify --verbose --print-certs $signed
if ($LASTEXITCODE) { throw 'Signature verification failed.' }
Get-FileHash -LiteralPath $signed -Algorithm SHA256
