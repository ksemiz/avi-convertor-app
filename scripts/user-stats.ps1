param(
    [string]$ServiceAccount = "keystore\firebase-service-account.json",
    [switch]$SelfTest
)

$ErrorActionPreference = "Stop"
[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$RepoRoot = Split-Path -Parent $PSScriptRoot
Push-Location $RepoRoot

try {
    $ServiceAccountFull = if ([System.IO.Path]::IsPathRooted($ServiceAccount)) {
        $ServiceAccount
    } else {
        Join-Path $RepoRoot $ServiceAccount
    }

    if (-not $SelfTest -and -not (Test-Path $ServiceAccountFull)) {
        Write-Host ""
        Write-Host "[!] Firebase Service Account dosyasi bulunamadi:" -ForegroundColor Yellow
        Write-Host "    $ServiceAccountFull" -ForegroundColor Cyan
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
        "-Dfile.encoding=UTF-8",
        "-Dsun.jnu.encoding=UTF-8",
        "-Dstdout.encoding=UTF-8",
        "scripts\UserStats.java",
        "--service-account", $ServiceAccountFull
    )
    if ($SelfTest) { $JavaArgs += "--self-test" }

    & $JavaExe @JavaArgs
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
