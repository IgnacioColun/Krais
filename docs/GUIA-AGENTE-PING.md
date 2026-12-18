# Guía del Agente Krais LAN (Ping ICMP Real, TCP y Sincronización)

Por razones de seguridad, **ningún navegador móvil o de escritorio permite enviar paquetes ICMP (`ping`) directamente desde JavaScript**. Además, cuando una app corre bajo `https://` (como GitHub Pages), los navegadores restringen peticiones `http://` hacia IPs privadas (`192.168.x.x`, `10.x.x.x`) por política de *Mixed Content / Private Network Access*.

Para resolver esto de manera limpia y profesional, Krais incluye **tres agentes idénticos sin dependencias externas** dentro de la carpeta `agent/`:

| Plataforma | Archivo | Requisitos |
| :--- | :--- | :--- |
| **Windows 10 / 11 / Server** | `agent/krais-agent.ps1` (o `iniciar-krais-windows.bat`) | Ninguno (PowerShell nativo, no requiere Admin) |
| **Linux / Raspberry Pi / macOS / Termux** | `agent/krais_agent.py` | Python 3 (stdlib, sin `pip install`) |
| **Multiplataforma Node.js** | `agent/krais-agent.mjs` | Node.js 18+ (sin `npm install`) |

---

## 1. Cómo Ejecutar el Agente en tu Red

### En Windows
Haz doble clic en **`agent\iniciar-krais-windows.bat`**, o ejecuta en PowerShell desde la raíz del proyecto:
```powershell
powershell -ExecutionPolicy Bypass -File .\agent\krais-agent.ps1 -Port 8787
```
*(Si deseas que otros celulares en el Wi-Fi se conecten a tu PC, permite el acceso cuando Windows Defender Firewall lo solicite en la red Privada/Trabajo).*

### En Linux / Raspberry Pi (Ideal 24/7 en el Rack)
```bash
python3 agent/krais_agent.py --port 8787
```
Para dejarlo corriendo como servicio en segundo plano con `nohup`:
```bash
nohup python3 agent/krais_agent.py --port 8787 > krais-agent.log 2>&1 &
```

### En Android dentro del mismo teléfono (Termux)
Si estás en una red Wi-Fi donde no hay ningún PC encendido, puedes correr el agente en tu propio Android con **Termux**:
```bash
pkg install python git -y
git clone https://github.com/IgnacioColun/Krais.git
cd Krais
python3 agent/krais_agent.py --port 8787
```
Luego abre **`http://127.0.0.1:8787`** en Chrome del mismo celular y tendrás **Ping ICMP y sonda TCP directo desde tu bolsillo**.

---

## 2. Cómo Conectar tu Celular al Agente

1. Abre desde el navegador del celular la URL que imprime el agente, por ejemplo:
   ```text
   http://192.168.1.50:8787
   ```
   *(El agente sirve directamente toda la interfaz de Krais junto con la API REST).*
2. Verifica arriba a la izquierda que el indicador muestre **`Agente LAN`** en verde.
3. Si abriste la versión alojada en un servidor HTTP local distinto, puedes ingresar manualmente `http://192.168.1.50:8787` en **`⚙️ Ajustes → URL del Agente Krais LAN`** y presionar **`Probar`**.

---

## 3. Endpoints Expuestos por el Agente

Todos los agentes implementan exactamente la misma API JSON con cabeceras CORS habilitadas:

- `GET /api/health` → Estado del agente, plataforma y hostname.
- `GET /api/ping?host=192.168.10.21&count=4` → Ejecuta ICMP real (`1` a `10` paquetes) y retorna `minMs`, `avgMs`, `maxMs`, `lossPct`, `ttl` y muestras individuales.
- `GET /api/tcp?host=192.168.10.21&ports=22,80,443,3389,8080` → Prueba sockets TCP con timeout de 800 ms y latencia por puerto.
- `GET /api/workspace` y `PUT /api/workspace` → Permite guardar y descargar el mapa completo de racks en `data/team-workspace.json` para que todo el equipo técnico sincronice cambios en la red local.

> **Seguridad:** El parámetro `host` se valida estrictamente con la expresión regular `^[a-zA-Z0-9._:-]{2,253}$` y nunca se concatena en un shell interactivo (`execFile` / `subprocess` sin `shell=True` / `.NET Ping` nativo).
