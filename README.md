<div align="center">
  <img src="assets/icons/icon.svg" alt="Krais Logo" width="84" height="84">
  <h1>Krais — Interactive Rack Lens</h1>
  <p><strong>Mapeador Visual de Racks, Patch Panels y Switches con Zonas Táctiles, NFC, QR y Ping Directo desde el Celular</strong></p>
  <p>
    <a href="https://ignaciocolun.github.io/Krais/">🌐 Abrir Demo en Vivo (Móvil / PWA)</a> ·
    <a href="docs/GUIA-MOVIL-Y-NFC.md">📱 Guía Móvil y NFC</a> ·
    <a href="docs/GUIA-AGENTE-PING.md">📡 Guía Agente Ping LAN</a>
  </p>
</div>

---

## ¿Qué problema resuelve Krais?

Cuando estás frente a un gabinete de comunicaciones con decenas o cientos de cables patch, buscar en una planilla Excel o PDF antiguo a qué oficina o equipo corresponde el puerto `Gi1/0/14` hace perder demasiado tiempo.

**Krais reemplaza los diagramas estáticos que nadie actualiza por una interfaz visual e instantánea:**

1. **Fotografía una sola vez:** Toma una foto con tu celular del rack, patch panel o switch (o súbela desde galería).
2. **Marca las bocas en segundos:** Usa la **Tira Rápida (8 / 12 / 16 / 24 / 48 puertos)** con disposición de 1 fila o 2 filas alternadas (como switches Cisco/Aruba/Ubiquiti) o toca boca por boca.
3. **Opera en terreno con una mano:** Abre el rack desde tu celular (o acerca el teléfono a la **etiqueta NFC / QR** pegada en la puerta del gabinete), toca cualquier puerto sobre la foto y ve al instante **VLAN, IP, equipo conectado, oficina, cable, PoE** y un botón para **hacer Ping directo al nodo**.

---

## Características Principales

- **Visor Táctil Interactive Rack Lens:** Pan con un dedo, *pinch-to-zoom* con dos dedos, enfoque automático al puerto buscado y soporte 100% móvil (Bottom Sheet) y escritorio (Panel NOC lateral).
- **Coloración Dual + Filtros:** Alterna en un toque entre ver los puertos coloreados por **Estado** (`Activo`, `Caído`, `Trunk`, `Libre`) o por **VLAN** (`Corporativa`, `VoIP`, `Wi-Fi`, `CCTV`, `DMZ`, `Gestión`).
- **Trazado Patch Panel ↔ Switch:** Vincula la boca del Patch Panel con el puerto físico del Switch para saltar entre ambos con un clic.
- **Buscador Global Instantáneo:** Busca `"Impresora"`, `"192.168.30"`, `"Contabilidad"` o `"VLAN 40"` entre todos tus gabinetes y Krais hace zoom directo hacia el puerto exacto.
- **NFC + QR Integrados (sin librerías externas):**
  - Enlace profundo único por rack y por puerto (`?rack=...&port=...`).
  - Lectura y grabación directa de tags NFC (`Web NFC` en Chrome Android).
  - Generador de **etiquetas PNG imprimibles con Código QR + ID NFC** 100% offline.
- **Ping Directo y Sonda TCP:**
  - **Con Agente Krais LAN (Windows / Linux / Raspberry Pi / Node):** Ping **ICMP real** (RTT mín/prom/máx, TTL, pérdida de paquetes, gráfico *sparkline* en vivo) y chequeo de puertos TCP (`22`, `80`, `443`, `3389`, `8080`).
  - **Sin servidor (GitHub Pages / Offline):** Sonda Web HTTP/HTTPS directa y modo Demo interactivo claramente etiquetado en los racks de ejemplo.
- **PWA Instalable & Offline-First:** Funciona sin internet en salas técnicas o subterráneos usando `IndexedDB` + `Service Worker`. Incluye modo **Oscuro NOC** y **Alto Contraste Día**.

---

## Cómo Descargarlo y Ponerlo en Marcha

### Opción 1: Uso Inmediato en el Celular vía GitHub Pages (Sin instalar nada)

