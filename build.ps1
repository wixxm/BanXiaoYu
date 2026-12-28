param([switch]$Release)
$ErrorActionPreference = "Stop"
$proj = $PSScriptRoot
$main = Join-Path $proj 'app/src/main'
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } elseif ($env:ANDROID_SDK_ROOT) { $env:ANDROID_SDK_ROOT } else { "D:\AndroidDev\sdk" }
$jdk = if ($env:JAVA_HOME) { $env:JAVA_HOME } else { "D:\AndroidDev\jdk\jdk-17.0.21.1+2" }
$btDir = Get-ChildItem (Join-Path $sdk "build-tools") -Directory -ErrorAction SilentlyContinue |
    Sort-Object { try { [version]$_.Name } catch { [version]"0.0" } } -Descending | Select-Object -First 1
if (-not $btDir) { throw "Android build-tools not found under $sdk\build-tools" }
$bt = $btDir.FullName
$androidJar = Get-ChildItem (Join-Path $sdk "platforms") -Directory -ErrorAction SilentlyContinue |
    Where-Object { Test-Path (Join-Path $_.FullName "android.jar") } |
    Sort-Object { try { [version]($_.Name -replace '^android-', '') } catch { [version]"0.0" } } -Descending |
    ForEach-Object { Join-Path $_.FullName "android.jar" } | Select-Object -First 1
if (-not $androidJar) { throw "Android platform android.jar not found under $sdk\platforms" }
$build = Join-Path $proj "build"
$dist = Join-Path $proj "dist"

$env:JAVA_HOME = $jdk
$env:PATH = "$jdk\bin;$env:PATH"

if (Test-Path -LiteralPath $build) {
    $dir = Get-Item -LiteralPath $build -Force
    if ($dir.Parent.FullName -ne $proj -or $dir.Name -ne 'build' -or $dir.LinkType) { throw 'Invalid build directory' }
    Remove-Item -LiteralPath $dir.FullName -Recurse -Force
}
New-Item -ItemType Directory -Force -Path "$build\gen", "$build\classes", "$build\dex", $dist | Out-Null

Write-Output "== aapt2 compile =="
& "$bt\aapt2.exe" compile --dir "$main\res" -o "$build\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }

Write-Output "== aapt2 link =="
& "$bt\aapt2.exe" link -o "$build\base.apk" -I $androidJar --manifest "$main\AndroidManifest.xml" -R "$build\res.zip" --java "$build\gen" --auto-add-overlay
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

Write-Output "== javac =="
$sources = @()
$sources += Get-ChildItem "$main\java" -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$sources += Get-ChildItem "$build\gen" -Recurse -Filter *.java | ForEach-Object { $_.FullName }
& "$jdk\bin\javac.exe" --release 11 -encoding UTF-8 -classpath $androidJar -d "$build\classes" @sources
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Output "== d8 =="
& "$jdk\bin\jar.exe" cf "$build\classes.jar" -C "$build\classes" .
if ($LASTEXITCODE -ne 0) { throw "jar failed" }
& "$bt\d8.bat" --min-api 26 --lib $androidJar --output "$build\dex" "$build\classes.jar"
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Write-Output "== package dex =="
& python -c "import zipfile,sys; z=zipfile.ZipFile(sys.argv[1],'a',zipfile.ZIP_DEFLATED); z.write(sys.argv[2],'classes.dex'); z.close()" "$build\base.apk" "$build\dex\classes.dex"
if ($LASTEXITCODE -ne 0) { throw "zip failed" }

Write-Output "== zipalign =="
& "$bt\zipalign.exe" -f 4 "$build\base.apk" "$build\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

$outApk = Join-Path $dist 'BanXiaoYu.apk'
if ($Release) {
    if (!$env:BXY_KEYSTORE -or !$env:BXY_ALIAS -or !$env:BXY_STORE_PASSWORD -or !$env:BXY_KEY_PASSWORD) {
        throw 'Release signing requires BXY_KEYSTORE, BXY_ALIAS, BXY_STORE_PASSWORD and BXY_KEY_PASSWORD'
    }
    $ks = (Resolve-Path -LiteralPath $env:BXY_KEYSTORE).Path
    $sign = @('--ks', $ks, '--ks-key-alias', $env:BXY_ALIAS, '--ks-pass', 'env:BXY_STORE_PASSWORD', '--key-pass', 'env:BXY_KEY_PASSWORD')
} else {
    $ks = Join-Path $proj 'local-development.keystore'
    if (!(Test-Path -LiteralPath $ks)) {
        & "$jdk\bin\keytool.exe" -genkeypair -keystore $ks -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Local Development,O=Android,C=US'
        if ($LASTEXITCODE) { throw 'keytool failed' }
    }
    $sign = @('--ks', $ks, '--ks-pass', 'pass:android', '--key-pass', 'pass:android')
    $outApk = Join-Path $dist 'BanXiaoYu-local.apk'
}
Write-Output '== sign and verify =='
& "$bt\apksigner.bat" sign @sign --out $outApk "$build\aligned.apk"
if ($LASTEXITCODE) { throw 'apksigner failed' }
& "$bt\apksigner.bat" verify --verbose --print-certs $outApk
if ($LASTEXITCODE) { throw 'APK verification failed' }
Get-FileHash -Algorithm SHA256 -LiteralPath $outApk
