$ErrorActionPreference = 'Stop'

# QuizMate v2.2.0 manual Android build: aapt2 + javac + d8 + zipalign + apksigner.
# All messages/comments kept ASCII so Windows PowerShell 5.1 never mis-decodes this script.
# Portable: build whichever source folder this script sits in. The toolchain location can be overridden.
$PROJ = $PSScriptRoot
$TC   = if ($env:QUIZMATE_TC) { $env:QUIZMATE_TC } else { Join-Path $env:USERPROFILE 'android-toolchain' }
$SDK  = "$TC\sdk"
$JDK  = "$TC\jdk17"
if (-not (Test-Path "$JDK\bin\javac.exe")) {
    $cand = Get-ChildItem $TC -Directory | Where-Object { $_.Name -like 'jdk*' } | Select-Object -First 1
    if ($cand) { $JDK = $cand.FullName }
}
$BT   = "$SDK\build-tools\36.0.0"
$ANDROID_JAR = "$SDK\platforms\android-36\android.jar"

$env:JAVA_HOME = $JDK
$env:PATH = "$JDK\bin;$env:PATH"

Write-Host "JDK  : $JDK"
Write-Host "BT   : $BT"
Write-Host "SDK  : $ANDROID_JAR"

$BUILD = "$PROJ\build"
if (Test-Path $BUILD) { Remove-Item $BUILD -Recurse -Force }
New-Item -ItemType Directory -Force -Path "$BUILD\gen" | Out-Null
New-Item -ItemType Directory -Force -Path "$BUILD\classes" | Out-Null
New-Item -ItemType Directory -Force -Path "$BUILD\dex" | Out-Null

Write-Host "`n[1/6] aapt2 compile"
& "$BT\aapt2.exe" compile --dir "$PROJ\res" -o "$BUILD\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }

Write-Host "[2/6] aapt2 link"
& "$BT\aapt2.exe" link -o "$BUILD\base.apk" `
    -I $ANDROID_JAR `
    --manifest "$PROJ\AndroidManifest.xml" `
    -R "$BUILD\res.zip" `
    --java "$BUILD\gen" `
    --min-sdk-version 26 `
    --target-sdk-version 34 `
    --auto-add-overlay
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

Write-Host "[3/6] javac"
$sources = @()
$sources += (Get-ChildItem "$BUILD\gen" -Recurse -Filter *.java | ForEach-Object { $_.FullName })
$sources += (Get-ChildItem "$PROJ\src" -Recurse -Filter *.java | ForEach-Object { $_.FullName })
$argsFile = "$BUILD\javac.args"
$sources | ForEach-Object { '"' + ($_ -replace '\\','\\') + '"' } | Set-Content $argsFile -Encoding ASCII
& "$JDK\bin\javac.exe" -source 8 -target 8 -nowarn -encoding UTF-8 -Xlint:-options `
    -classpath $ANDROID_JAR `
    -d "$BUILD\classes" "@$argsFile"
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Host "[4/6] d8"
$classes = Get-ChildItem "$BUILD\classes" -Recurse -Filter *.class | ForEach-Object { $_.FullName }
& "$BT\d8.bat" --lib $ANDROID_JAR --min-api 26 --output "$BUILD\dex" $classes
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Write-Host "[5/6] package dex"
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open("$BUILD\base.apk", 'Update')
$entryName = 'classes.dex'
$old = $zip.GetEntry($entryName)
if ($old) { $old.Delete() }
[void][System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, "$BUILD\dex\classes.dex", $entryName, 'Optimal')
$zip.Dispose()

Write-Host "[6/6] zipalign + sign"
& "$BT\zipalign.exe" -f 4 "$BUILD\base.apk" "$BUILD\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

# Reuse the original v1.8 debug certificate so the new APK upgrades in place and keeps settings.
$KS = if ($env:QUIZMATE_KEYSTORE) { $env:QUIZMATE_KEYSTORE } else { Join-Path $env:USERPROFILE ".android\debug.keystore" }
if (-not (Test-Path -LiteralPath $KS)) {
    throw "Missing debug keystore: $KS"
}

$OUT = "$PROJ\quizmate-v2.2.0.apk"
& "$BT\apksigner.bat" sign --ks $KS --ks-pass pass:android --key-pass pass:android `
    --ks-key-alias androiddebugkey --out $OUT "$BUILD\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "apksigner failed" }

& "$BT\apksigner.bat" verify --print-certs $OUT

$sz = (Get-Item $OUT).Length
Write-Host "`n=== BUILD OK ==="
Write-Host ("{0}  ({1:N0} KB)" -f $OUT, ($sz/1KB))