1. Abre desde Chrome (Android) o Safari (iPhone):
   **`https://ignaciocolun.github.io/Krais/`**
2. Instálalo como aplicación nativa en tu teléfono:
   - **Android (Chrome):** Menú `⋮` → **Instalar aplicación** / **Agregar a pantalla principal**.
   - **iPhone (Safari):** Botón **Compartir** `↑` → **Agregar a pantalla de inicio**.
3. ¡Listo! Ya tienes los **2 racks demo** (`MDF-CORE-01` con 60 puertos y `IDF-BODEGA-02` con 26 puertos) listos para probar, y puedes crear tus propios racks con la cámara del celular.

---

### Opción 2: Descargar desde GitHub para Red Local / Ping ICMP Real

Si quieres usar **Ping ICMP real** a tus IPs privadas (`192.168.x.x`, `10.x.x.x`) y sincronizar tus racks entre varios celulares en la oficina sin depender de internet:

#### Descarga el repositorio
```bash
git clone https://github.com/IgnacioColun/Krais.git
cd Krais
```
*(O en GitHub haz clic en **`Code` → `Download ZIP`** y descomprime la carpeta).*

#### Inicia el servidor + Agente Ping LAN (elige una de las 3 opciones sin dependencias)

- **Windows (0 instalaciones requeridas):**
  Haz doble clic en **`agent\iniciar-krais-windows.bat`** o ejecuta en PowerShell:
  ```powershell
  powershell -ExecutionPolicy Bypass -File .\agent\krais-agent.ps1 -Port 8787
  ```
- **Linux / Raspberry Pi / macOS / Android Termux (Python 3):**
  ```bash
  python3 agent/krais_agent.py --port 8787
  ```
- **Node.js (v18+):**
  ```bash
  node agent/krais-agent.mjs --port 8787
  ```

Al iniciar, la consola te mostrará la URL LAN exacta, por ejemplo:
`Celular / LAN : http://192.168.1.50:8787`
Abre esa dirección desde el navegador de tu celular conectado al Wi-Fi de la empresa y el indicador superior cambiará a **`Agente LAN`** (verde).

---

### Opción 3: Tu Propio Repositorio de Equipo (Cero Base de Datos)

¿Quieres que todos los técnicos de tu empresa abran el mismo link y vean los racks reales de la oficina?

1. Haz **Fork** de este repositorio en tu cuenta u organización de GitHub.
2. Mapea los racks desde tu celular o PC usando Krais.
3. Ve a **Ajustes (`⚙️`) → Exportar Workspace (`.json`)**.
4. Reemplaza el archivo `data/demo-racks.json` con tu JSON exportado y haz `push`.
5. Activa **GitHub Pages** (`Settings → Pages → Branch: main / root`).

Cualquier técnico que abra la URL cargará automáticamente toda tu infraestructura en su teléfono.

---

## Cómo Operar Krais (Paso a Paso)

### 1. Crear un Rack con la Cámara del Celular
1. Toca el selector de rack arriba a la izquierda (ej. `MDF-CORE-01 ▾`).
2. Completa **Nombre**, **Código** (ej. `IDF-PISO2`), **Ubicación** e **ID NFC** (opcional).
3. Toca **`📷 Tomar foto con cámara`** (o elige una foto de tu galería). Krais optimiza y comprime la imagen automáticamente para ahorrar espacio.
4. Toca **`Crear Rack y Mapear Puertos`**.

### 2. Marcar Zonas Táctiles sobre los Puertos
Cambia el botón superior de **`Terreno`** a **`Editor ON`**:
- **`⊞ Tira Rápida 24/48P` (Recomendado para switches y patch panels):**
  1. Selecciona cantidad (`4` a `48`), disposición (`1 fila` o `2 filas alternadas 1,2 / 3,4`), grupos (`1`, `2` o `4` bloques) y prefijo (`Gi1/0/` o `P`).
  2. Arrastra el recuadro azul punteado sobre la fila de puertos en la foto y ajústalo desde la esquina inferior derecha.
  3. Toca **`Generar Puertos`**: todos los conectores quedarán mapeados al instante.
