@echo off
title Krais - Agente LAN y Servidor Web
echo Iniciando Krais Interactive Rack Lens en el puerto 8787...
start "" "http://127.0.0.1:8787"
powershell -ExecutionPolicy Bypass -NoProfile -File "%~dp0krais-agent.ps1" -Port 8787
pause
