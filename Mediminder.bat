@echo off
setlocal
cd /d "%~dp0"

where mvn >nul 2>nul
if errorlevel 1 (
    where javac >nul 2>nul
    if errorlevel 1 (
        echo Java JDK is required. Install Java 8 or later and add it to PATH.
        pause
        exit /b 1
    )
    set "GSON=%USERPROFILE%\.m2\repository\com\google\code\gson\gson\2.11.0\gson-2.11.0.jar"
    set "JLAYER=%USERPROFILE%\.m2\repository\javazoom\jlayer\1.0.1\jlayer-1.0.1.jar"
    if not exist "%GSON%" (
        echo Maven is not installed and the Gson dependency is not cached.
        echo Install Maven, then run this file again to download dependencies and build.
        pause
        exit /b 1
    )
    if not exist "%JLAYER%" (
        echo Maven is not installed and the JLayer audio dependency is not cached.
        echo Install Maven, then run this file again to download dependencies and build.
        pause
        exit /b 1
    )
    if not exist "target\classes" mkdir "target\classes"
    javac -encoding UTF-8 -source 8 -target 8 -cp "%GSON%;%JLAYER%" -d "target\classes" src\main\java\*.java
    if errorlevel 1 (
        echo MediMinder could not be compiled.
        pause
        exit /b 1
    )
    copy /y "src\main\assets\alarm_sound.mp3" "target\classes\alarm_sound.mp3" >nul
    start "" javaw -cp "target\classes;%GSON%;%JLAYER%" Mediminder
    exit /b 0
)

where javaw >nul 2>nul
if errorlevel 1 (
    echo Java is required. Install Java and add it to PATH, then try again.
    pause
    exit /b 1
)

mvn -q -DskipTests package
if errorlevel 1 (
    echo MediMinder could not be built. Review the Maven output above.
    pause
    exit /b 1
)

start "" javaw -jar "target\mediminder-1.0-SNAPSHOT.jar"
