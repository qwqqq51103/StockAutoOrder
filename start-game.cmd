@echo off
setlocal
pushd "%~dp0StockMainAction"
if errorlevel 1 exit /b 1
call mvn -q clean compile dependency:build-classpath -Dmdep.outputFile=target/runtime-classpath.txt -Dmdep.includeScope=runtime
if errorlevel 1 goto failed
if /i "%~1"=="--build-only" goto done
set /p GAME_CLASSPATH=<target\runtime-classpath.txt
java -cp "target\classes;%GAME_CLASSPATH%" StockMainAction.StockMarketSimulation
if errorlevel 1 goto failed
:done
popd
exit /b 0
:failed
echo Build or startup failed. See the error above.
pause
popd
exit /b 1
