<div align="center">
  <img src="docs/krais-logo.png" alt="Krais App Icon" width="92" height="92">
  <h1>Krais — Smart Rack Lens & Blueprint (App Nativa Android)</h1>
  <p><strong>Aplicación móvil instalable (.apk) que analiza fotografías de racks para generar planos vectoriales ordenados, asignar puntos de red (área, roseta, IP, VLAN), grabar etiquetas NFC/QR y ejecutar Ping ICMP directo desde el celular.</strong></p>
  <p>
    <a href="https://github.com/IgnacioColun/Krais/releases/latest"><strong>Descargar APK para Android (Última Versión v2.0.0)</strong></a> ·
    <a href="docs/GUIA-INSTALACION-Y-USO.md">Guía Completa de Instalación y Uso</a>
  </p>
</div>

---

## ¿Qué resuelve Krais v2.0.0?

En terreno, fotografiar un rack con cables colgando, poca luz o en ángulo hacía difícil ubicarse sobre la foto original. **Krais v2.0.0** reemplaza la foto cruda por un **plano vectorial CAD generado al instante**:

1. **Escáner guiado CameraX con nivel de horizonte y linterna:** Toma la foto de tu gabinete sin necesidad de condiciones de estudio (o importa una imagen desde tu galería).
2. **Detección inteligente (IA Visión Gemini opcional + Visión Local Offline):** Identifica Patch Panels, Switches (8/12/16/24/48 puertos + SFP+), Firewalls/Routers, Ordenadores 1U, PDU y UPS, genera el **plano ordenado en vivo** y te permite ajustarlo antes de guardar.
3. **Asignación rápida de puntos de red:** Toca cualquier puerto del plano generado para registrar en segundos **Área/Oficina** (ej. `Farmacia`, `Recepción`, `Bodega`), **Roseta/Toma**, **Equipo conectado**, **Dirección IP**, **VLAN** y enlace entre equipos, con botón **`Guardar y Siguiente`**.
4. **Tabla de Puntos + Ping ICMP + NFC/QR:** Filtra por Estado, VLAN o Área, consulta el directorio completo de puntos y ejecuta Ping ICMP / sonda TCP directo desde tu Android.

---

## Cómo Descargar e Instalar en tu Celular Android

1. Desde tu teléfono Android, abre **[Releases](https://github.com/IgnacioColun/Krais/releases/latest)**.
2. Descarga el archivo **`Krais-v2.0.0.apk`**.
3. Toca el archivo descargado en tus notificaciones o en *Archivos / Descargas*.
4. Si Android lo solicita, habilita **"Instalar apps desconocidas"** para tu navegador o gestor de archivos.
5. Toca **Instalar** y abre **Krais**.

> Consulta todos los detalles en [**`docs/GUIA-INSTALACION-Y-USO.md`**](docs/GUIA-INSTALACION-Y-USO.md).

---

## Arquitectura del Proyecto (Kotlin + Jetpack Compose)

```text
app/src/main/java/cl/krais/racklens/
├── KraisApplication.kt                   # Inicialización de Repository y DataStore
├── MainActivity.kt                       # Host Compose + NFC Foreground Dispatch + Deep Links
├── vision/
│   └── RackVisionAnalyzer.kt             # Preprocesamiento + IA Gemini Vision + CV Local Offline
├── data/
│   ├── db/KraisDatabase.kt               # SQLite Room (RackEntity, RackUnitEntity, PortEntity)
│   ├── model/KraisModels.kt              # Modelos, SchematicLayoutEngine, DeepLinkParser, DTOs JSON
│   └── repository/
│       ├── RackRepository.kt             # Persistencia local Room, fotos de referencia y Backups
│       └── SettingsDataStore.kt          # Preferencias (Tema, Color, Cables, Gemini Key, Ping)
├── network/
│   └── PingEngine.kt                     # Ping ICMP nativo (/system/bin/ping) + TCP Socket Probe
├── nfc/
│   └── NfcQrHelper.kt                    # Lectura/escritura NDEF NFC + QR Bitmap + CameraX Decoder
└── ui/
    ├── RackLensViewModel.kt              # Estado reactivo unificado y flujo de escaneo/edición
    ├── theme/Theme.kt                    # Paleta Material 3 NOC Oscuro / Día Claro + colores por Área
    ├── components/
    │   ├── RackCameraScanner.kt          # Escáner CameraX con guías y nivel de inclinación
    │   ├── SchematicRackCanvas.kt        # Renderizador vectorial CAD interactivo del rack
    │   ├── RackBlueprintReviewDialog.kt  # Revisión en vivo del plano generado y constructor manual
    │   ├── PortInspectorSheet.kt         # Asignación rápida de punto de red + Ping ICMP en vivo
    │   └── DialogsAndSheets.kt           # Mis Racks, Tabla de Puntos, NFC/QR, Buscador y Ajustes
    └── screens/RackLensScreen.kt         # Pantalla principal móvil y bienvenida sin demos
```

## Licencia

Distribuido bajo licencia **MIT** ([`LICENSE`](LICENSE)).
