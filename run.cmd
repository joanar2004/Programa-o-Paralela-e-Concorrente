@echo off
setlocal
cd /d "%~dp0"

set "JDK21_HOME=C:\Program Files\Java\jdk-21.0.12"
set "JDK25_HOME=C:\Program Files\Java\jdk-25.0.5.1"
set "JAVA_HOME="

echo === Escolha a versao do JDK ===
echo 1 - JDK 21
echo 2 - JDK 25
set /p "jdkChoice=Opcao: "

if "%jdkChoice%"=="1" set "JAVA_HOME=%JDK21_HOME%"
if "%jdkChoice%"=="2" set "JAVA_HOME=%JDK25_HOME%"

if not defined JAVA_HOME (
    echo Opcao invalida.
    exit /b 1
)

if not exist "%JAVA_HOME%\bin\java.exe" (
    echo Nao foi encontrado java.exe em "%JAVA_HOME%\bin".
    exit /b 1
)

rem Compila sempre com o JDK 21 (--release 21), para os MESMOS .class correrem nos dois JDKs.
rem Os .class vao para target\classes (nada de ficheiros duplicados ao lado dos .java).
echo A compilar...
if exist target\classes rmdir /s /q target\classes
mkdir target\classes
"%JDK21_HOME%\bin\javac.exe" --release 21 -encoding UTF-8 -d target\classes *.java
if errorlevel 1 (
    echo Erro de compilacao.
    exit /b 1
)

if "%jdkChoice%"=="1" (set "JDKV=21") else (set "JDKV=25")
if not exist resultados mkdir resultados

rem JFR: grava os eventos jdk.VirtualThreadPinned num ficheiro (para medir)
set "JFR_OPT="
set /p "jfrChoice=Gravar JFR? (s/n): "
if /i "%jfrChoice%"=="s" set "JFR_OPT=-XX:StartFlightRecording=filename=resultados\jdk%JDKV%_%RANDOM%.jfr,settings=profile"

rem Consola: mostra os stack traces de pinning (so existe no JDK 21; removido no JDK 24+)
set "TRACE_OPT="
set "traceChoice=n"
if "%jdkChoice%"=="1" set /p "traceChoice=Mostrar pinning na consola? (s/n): "
if /i "%traceChoice%"=="s" set "TRACE_OPT=-Djdk.tracePinnedThreads=short"

echo A executar com "%JAVA_HOME%"
"%JAVA_HOME%\bin\java.exe" %TRACE_OPT% %JFR_OPT% -cp "target\classes" Main
exit /b %errorlevel%