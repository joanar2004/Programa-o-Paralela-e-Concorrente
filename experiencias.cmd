@echo off
setlocal EnableDelayedExpansion
cd /d "%~dp0"

rem =====================================================================
rem  experiencias.cmd - corre a grelha completa de experiencias sozinho
rem
rem  Uso:
rem    .\experiencias.cmd                 -> 10 repeticoes, N = 100 1000 10000
rem    .\experiencias.cmd 2 "100 1000"    -> piloto: 2 repeticoes, so N = 100 e 1000
rem    .\experiencias.cmd 10 "100 1000 10000" nao  -> sem warm-up
rem
rem  Cada execucao corre numa JVM nova e acrescenta uma linha a
rem  resultados\experiencias.csv. O output completo fica em resultados\experiencias.log
rem =====================================================================

set "JDK21_HOME=C:\Program Files\Java\jdk-21.0.12"
set "JDK25_HOME=C:\Program Files\Java\jdk-25.0.5.1"

set "REPS=10"
set "NS=100 1000 10000"
set "ITERACOES=1"
set "SEMENTE=42"
set "WARMUP=sim"
if not "%~1"=="" set "REPS=%~1"
if not "%~2"=="" set "NS=%~2"
if not "%~3"=="" set "WARMUP=%~3"
if /i not "%WARMUP%"=="sim" if /i not "%WARMUP%"=="nao" (
    echo O 3o argumento (warm-up^) tem de ser sim ou nao.
    exit /b 1
)

set "CSV=resultados\experiencias.csv"
set "LOG=resultados\experiencias.log"

if not exist "%JDK21_HOME%\bin\java.exe" (
    echo JDK 21 nao encontrado em "%JDK21_HOME%".
    exit /b 1
)
if not exist "%JDK25_HOME%\bin\java.exe" (
    echo JDK 25 nao encontrado em "%JDK25_HOME%".
    exit /b 1
)

rem Compila uma vez com o JDK 21 (--release 21): os MESMOS .class correm nos dois JDKs
echo A compilar...
if exist target\classes rmdir /s /q target\classes
mkdir target\classes
"%JDK21_HOME%\bin\javac.exe" --release 21 -encoding UTF-8 -d target\classes *.java
if errorlevel 1 (
    echo Erro de compilacao.
    exit /b 1
)

rem Nao misturar com resultados de corridas anteriores (ex.: piloto)
if not exist resultados mkdir resultados
if exist "%CSV%" (
    set "BACKUP=resultados\experiencias_anterior_!RANDOM!.csv"
    move "%CSV%" "!BACKUP!" >nul
    echo CSV anterior guardado em !BACKUP!
)

set /a NN=0
for %%N in (%NS%) do set /a NN+=1
set /a TOTAL=REPS*NN*8
set /a K=0

echo Repeticoes: %REPS%   N: %NS%   Iteracoes por robo: %ITERACOES%   Warm-up: %WARMUP%   Total de execucoes: %TOTAL%
echo Inicio: %date% %time%
echo Inicio: %date% %time% > "%LOG%"

rem Ordem: repeticao por fora, para que qualquer perturbacao da maquina
rem (atualizacoes, aquecimento do CPU...) afete todas as configuracoes por igual
for /L %%R in (1,1,%REPS%) do (
  for %%N in (%NS%) do (
    for %%V in (21 25) do (
      for %%T in (virtual platform) do (
        for %%L in (sync reentrant) do (
          set /a K+=1
          if "%%V"=="21" (set "JH=%JDK21_HOME%") else (set "JH=%JDK25_HOME%")
          echo [!K!/%TOTAL%] !time:~0,8!  rep=%%R  N=%%N  JDK %%V  %%T  %%L
          echo ==== [!K!/%TOTAL%] rep=%%R N=%%N JDK %%V %%T %%L ==== >> "%LOG%"
          "!JH!\bin\java.exe" -cp target\classes Main --rep=%%R --robos=%%N --iteracoes=%ITERACOES% --threads=%%T --lock=%%L --semente=%SEMENTE% --warmup=%WARMUP% --csv=%CSV% >> "%LOG%" 2>&1
          if errorlevel 1 echo    ERRO nesta execucao - ver %LOG%
        )
      )
    )
  )
)

echo Fim: %date% %time% >> "%LOG%"
echo Fim: %date% %time%
echo Concluido. Resultados em %CSV%