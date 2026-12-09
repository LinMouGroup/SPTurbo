@echo off
cd /d "%~dp0"
call mvn test -Dtest=BenchmarkRegressionTest,BenchmarkHoldoutTest
