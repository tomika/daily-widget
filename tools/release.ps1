# Builds the signed app bundle for Google Play. Started by release.bat; "release.bat help" lists the options.
#
# keystore.properties, which git ignores, remembers the key. Its passwords are encrypted by Windows (DPAPI):
# only this user can read them, and only on this computer. They reach the Java tools as environment variables,
# so they appear neither in the list of processes nor in the environment of Gradle.
param([string]$Release = '')

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Security
$root = Split-Path -Parent $PSScriptRoot
$keyFile = Join-Path $root 'keystore.properties'
$versionFile = Join-Path $root 'version.properties'

function Stop-Release([string]$message) {
    Write-Host $message -ForegroundColor Red
    exit 1
}

function Read-Properties([string]$file) {
    $values = @{}
    if (Test-Path -LiteralPath $file) {
        foreach ($line in [IO.File]::ReadAllLines($file)) {
            if ($line -match '^\s*([^#=\s][^=]*?)\s*=(.*)$') { $values[$Matches[1]] = $Matches[2].Trim() }
        }
    }
    $values
}

# --- Version

function Get-VersionParts([string]$name) {
    if ($name -notmatch '^(\d{1,4})\.(\d{1,3})\.(\d{1,3})$') { return $null }
    $parts = [int]$Matches[1], [int]$Matches[2], [int]$Matches[3]
    # Google Play accepts version codes up to 2100000000.
    if ($parts[0] -gt 2099 -or ($parts | Measure-Object -Sum).Sum -eq 0) { return $null }
    $parts
}

# The same formula as in app/build.gradle.kts.
function Get-VersionCode($parts) { $parts[0] * 1000000 + $parts[1] * 1000 + $parts[2] }

function Get-NextVersion([string]$wanted) {
    $saved = Read-Properties $versionFile
    $current = Get-VersionParts $saved['versionName']
    if (!$current) { Stop-Release "version.properties needs a versionName such as 1.2.3." }
    $released = $saved['released'] -eq 'true'
    $major, $minor, $patch = $current
    switch ($wanted) {
        'major' { $next = ($major + 1), 0, 0 }
        'minor' { $next = $major, ($minor + 1), 0 }
        ''      { $next = if ($released) { $major, $minor, ($patch + 1) } else { $current } }
        default {
            $next = Get-VersionParts $wanted
            if (!$next) { Show-Help; exit 1 }
            if ($released -and (Get-VersionCode $next) -lt (Get-VersionCode $current)) {
                Stop-Release "$wanted is older than the last release, $($current -join '.'). Google Play only accepts newer ones."
            }
        }
    }
    $name = $next -join '.'
    if (!(Get-VersionParts $name)) { Stop-Release "$name is too large: the parts after the first one end at 999." }
    $name
}

function Show-Help {
    Write-Host @'
release.bat          the next version: 1.2.3 becomes 1.2.4
release.bat minor    1.2.3 becomes 1.3.0
release.bat major    1.2.3 becomes 2.0.0
release.bat 1.4.0    exactly this version; the last one can be built again this way
'@
}

# --- Signing

function Protect-Text([string]$text) {
    [Convert]::ToBase64String([Security.Cryptography.ProtectedData]::Protect([Text.Encoding]::UTF8.GetBytes($text), $null, 'CurrentUser'))
}

# Empty when it was encrypted by another user or on another computer.
function Unprotect-Text([string]$text) {
    if (!$text) { return '' }
    try { [Text.Encoding]::UTF8.GetString([Security.Cryptography.ProtectedData]::Unprotect([Convert]::FromBase64String($text), $null, 'CurrentUser')) }
    catch { '' }
}

function Read-Password([string]$prompt) { (New-Object Net.NetworkCredential('', (Read-Host $prompt -AsSecureString))).Password }

# Runs a Java tool with the passwords and gives back its output; $LASTEXITCODE tells whether it worked.
function Invoke-Signer([string]$tool, $key, [string[]]$arguments) {
    $env:RELEASE_STORE_PASSWORD = $key.StorePassword
    $env:RELEASE_KEY_PASSWORD = $key.KeyPassword
    try {
        $passwords = @('-keystore', $key.File, '-storepass:env', 'RELEASE_STORE_PASSWORD')
        if ($key.KeyPassword) { $passwords += '-keypass:env', 'RELEASE_KEY_PASSWORD' }
        # The empty input keeps the tool from waiting for a password on its own.
        '' | & (Join-Path $env:JAVA_HOME "bin\$tool.exe") $passwords $arguments
    } finally { Remove-Item Env:RELEASE_STORE_PASSWORD, Env:RELEASE_KEY_PASSWORD -ErrorAction SilentlyContinue }
}

function Invoke-Sign($key, [string]$from, [string]$to) {
    Invoke-Signer 'jarsigner' $key @('-sigalg', 'SHA256withRSA', '-digestalg', 'SHA-256', '-signedjar', $to, $from, $key.Alias)
}

