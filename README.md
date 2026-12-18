<div align="center">
  <img src="docs/krais-logo.png" alt="Krais App Icon" width="92" height="92">
  <h1>Krais — Interactive Rack Lens (App Nativa Android)</h1>
  <p><strong>Aplicación móvil instalable (.apk) para mapear racks, patch panels y switches con zonas táctiles, almacenamiento local persistente, etiquetas NFC/QR y Ping ICMP directo desde el celular.</strong></p>
  <p>
    <a href="https://github.com/IgnacioColun/Krais/releases/latest"><strong>Descargar APK para Android (Última Versión)</strong></a> ·
    <a href="docs/GUIA-INSTALACION-Y-USO.md">Guía Completa de Instalación y Uso</a>
  </p>
</div>

---

<div align="center">
  <img src="docs/demo-rack-preview.png" alt="Krais Interactive Rack Lens Preview" width="760">
</div>

## ¿Qué problema resuelve Krais?

Cuando estás frente a un rack o switch con decenas de cables, buscar en una planilla Excel o PDF antiguo a qué oficina o equipo corresponde cada puerto hace perder demasiado tiempo.

**Krais es una app nativa Android diseñada para trabajo en terreno, 100% offline:**

1. **Fotografía una sola vez con la cámara del celular:** Krais corrige la orientación EXIF, optimiza la imagen y la **almacena de forma permanente en el teléfono** (junto con 2 racks demo listos para explorar).
2. **Marca zonas táctiles sobre cada boca en segundos:** Usa la **Tira Rápida (8 / 12 / 16 / 24 / 48 puertos)** en 1 o 2 filas alternadas, o toca puerto por puerto.
3. **En terreno, toca o acerca tu celular al tag NFC:** Abre la vista del gabinete al instante, toca cualquier boca en la foto y ve **VLAN, IP, equipo conectado, oficina, cable y PoE**, además de un botón de **Ping ICMP nativo** y **Sonda TCP** directo desde el teléfono.

---

## Características Principales de la App Android

- **Almacenamiento Local Permanente (`Room SQLite + Jetpack DataStore + Files`):**
  - Todo lo que capturas (fotos de racks, mapas de puertos, VLANs, IPs, oficinas, notas) y toda tu configuración (tema, modo de color, parámetros de ping) queda guardado en la base de datos local del teléfono, incluso si borras la foto original de tu galería o trabajas sin internet en subterráneos.
  - Incluye **Respaldo Portátil `.krais.json`** (exporta e importa tus racks con sus fotos incrustadas para migrar o compartir entre celulares).
- **Visor Táctil Profesional (Jetpack Compose + Material 3):**
  - *Pan* fluido con 1 dedo, *pinch-to-zoom* con 2 dedos, doble toque para acercar/ajustar y tema **Oscuro NOC** / **Alto Contraste Día**.
  - Colorea las bocas por **Estado** (`Activo`, `Caído`, `Trunk`, `Libre`) o por **VLAN**, y filtra al instante.
- **Ping ICMP Nativo + Sonda TCP en tu Bolsillo:**
  - Ejecuta `/system/bin/ping` directo desde el chip Wi-Fi de tu Android (sin PC ni servidores puente), con **latencia RTT mín/prom/máx, pérdida de paquetes, TTL, gráfico *sparkline* en vivo, modo Ping Continuo** y prueba rápida de puertos TCP (`22`, `80`, `443`, `3389`, `8080`, `8291`).
- **NFC Nativo + Escáner/Generador QR Offline:**
  - Graba etiquetas NFC (`krais://rack/<id>`) directo desde Krais; al acercar tu celular al sticker del gabinete (incluso con la app cerrada) abre ese rack automáticamente.
  - Genera etiquetas PNG con **Código QR + ID NFC** listas para imprimir y escanearlas con la cámara integrada (CameraX + ZXing).

---

## Cómo Descargar e Instalar en tu Celular Android

