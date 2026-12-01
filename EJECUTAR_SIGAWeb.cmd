@echo off
cd /d "%~dp0"
echo SIGAWeb: iniciando Spring Boot...
call mvn spring-boot:run
pause
