@echo off
cd /d "%~dp0"
java Build.java
if errorlevel 1 (echo Build mislukt. Gebruik JDK 25.) else (echo Klaar. Zie de map build.)
pause
