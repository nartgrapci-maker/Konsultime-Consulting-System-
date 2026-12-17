@echo off
cd /d "%~dp0"
set "JDK=%JAVA_HOME%\bin"
set "FX=lib\javafx"
if not exist lib\*.jar (
    echo Mungon skedari sqlite-jdbc te dosja lib. Vendose sqlite-jdbc-3.41.2.2.jar ne lib\
    pause
    exit /b 1
)

echo Po kompilohet...
if exist out rmdir /s /q out
"%JDK%\javac" -d out --module-path %FX% --add-modules javafx.controls -sourcepath src src\client\ClientApp.java src\server\ServerMain.java src\tests\LoadTest.java
if errorlevel 1 (
    echo.
    echo GABIM NE KOMPILIM - shih mesazhet siper.
    pause
    exit /b 1
)

echo Po niset serveri dhe 3 klientet...
start "SERVERI" cmd /k ""%JDK%\java" -cp "out;lib\*" server.ServerMain"
timeout /t 3 /nobreak >nul
for %%i in (1 2 3) do start "KLIENTI %%i" "%JDK%\java" --module-path %FX% --add-modules javafx.controls -cp out client.ClientApp
