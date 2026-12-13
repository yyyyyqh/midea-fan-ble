param(
  [string]$Gradle = "C:\Users\YING2\Doubao\tools\gradle-8.7\bin\gradle.bat",
  [string]$Jdk = "C:\Program Files\Eclipse Adoptium\jdk-17.0.16.8-hotspot"
)
$ErrorActionPreference = "Stop"
$env:JAVA_HOME = $Jdk
if (-not $env:ANDROID_HOME) { $env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk" }
$proj = Join-Path $PSScriptRoot "..\mobile\android"
Push-Location $proj
try {
  & $Gradle assembleDebug --no-daemon --console=plain
  if ($LASTEXITCODE -ne 0) { throw "gradle build failed: $LASTEXITCODE" }
  $apk = Join-Path $proj "app\build\outputs\apk\debug\app-debug.apk"
  $out = Join-Path $PSScriptRoot "..\mobile\prebuilt\app-debug.apk"
  New-Item -ItemType Directory -Force -Path (Split-Path $out) | Out-Null
  Copy-Item $apk $out -Force
  Write-Host "OK -> $out"
} finally { Pop-Location }