- **`➕ Tocar para Boca`:** Toca directamente cualquier punto de la imagen (ej. un puerto WAN o fibra aislado) para crear su zona y editar su ficha.
- **`✋ Mover / Editar`:** Toca cualquier puerto para arrastrarlo, estirarlo o moverlo con precisión usando los botones de **Ajuste Fino** (`◀ ▲ ▼ ▶ -W +W -H +H`).

### 3. Trabajo en Terreno
1. Abre la vista del rack (o acerca tu celular a la etiqueta **NFC** / escanea el **QR** del gabinete con el botón QR arriba a la derecha).
2. Haz *pinch-to-zoom* si necesitas ver más cerca y toca cualquier boca.
3. En la ficha inferior verás:
   - **Estado + VLAN + Equipo + Oficina + Cable + PoE + Notas**.
   - **`🔀 Ir a [puerto]`** si el puerto del patch panel está vinculado al del switch.
   - **`Hacer Ping`** (o **`Continuo: ON`**) para verificar conectividad en tiempo real.

---

## Arquitectura del Proyecto

```mermaid
flowchart LR
    Phone["📱 Celular / PWA (Terreno)"] -->|Tocar Puerto| Lens["Interactive Rack Lens (SVG/Canvas + Touch)"]
    Phone -->|Leer Tag| NFC["NFC URI + QR Scanner Offline"]
    Lens --> Store["IndexedDB + JSON Export/Import"]
    Phone -->|Sonda Web Directa| Target["Dispositivos HTTP/HTTPS"]
    Phone -->|API REST /api/ping & /api/tcp| Agent["Agente Krais LAN (PS1 / Python / Node)"]
    Agent -->|ICMP Echo + TCP Socket| LAN["Switches, APs, Cámaras, Servidores"]
```

```text
Krais/
├── index.html                  # App PWA móvil y escritorio
├── manifest.webmanifest        # Manifiesto instalable en Android/iOS
├── sw.js                       # Service Worker para operación offline
├── assets/
│   ├── icons/                  # Íconos SVG y PNG (180, 192, 512 px)
│   └── demo/                   # Elevaciones vectoriales de racks de ejemplo
├── data/
│   └── demo-racks.json         # Dataset inicial pre-mapeado (86 puertos)
├── css/
│   └── styles.css              # Sistema visual NOC Oscuro / Día + Bottom Sheet móvil
├── js/
│   ├── app.js                  # Controlador principal y modales
│   ├── lens.js                 # Motor táctil pinch/pan/zoom + editor + Tira Rápida
│   ├── store.js                # IndexedDB, compresión de cámara, JSON y Sync LAN
│   ├── ping.js                 # Motor Ping (Agente ICMP / Sonda Web / Demo) + Sparkline
│   ├── nfc.js                  # Web NFC, enlaces profundos, cámara QR y etiquetas PNG
│   ├── qrcode.js               # Generador QR ISO-18004 puro en JS (100% offline)
│   └── demo-seed.js            # Respaldo local para apertura directa sin servidor
├── agent/
│   ├── krais-agent.ps1         # Agente LAN cero-instalación para Windows PowerShell
│   ├── krais_agent.py          # Agente LAN cero-dependencias para Python 3 / Linux / Pi
│   ├── krais-agent.mjs         # Agente LAN cero-dependencias para Node.js
│   └── iniciar-krais-windows.bat
└── docs/
    ├── GUIA-MOVIL-Y-NFC.md     # Guía detallada para celular, PWA, NFC y QR
    └── GUIA-AGENTE-PING.md     # Guía técnica del Agente Ping ICMP y TCP
```

---

## Documentación Adicional

- 📱 [**Guía Completa de Uso Móvil, PWA, Etiquetas NFC y QR**](docs/GUIA-MOVIL-Y-NFC.md)
- 📡 [**Guía del Agente Ping LAN (ICMP Real, TCP y Sincronización)**](docs/GUIA-AGENTE-PING.md)

## Licencia

Distribuido bajo licencia **MIT**. Consulta [`LICENSE`](LICENSE) para más información.
