@echo off
cd /d "%~dp0"
start "KLIENTI" "%JAVA_HOME%\bin\java" --module-path lib\javafx --add-modules javafx.controls -cp out client.ClientApp
