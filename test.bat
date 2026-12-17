@echo off
cd /d "%~dp0"
echo (Serveri duhet te jete i ndezur - nise me start.bat)
"%JAVA_HOME%\bin\java" -cp "out;lib\*" tests.LoadTest
pause
