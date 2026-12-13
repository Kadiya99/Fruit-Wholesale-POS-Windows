@echo off
setlocal
cd /d "%~dp0"
if exist "build\classes" rmdir /s /q "build\classes"
mkdir "build\classes"
if not exist "dist" mkdir "dist"

echo Compiling Java 17 bytecode...
javac --release 17 -encoding UTF-8 -d "build\classes" src\com\fruitpos\desktop\*.java
if errorlevel 1 exit /b 1

if exist "src\com\fruitpos\desktop\app_logo.png" (
  copy /Y "src\com\fruitpos\desktop\app_logo.png" "build\classes\com\fruitpos\desktop\app_logo.png" >nul
)

echo Running automated tests...
java -cp "build\classes" com.fruitpos.desktop.PosDesktopTest
if errorlevel 1 exit /b 1

echo Packaging executable JAR...
jar cfe "dist\FruitWholesalePOS-v1.1.4_patch_02.jar" com.fruitpos.desktop.MainFrame -C "build\classes" .
if errorlevel 1 exit /b 1

> "dist\Run-POS.bat" echo @echo off
>> "dist\Run-POS.bat" echo start "" javaw -Dfile.encoding=UTF-8 -jar "%%~dp0FruitWholesalePOS-v1.1.4_patch_02.jar"

where jpackage >nul 2>nul
if not errorlevel 1 (
  echo Packaging native Windows .exe application via jpackage...
  if exist "build\jpackage-in" rmdir /s /q "build\jpackage-in"
  mkdir "build\jpackage-in"
  copy /Y "dist\FruitWholesalePOS-v1.1.4_patch_02.jar" "build\jpackage-in\" >nul
  if exist "dist\FruitWholesalePOS" rmdir /s /q "dist\FruitWholesalePOS"
  jpackage --type app-image ^
    --name "FruitWholesalePOS" ^
    --app-version "1.1.4" ^
    --vendor "Fruit Wholesale POS" ^
    --description "Fruit Wholesale POS Desktop System v1.1.4_patch_02" ^
    --input "build\jpackage-in" ^
    --main-jar "FruitWholesalePOS-v1.1.4_patch_02.jar" ^
    --main-class "com.fruitpos.desktop.MainFrame" ^
    --icon "assets\app_logo.ico" ^
    --java-options "-Dfile.encoding=UTF-8" ^
    --dest "dist"
  if errorlevel 1 (
    echo Note: jpackage app-image skipped or failed; JAR build is ready.
  ) else (
    echo Native EXE ready: %cd%\dist\FruitWholesalePOS\FruitWholesalePOS.exe
  )
)

echo.
echo Build succeeded!
echo JAR: %cd%\dist\FruitWholesalePOS-v1.1.4_patch_02.jar
echo EXE: %cd%\dist\FruitWholesalePOS\FruitWholesalePOS.exe
echo BAT: %cd%\dist\Run-POS.bat
