# make-keystore.ps1 — generate the release signing keystore.
#
# USAGE (run manually — this script is never invoked by the build):
#   powershell -ExecutionPolicy Bypass -File .\tools\make-keystore.ps1
#   powershell -ExecutionPolicy Bypass -File .\tools\make-keystore.ps1 `
#       -StorePath keystore\release.keystore -Alias irctc-reminder `
#       -ValidityDays 3650
#
# The script:
#   1. Locates keytool (JAVA_HOME, then PATH, then Android Studio's bundled JBR).
#   2. Generates a 2048-bit RSA key pair with a 10-year validity (defaults).
#   3. Writes the credentials to keystore.properties at the repo root so
#      app/build.gradle.kts can wire signingConfigs.release.
#
# SECURITY:
#   - keystore.properties and *.keystore are gitignored - NEVER commit them.
#   - If -Password is not supplied, keytool prompts (input hidden) and you
#     re-enter the password when asked for keystore.properties.
#   - Pass -Password ONLY for throwaway local test keystores; it is visible
#     in process command lines and shell history.
#
# To rotate or recreate: delete keystore\release.keystore + keystore.properties
# and run again. Changing the keystore after shipping v1.0 invalidates
# upgrades to the same applicationId - treat the keystore as a long-lived asset.

param(
    [string]$StorePath = "keystore\release.keystore",
    [string]$Alias = "irctc-reminder",
    [int]$ValidityDays = 3650,
    [int]$KeySize = 2048,
    [string]$Password = "",
    [string]$DName = "CN=IRCTC Booking Reminder, OU=Mobile, O=TicketReminder, L=Bengaluru, S=Karnataka, C=IN"
)

$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")

# Normalize path separators: keystore.properties is a Java .properties file,
# where backslash is an escape character ('\r' would become a carriage return).
$StorePath = $StorePath -replace '\\', '/'

# --- locate keytool ---------------------------------------------------------
function Find-Keytool {
    $candidates = @()
    if ($env:JAVA_HOME) { $candidates += (Join-Path $env:JAVA_HOME "bin\keytool.exe") }
    $candidates += "keytool.exe"  # PATH lookup via Get-Command
    $jbr = "$env:ProgramFiles\Android\Android Studio\jbr\bin\keytool.exe"
    if (Test-Path $jbr) { $candidates += $jbr }

    foreach ($c in $candidates) {
        $cmd = Get-Command $c -ErrorAction SilentlyContinue
        if ($cmd) { return $cmd.Source }
    }
    throw "keytool not found. Install a JDK 17+ or set JAVA_HOME."
}

$keytool = Find-Keytool
Write-Host "Using keytool: $keytool"

# --- password ---------------------------------------------------------------
$prompted = $false
if ([string]::IsNullOrEmpty($Password)) {
    $secure = Read-Host "Keystore/key password (input hidden)" -AsSecureString
    $Password = [System.Net.NetworkCredential]::new("", $secure).Password
    $prompted = $true
    if ($Password.Length -lt 6) { throw "Password must be at least 6 characters (keytool requirement)." }
}

# --- generate ---------------------------------------------------------------
$storeDir = Split-Path $StorePath
if ($storeDir -and -not (Test-Path $storeDir)) {
    New-Item -ItemType Directory -Path $storeDir | Out-Null
}

& $keytool -genkeypair -v `
    -keystore $StorePath `
    -alias $Alias `
    -keyalg RSA -keysize $KeySize `
    -validity $ValidityDays `
    -storepass $Password -keypass $Password `
    -dname $DName

if ($LASTEXITCODE -ne 0) { throw "keytool failed with exit code $LASTEXITCODE." }
Write-Host ""
Write-Host "Keystore written: $StorePath (RSA $KeySize, $ValidityDays days, alias '$Alias')"

# --- keystore.properties -----------------------------------------------------
$propsPath = "keystore.properties"
@"
storeFile=$StorePath
storePassword=$Password
keyAlias=$Alias
keyPassword=$Password
"@ | Set-Content -Path $propsPath -Encoding ASCII
Write-Host "Credentials written: $propsPath"
Write-Host "Credentials written: $propsPath"
Write-Host "Both files are gitignored - do not commit, do not lose the keystore."
