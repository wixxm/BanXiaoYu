$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } elseif ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } else { 'D:/AndroidDev/sdk' }
$jdkHome = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { 'D:/AndroidDev/jdk/jdk-17.0.21.1+2' }
$jdk = Join-Path $jdkHome 'bin'
$androidJar = Get-ChildItem (Join-Path $sdk 'platforms') -Directory -ErrorAction SilentlyContinue |
    Where-Object { Test-Path (Join-Path $_.FullName 'android.jar') } |
    Sort-Object { try { [version]($_.Name -replace '^android-', '') } catch { [version]'0.0' } } -Descending |
    ForEach-Object { Join-Path $_.FullName 'android.jar' } | Select-Object -First 1
if (-not $androidJar) { throw 'Android platform android.jar not found' }
$cp = "$project/build/classes;$androidJar"
& "$jdk/javac.exe" --release 11 -encoding UTF-8 -classpath $cp -d "$project/build/tests" "$PSScriptRoot/Regression.java"
if ($LASTEXITCODE) { throw 'Test compilation failed' }
& "$jdk/java.exe" -classpath "$project/build/tests;$cp" com.cindy.shiftalarm.Regression
if ($LASTEXITCODE) { throw 'Regression failed' }
