@echo off
setlocal
cd /d "%~dp0"

echo ==^> Compiling application
if exist out rmdir /s /q out
if exist test-out rmdir /s /q test-out
mkdir out
mkdir test-out
dir /s /b src\*.java > out\sources.txt
javac -encoding UTF-8 -d out @out\sources.txt
if errorlevel 1 goto :failed

echo ==^> Compiling tests
dir /s /b test\*.java > out\test-sources.txt
javac -encoding UTF-8 -cp out -d test-out @out\test-sources.txt
if errorlevel 1 goto :failed

echo ==^> Running test suite
java -cp "out;test-out" com.chatterstream.ChatterStreamTests
if errorlevel 1 goto :failed

echo ==^> Starting Chatter Stream
java -cp out com.chatterstream.Main %*
goto :eof

:failed
echo.
echo Build or tests failed. Server was not started.
exit /b 1