# Signs a tiny file, so that a wrong password shows before the build and not after it.
function Test-Key($key) {
    $folder = Join-Path ([IO.Path]::GetTempPath()) ([Guid]::NewGuid())
    New-Item -ItemType Directory $folder | Out-Null
    try {
        Add-Type -AssemblyName System.IO.Compression.FileSystem
        New-Item -ItemType Directory "$folder\in" | Out-Null
        [IO.File]::WriteAllText("$folder\in\test.txt", 'test')
        [IO.Compression.ZipFile]::CreateFromDirectory("$folder\in", "$folder\test.jar")
        Invoke-Sign $key "$folder\test.jar" "$folder\signed.jar" | Out-Null
        $LASTEXITCODE -eq 0
    } finally { Remove-Item -LiteralPath $folder -Recurse -Force }
}

function Get-Key {
    $saved = Read-Properties $keyFile
    $key = @{
        File = $saved['storeFile']; Alias = $saved['keyAlias']
        StorePassword = Unprotect-Text $saved['storePasswordEncrypted']; KeyPassword = Unprotect-Text $saved['keyPasswordEncrypted']
    }
    $changed = $false
    if (!$key.File -or !$key.Alias) {
        Write-Host "The upload key is needed for signing. If you have none yet, create it with:"
        Write-Host "  `"$env:JAVA_HOME\bin\keytool`" -genkeypair -v -keystore `"$env:USERPROFILE\upload.jks`" -alias upload -keyalg RSA -keysize 4096 -validity 10000"
        Write-Host "Keep the key and its password safe, and never put them into this folder.`n"
        $key.File = (Read-Host 'Path of the keystore (.jks)').Trim().Trim('"')
        $key.Alias = (Read-Host 'Alias of the key').Trim()
        $changed = $true
    }
    if (!$key.File -or !$key.Alias) { Stop-Release 'Both the keystore and the alias are needed.' }
    $key.File = [IO.Path]::Combine($root, $key.File)
    if (!(Test-Path -LiteralPath $key.File -PathType Leaf)) {
        Stop-Release "The keystore $($key.File) does not exist. If it has moved, correct its path in keystore.properties."
    }
    for ($try = 1; !$key.StorePassword -or !(Test-Key $key); $try++) {
        if ($try -gt 3) { Stop-Release "The key cannot be used. Check the password, the keystore $($key.File) and the alias `"$($key.Alias)`"." }
        if ($key.StorePassword) { Write-Host 'The key cannot be used with this password.' -ForegroundColor Yellow }
        $changed = $true
        $key.StorePassword = Read-Password "Password of the keystore $($key.File)"
        $key.KeyPassword = ''
        if (!$key.StorePassword) { continue }
        # Older keystores may have a password of its own for each key.
        Invoke-Signer 'keytool' $key @('-list', '-alias', $key.Alias) | Out-Null
        if ($LASTEXITCODE -eq 0 -and !(Test-Key $key)) { $key.KeyPassword = Read-Password "Password of the key $($key.Alias)" }
    }
    if ($changed) {
        $lines = @('# Written by release.bat. The passwords can only be decrypted by this Windows user on this computer.',
            "storeFile=$($key.File)", "keyAlias=$($key.Alias)", "storePasswordEncrypted=$(Protect-Text $key.StorePassword)")
        if ($key.KeyPassword) { $lines += "keyPasswordEncrypted=$(Protect-Text $key.KeyPassword)" }
        [IO.File]::WriteAllLines($keyFile, $lines)
        Write-Host 'The password is remembered, encrypted, in keystore.properties.'
    }
    $key
}

# --- The release

if ($Release -in 'help', '-h', '--help', '/?') { Show-Help; exit 0 }
if (!$env:JAVA_HOME) { $env:JAVA_HOME = "$env:ProgramFiles\Android\Android Studio\jbr" }
if (!(Test-Path -LiteralPath "$env:JAVA_HOME\bin\jarsigner.exe")) {
    Stop-Release "No JDK found in `"$env:JAVA_HOME`". Set JAVA_HOME to a JDK, for example the jbr folder of Android Studio."
}
$name = Get-NextVersion $Release
$code = Get-VersionCode (Get-VersionParts $name)
$key = Get-Key

Write-Host "Building version $name ($code)"
& "$root\gradlew.bat" -p $root testDebugUnitTest bundleRelease "-PreleaseVersion=$name"
if ($LASTEXITCODE -ne 0) { Stop-Release 'Build failed. The version has not changed.' }

$folder = Join-Path $root 'release'
New-Item -ItemType Directory -Force $folder | Out-Null
$bundle = Join-Path $folder "daily-widget-$name.aab"
$unfinished = "$bundle.tmp"
try {
    $output = Invoke-Sign $key "$root\app\build\outputs\bundle\release\app-release.aab" $unfinished
    $signed = $LASTEXITCODE -eq 0
    if ($signed) { $signed = [bool]((& "$env:JAVA_HOME\bin\jarsigner.exe" -verify $unfinished) -match '^jar verified') }
    if (!$signed) { $output | Write-Host; Stop-Release 'Signing failed. The version has not changed.' }
    Move-Item -LiteralPath $unfinished $bundle -Force
} finally { Remove-Item -LiteralPath $unfinished -ErrorAction SilentlyContinue }

[IO.File]::WriteAllText($versionFile, ("# Changed by release.bat. The version code is calculated from the name: 1.2.3 becomes 1002003.`n" +
    "versionName=$name`n# Whether a bundle of this version has been made; if so, release.bat goes on with the next one.`nreleased=true`n"))
Write-Host "`nReady to upload: $bundle" -ForegroundColor Green
Write-Host 'Commit version.properties, so that the next release goes on from here.'
