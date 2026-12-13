$ErrorActionPreference = "Stop"

$Root = Split-Path -Parent $MyInvocation.MyCommand.Path
$SrcDir = Join-Path $Root "src"
$BuildDir = Join-Path $Root "build\classes"
$DistDir = Join-Path $Root "dist"
$JarPath = Join-Path $DistDir "FruitWholesalePOS-v1.1.4_patch_01.jar"

if (Test-Path $BuildDir) { Remove-Item -Recurse -Force $BuildDir }
New-Item -ItemType Directory -Force -Path $BuildDir | Out-Null
New-Item -ItemType Directory -Force -Path $DistDir | Out-Null

$JavaFiles = Get-ChildItem -Path $SrcDir -Filter "*.java" -Recurse | Select-Object -ExpandProperty FullName
Write-Host "Compiling $($JavaFiles.Count) Java source files (Java 17 bytecode)..."
& javac --release 17 -encoding UTF-8 -d $BuildDir $JavaFiles
if ($LASTEXITCODE -ne 0) { throw "javac compilation failed" }

Write-Host "Running automated tests..."
& java -cp $BuildDir com.fruitpos.desktop.PosDesktopTest
if ($LASTEXITCODE -ne 0) { throw "Tests failed" }

Write-Host "Packaging executable JAR: $JarPath"
& jar cfe $JarPath com.fruitpos.desktop.MainFrame -C $BuildDir .
if ($LASTEXITCODE -ne 0) { throw "jar packaging failed" }

$BatPath = Join-Path $DistDir "Run-POS.bat"
@"
@echo off
start "" javaw -jar "%~dp0FruitWholesalePOS-v1.1.4_patch_01.jar"
"@ | Set-Content -Encoding ASCII -Path $BatPath

Write-Host ""
Write-Host "Build succeeded!"
Write-Host "Executable JAR: $JarPath"
Write-Host "Launcher BAT:   $BatPath"
