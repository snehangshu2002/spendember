@echo off
rem Runs Gradle with Android Studio's Java, without changing any system setting.
rem Usage: tools\gw.cmd assembleDebug      Set MT_JDK to use a different JDK.
setlocal
if defined MT_JDK (set "JAVA_HOME=%MT_JDK%") else (set "JAVA_HOME=C:\Program Files\Android\Android Studio\jbr")
rem Java cannot open its local sockets under a shortened Temp path (NAME~1), so give it a plain folder.
set "SOCK=%~dp0..\.gradle\sock"
if not exist "%SOCK%" mkdir "%SOCK%"
for %%I in ("%SOCK%") do set "SOCK=%%~fI"
set "JAVA_TOOL_OPTIONS=-Djdk.net.unixdomain.tmpdir=%SOCK%"
call "%~dp0..\gradlew.bat" -p "%~dp0.." %*
exit /b %ERRORLEVEL%
