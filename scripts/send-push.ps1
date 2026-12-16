param(
    [string]$Title = "",
    [string]$Body = "",
    [string]$TitleEn = "",
    [string]$BodyEn = "",
    [ValidateSet("announcement", "update")]
    [string]$Type = "announcement",
    [string]$Topic = "all_users",
    [string]$ServiceAccount = "keystore\firebase-service-account.json",
    [switch]$DryRun
)

$ErrorActionPreference = "Stop"
$RepoRoot = Split-Path -Parent $PSScriptRoot
Push-Location $RepoRoot

try {
    $ServiceAccountFull = if ([System.IO.Path]::IsPathRooted($ServiceAccount)) {
        $ServiceAccount
    } else {
        Join-Path $RepoRoot $ServiceAccount
    }

    if (-not (Test-Path $ServiceAccountFull)) {
        Write-Host ""
        Write-Host "[!] Firebase Service Account dosyasi bulunamadi:" -ForegroundColor Yellow
        Write-Host "    $ServiceAccountFull" -ForegroundColor Cyan
        Write-Host ""
        Write-Host "Kurulum adimlari:" -ForegroundColor White
        Write-Host "  1. https://console.firebase.google.com adresinden Firebase projenizi acin."
        Write-Host "  2. Proje Ayarlari -> Hizmet Hesaplari (Service Accounts) -> Yeni ozel anahtar olustur."
        Write-Host "  3. Inen JSON dosyasini su konuma kaydedin:"
        Write-Host "     keystore\firebase-service-account.json" -ForegroundColor Green
        Write-Host ""
        exit 1
    }

    $JavaExe = $null
    $PreferredJava = "C:\Program Files\Java\jdk-26.0.2\bin\java.exe"
    if (Test-Path $PreferredJava) {
        $JavaExe = $PreferredJava
    } elseif ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
        $JavaExe = Join-Path $env:JAVA_HOME "bin\java.exe"
    } else {
        $Cmd = Get-Command java.exe -ErrorAction SilentlyContinue
        if ($Cmd) { $JavaExe = $Cmd.Source }
    }

    if (-not $JavaExe) {
        Write-Error "JDK java.exe bulunamadi. JAVA_HOME ayarlayin veya JDK kurun."
        exit 1
    }

    $JavaArgs = @(
        "scripts\SendFcmPush.java",
        "--service-account", $ServiceAccountFull,
        "--topic", $Topic,
        "--type", $Type
    )
    if ($Title) { $JavaArgs += @("--title", $Title) }
    if ($Body) { $JavaArgs += @("--body", $Body) }
    if ($TitleEn) { $JavaArgs += @("--title-en", $TitleEn) }
    if ($BodyEn) { $JavaArgs += @("--body-en", $BodyEn) }
    if ($DryRun) { $JavaArgs += "--dry-run" }

    & $JavaExe @JavaArgs
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
