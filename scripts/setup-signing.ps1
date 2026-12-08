# Run on a trusted Windows computer with JDK 17 and GitHub CLI installed.
# This script generates a key only if one does not exist, and explicitly asks
# before uploading signing secrets. It never prints passwords or writes them to source.
param([string]$KeyPath = (Join-Path $HOME "InkcredibleSigning\inkcredible-release.p12"))
$ErrorActionPreference = 'Stop'
$repo = 'chadakenn/InkcredibleStoreManager'
$aliasName = 'inkcredible'
if (-not (Get-Command keytool -ErrorAction SilentlyContinue)) { throw 'JDK keytool is required.' }
if (-not (Get-Command gh -ErrorAction SilentlyContinue)) { throw 'GitHub CLI (gh) is required.' }
& gh auth status
if ($LASTEXITCODE -ne 0) { throw 'Run gh auth login first.' }
& gh repo view $repo --json nameWithOwner --jq .nameWithOwner
if ($LASTEXITCODE -ne 0) { throw 'Cannot access the private app repository.' }
$secure = Read-Host 'Release keystore password (use a strong unique password; keep a backup)' -AsSecureString
$password = [System.Net.NetworkCredential]::new('', $secure).Password
try {
    if ($password.Length -lt 12) { throw 'Use at least 12 characters.' }
    $KeyPath = [System.IO.Path]::GetFullPath($KeyPath)
    if (-not (Test-Path -LiteralPath $KeyPath)) {
        if ((Read-Host "Create NEW release key at $KeyPath ? Type CREATE") -cne 'CREATE') { throw 'Cancelled.' }
        New-Item -ItemType Directory -Force -Path (Split-Path -Parent $KeyPath) | Out-Null
        $env:INKCREDIBLE_TEMP_KEY_PASS = $password
        & keytool -genkeypair -keystore $KeyPath -storetype PKCS12 -alias $aliasName -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=Inkcredible Store Manager' -storepass:env INKCREDIBLE_TEMP_KEY_PASS -keypass:env INKCREDIBLE_TEMP_KEY_PASS
        if ($LASTEXITCODE -ne 0) { throw 'Key generation failed.' }
    }
    $env:INKCREDIBLE_TEMP_KEY_PASS = $password
    & keytool -list -v -keystore $KeyPath -alias $aliasName -storepass:env INKCREDIBLE_TEMP_KEY_PASS
    if ($LASTEXITCODE -ne 0) { throw 'Key/password verification failed.' }
    Write-Host 'Back up this keystore and password securely before continuing. Do not lose them.'
    if ((Read-Host "Upload signing secrets to $repo ? Type UPLOAD") -cne 'UPLOAD') { return }
    $secrets = @{
        INKCREDIBLE_KEYSTORE_BASE64 = [Convert]::ToBase64String([System.IO.File]::ReadAllBytes($KeyPath))
        INKCREDIBLE_STORE_PASSWORD = $password
        INKCREDIBLE_KEY_ALIAS = $aliasName
        INKCREDIBLE_KEY_PASSWORD = $password
    }
    foreach ($name in $secrets.Keys) {
        $secrets[$name] | & gh secret set $name --repo $repo
        if ($LASTEXITCODE -ne 0) { throw "Failed to set $name. Retry with the SAME key." }
    }
    Write-Host 'Signing secrets uploaded. Run Android signed release candidate from GitHub Actions when ready.'
} finally {
    Remove-Item Env:INKCREDIBLE_TEMP_KEY_PASS -ErrorAction SilentlyContinue
    if ($secrets) { $secrets.Clear() }
    $password = $null
    $secure.Dispose()
}
