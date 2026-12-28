# Run once. Makes the key that signs Spendember releases and saves it as GitHub secrets.
# Back up the key file and its password: without them, a new version cannot update the installed app.
$ErrorActionPreference = 'Stop'
$repo = 'snehangshu2002/spendember'
$folder = Join-Path $HOME 'moneytrail-signing'
$keystore = Join-Path $folder 'moneytrail-release.jks'
$jdk = if ($env:MT_JDK) { $env:MT_JDK } else { 'C:\Program Files\Android\Android Studio\jbr' }
$OutputEncoding = [Text.Encoding]::ASCII

function Read-Password([string]$prompt) {
    $secure = Read-Host $prompt -AsSecureString
    [Net.NetworkCredential]::new('', $secure).Password
}

$new = -not (Test-Path $keystore)
if ($new) { Write-Host "Choose a password for the signing key." }
else { Write-Host "Using the key already in $keystore" }
$password = Read-Password 'Key password (12 or more plain letters, digits or symbols)'
if ($password -cnotmatch '^[\x21-\x7E]{12,}$') { throw 'Use 12 or more plain characters, without spaces.' }
if ($new -and $password -cne (Read-Password 'Type it again')) { throw 'The passwords do not match.' }

$env:MT_KEY_PASSWORD = $password
try {
    if ($new) {
        New-Item -ItemType Directory -Force $folder | Out-Null
        & "$jdk\bin\keytool.exe" -genkeypair -keystore $keystore -storetype PKCS12 -alias moneytrail `
            -keyalg RSA -keysize 4096 -validity 10950 -dname 'CN=MoneyTrail' -storepass:env MT_KEY_PASSWORD
    } else {
        & "$jdk\bin\keytool.exe" -list -keystore $keystore -alias moneytrail -storepass:env MT_KEY_PASSWORD | Out-Null
    }
    if ($LASTEXITCODE -ne 0) { throw 'The key could not be made or opened. Check the password.' }

    [Convert]::ToBase64String([IO.File]::ReadAllBytes($keystore)) | gh secret set MT_KEYSTORE_BASE64 --repo $repo
    if ($LASTEXITCODE -ne 0) { throw 'GitHub did not accept the key.' }
    $password | gh secret set MT_KEYSTORE_PASSWORD --repo $repo
    if ($LASTEXITCODE -ne 0) { throw 'GitHub did not accept the password.' }
} finally {
    Remove-Item Env:MT_KEY_PASSWORD -ErrorAction SilentlyContinue
}
Write-Host "Done. Now back up $keystore and its password somewhere safe."