1. Desde tu teléfono Android, abre la sección de **[Releases](https://github.com/IgnacioColun/Krais/releases/latest)** de este repositorio.
2. Descarga el archivo **`Krais-v1.0.0.apk`**.
3. Toca el archivo descargado en tus notificaciones o en la app *Archivos / Descargas*.
4. Si Android solicita permiso por primera vez, habilita **"Instalar apps desconocidas"** para tu navegador o gestor de archivos.
5. Toca **Instalar** y abre **Krais** desde tu cajón de aplicaciones.

> Consulta la guía paso a paso con capturas de flujo y consejos de NFC en [**`docs/GUIA-INSTALACION-Y-USO.md`**](docs/GUIA-INSTALACION-Y-USO.md).

---

## Cómo Operar Krais

1. **Explora los racks incluidos:** Al abrir la app verás `MDF-CORE-01` (60 puertos mapeados) y `IDF-BODEGA-02` (26 puertos). Toca cualquier puerto para abrir la ficha técnica y probar el Ping.
2. **Captura tu propio rack:** Toca el selector superior (`MDF-CORE-01`) → **`Tomar Foto`** (o **`Galería`**) → completa nombre/código/ubicación → **`Guardar Rack y Mapear`**.
3. **Mapea puertos rápido:** Cambia el botón superior de `Terreno` a `Editor`:
   - **`Tira 4-48P`**: Mueve y estira la caja azul sobre los puertos del switch o patch panel, elige cantidad y distribución (`1 fila` o `2x Alt`), y toca **`Generar`**.
   - **`Tocar Boca`**: Toca cualquier conector aislado en la foto para añadirlo y editar su ficha.
   - **`Seleccionar`**: Ajusta su ficha técnica o posición exacta con los botones de ajuste fino (`-W +W -H +H` y flechas direccionales).
4. **Etiqueta NFC / QR:** Toca el ícono **QR** en la barra superior para grabar el tag NFC del gabinete o descargar/compartir la tarjeta PNG imprimible.

---

## Arquitectura del Proyecto (Kotlin + Jetpack Compose)

```text
app/src/main/java/cl/krais/racklens/
├── KraisApplication.kt                   # Inicialización de Repository y DataStore
├── MainActivity.kt                       # Host Compose + NFC Foreground Dispatch + Deep Links
├── data/
│   ├── db/KraisDatabase.kt               # SQLite Room (RackEntity, PortEntity, RackDao)
│   ├── model/KraisModels.kt              # Modelos, MatrixGenerator, DeepLinkParser, DTOs JSON
│   └── repository/
│       ├── RackRepository.kt             # Persistencia de fotos locales (EXIF/JPEG), Room y Backups
│       └── SettingsDataStore.kt          # Preferencias persistentes (Tema, Color, Ping, Rack activo)
├── network/
│   └── PingEngine.kt                     # Ping ICMP nativo (/system/bin/ping) + TCP Socket Probe
├── nfc/
│   └── NfcQrHelper.kt                    # Lectura/escritura NDEF NFC + QR Bitmap + CameraX Decoder
└── ui/
    ├── RackLensViewModel.kt              # Estado reactivo unificado
    ├── theme/Theme.kt                    # Paleta Material 3 NOC Oscuro / Alto Contraste Día
    ├── components/
    │   ├── InteractiveRackCanvas.kt      # Lienzo táctil pinch/pan/zoom + hotspots + Tira Rápida
    │   ├── PortInspectorSheet.kt         # Bottom Sheet de puerto, Ping en vivo y Editor de ficha
    │   └── DialogsAndSheets.kt           # Gestor de Racks/Cámara, NFC/QR, Buscador y Respaldos
    └── screens/RackLensScreen.kt         # Pantalla principal móvil
```

---

## Compilar desde Código Fuente (Opcional)

Si clonas el repositorio para modificarlo en **Android Studio** (Ladybug / Jellyfish o superior):

```bash
git clone https://github.com/IgnacioColun/Krais.git
```

1. Abre la carpeta `Krais` en **Android Studio** (JDK 17, Android SDK 35).
2. Ejecuta `./gradlew testDebugUnitTest` para correr los tests unitarios.
3. Compila e instala directo en tu teléfono por USB con `Run 'app'` o genera el paquete con `./gradlew assembleRelease`.

## Licencia

Distribuido bajo licencia **MIT** ([`LICENSE`](LICENSE)).
