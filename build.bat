@echo off
setlocal
cd /d "%~dp0"
if exist "build\classes" rmdir /s /q "build\classes"
mkdir "build\classes"
if not exist "dist" mkdir "dist"

echo Compiling Java 17 bytecode...
javac --release 17 -encoding UTF-8 -d "build\classes" src\com\fruitpos\desktop\*.java
if errorlevel 1 exit /b 1

echo Running automated tests...
java -cp "build\classes" com.fruitpos.desktop.PosDesktopTest
if errorlevel 1 exit /b 1

echo Packaging executable JAR...
jar cfe "dist\FruitWholesalePOS-v1.1.4_patch_01.jar" com.fruitpos.desktop.MainFrame -C "build\classes" .
if errorlevel 1 exit /b 1

> "dist\Run-POS.bat" echo @echo off
>> "dist\Run-POS.bat" echo start "" javaw -jar "%%~dp0FruitWholesalePOS-v1.1.4_patch_01.jar"

echo.
echo Build succeeded!
echo JAR: %cd%\dist\FruitWholesalePOS-v1.1.4_patch_01.jar
echo BAT: %cd%\dist\Run-POS.bat
