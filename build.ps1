$ErrorActionPreference = "Stop"

$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
$SrcDir = Join-Path $Root "src"
$BuildDir = Join-Path $Root "build\classes"
$DistDir = Join-Path $Root "dist"
$JarName = "FruitWholesalePOS-v1.1.6.jar"
$JarPath = Join-Path $DistDir $JarName

if (Test-Path $BuildDir) { Remove-Item -Recurse -Force $BuildDir }
New-Item -ItemType Directory -Force -Path $BuildDir | Out-Null
New-Item -ItemType Directory -Force -Path $DistDir | Out-Null

$JavaFiles = Get-ChildItem -Path $SrcDir -Filter "*.java" -Recurse | Select-Object -ExpandProperty FullName
Write-Host "Compiling $($JavaFiles.Count) Java source files (Java 17 bytecode)..."
& javac --release 17 -encoding UTF-8 -d $BuildDir $JavaFiles
if ($LASTEXITCODE -ne 0) { throw "javac compilation failed" }

$LogoSrc = Join-Path $SrcDir "com\fruitpos\desktop\app_logo.png"
if (Test-Path $LogoSrc) {
  Copy-Item -Force $LogoSrc (Join-Path $BuildDir "com\fruitpos\desktop\app_logo.png")
}
$FbDefaults = Join-Path $Root "firebase_defaults.properties"
if (Test-Path $FbDefaults) {
  Copy-Item -Force $FbDefaults (Join-Path $BuildDir "com\fruitpos\desktop\firebase_defaults.properties")
}

Write-Host "Running automated tests..."
& java -cp $BuildDir com.fruitpos.desktop.PosDesktopTest
if ($LASTEXITCODE -ne 0) { throw "Tests failed" }

Write-Host "Packaging executable JAR: $JarPath"
& jar cfe $JarPath com.fruitpos.desktop.MainFrame -C $BuildDir .
if ($LASTEXITCODE -ne 0) { throw "jar packaging failed" }

$BatPath = Join-Path $DistDir "Run-POS.bat"
@"
@echo off
start "" javaw -Dfile.encoding=UTF-8 -jar "%~dp0$JarName"
"@ | Set-Content -Encoding ASCII -Path $BatPath

if (Get-Command jpackage -ErrorAction SilentlyContinue) {
  Write-Host "Packaging native Windows .exe application (jpackage)..."
  $JpIn = Join-Path $Root "build\jpackage-in"
  if (Test-Path $JpIn) { Remove-Item -Recurse -Force $JpIn }
  New-Item -ItemType Directory -Force -Path $JpIn | Out-Null
  Copy-Item -Force $JarPath $JpIn
  $AppImg = Join-Path $DistDir "FruitWholesalePOS"
  if (Test-Path $AppImg) { Remove-Item -Recurse -Force $AppImg }
  & jpackage --type app-image `
    --name "FruitWholesalePOS" `
    --app-version "1.1.6" `
    --vendor "Fruit Wholesale POS" `
    --input $JpIn `
    --main-jar $JarName `
    --main-class "com.fruitpos.desktop.MainFrame" `
    --icon (Join-Path $Root "assets\app_logo.ico") `
    --java-options "-Dfile.encoding=UTF-8" `
    --dest $DistDir
}

Write-Host ""
Write-Host "Build succeeded!"
Write-Host "Executable JAR: $JarPath"
Write-Host "Windows EXE:    $(Join-Path $DistDir 'FruitWholesalePOS\FruitWholesalePOS.exe')"
Write-Host "Launcher BAT:   $BatPath"
