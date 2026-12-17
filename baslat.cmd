@echo off
setlocal
pushd "%~dp0" || exit /b 1
set "JAR=build\libs\project-sql-mcp.jar"
if not exist "%JAR%" set "JAR=project-sql-mcp.jar"
if not exist "%JAR%" (
    echo JAR bulunamadi. Proje klasorunde gradlew.bat bootJar calistirin.
    goto hata
)
set "JAVA=java.exe"
if defined JAVA_HOME set "JAVA=%JAVA_HOME%\bin\java.exe"
if not defined PROJECT_SQL_PORT set "PROJECT_SQL_PORT=8091"
echo Project SQL MCP - HTTP
echo Panel: http://127.0.0.1:%PROJECT_SQL_PORT%/
echo Durdurmak icin bu pencerede Ctrl+C kullanin.
"%JAVA%" -jar "%JAR%"
if errorlevel 1 goto hata
popd
exit /b 0
:hata
echo Java 21, JAR dosyasi ve port ayarlarini kontrol edin.
pause
popd
exit /b 1
