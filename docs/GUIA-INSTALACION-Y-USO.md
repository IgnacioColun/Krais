# Guía Completa de Instalación y Operación en Android — Krais

Esta guía detalla cómo instalar la aplicación **Krais** en tu teléfono Android, cómo captura y guarda los datos localmente, y cómo operar todas sus herramientas en terreno.

---

## 1. Descargar e Instalar el APK en tu Celular

1. Entra desde el navegador de tu teléfono a:
   `https://github.com/IgnacioColun/Krais/releases/latest`
2. En **Assets**, toca **`Krais-v1.0.0.apk`** para descargarlo.
3. Abre el archivo `.apk` descargado.
4. Si aparece el aviso *"Por tu seguridad, tu teléfono no puede instalar aplicaciones desconocidas de esta fuente"*:
   - Toca **Configuración** → activa **Permitir de esta fuente** → vuelve atrás y toca **Instalar**.
5. Abre **Krais** desde el menú de aplicaciones de tu Android.

---

## 2. Almacenamiento Local y Respaldos

Krais funciona **100% offline** sin depender de servidores externos ni internet:

- **Fotos de racks:** Cuando tomas una foto con la cámara o eliges una imagen de tu galería, Krais corrige la rotación automática (EXIF), la optimiza hasta `2048px` y guarda una copia privada dentro del almacenamiento interno de la app (`filesDir/racks/`). Aunque borres la foto de tu galería, el rack sigue funcionando.
- **Base de datos de racks y puertos:** Guardada en **SQLite (Room)** dentro del dispositivo (`krais_racks.db`).
- **Configuración:** Tema (`Oscuro NOC` / `Alto Contraste Día`), coloración (`Estado` / `VLAN`), visibilidad de etiquetas, último rack abierto y parámetros de Ping se guardan en **Jetpack DataStore**.
- **Exportar / Importar Respaldo (`.krais.json`):**
  1. Toca el ícono de **Ajustes** arriba a la derecha.
  2. Toca **`Exportar`** para guardar un archivo `.krais.json` que incluye **todos tus racks, puertos y fotos**.
  3. Para restaurar en otro celular con Krais instalado, entra a **Ajustes → `Importar`** y selecciona ese archivo.

---

## 3. Cómo Fotografiar y Mapear un Rack Nuevo

1. Toca el botón superior con el código del rack actual (ej. `MDF-CORE-01`).
2. Completa:
   - **Nombre** (ej. `Switch Piso 2 · Ventas`)
   - **Código** (ej. `IDF-P2-01`)
   - **Ubicación** (ej. `Pasillo Norte Piso 2`)
   - **ID NFC** (opcional, ej. `KRAIS-IDF-P2`)
3. Toca **`Tomar Foto`** para capturar el gabinete o **`Galería`** para elegir una imagen existente.
4. Toca **`Guardar Rack y Mapear`**. Krais abrirá el rack automáticamente en modo **`Editor`**.

### Mapeo Rápido de Puertos
- **Para switches y patch panels (8, 12, 16, 24 o 48 puertos):**
  1. Selecciona **`Tira 4-48P`**.
  2. Arrastra la etiqueta **`Mover Tira`** y el círculo verde de la esquina inferior derecha hasta cubrir los puertos en la foto.
  3. Elige cantidad (`24P`, `48P`, etc.), disposición (`1 fila`, `2x Alt` para pares/impares como Cisco/Aruba, o `2x Seg`), grupos (`1`, `2` o `4` bloques), prefijo (`Gi1/0/` o `P`) y VLAN base.
  4. Toca **`Generar`**.
- **Para puertos aislados (WAN, consola, fibra):**
  1. Selecciona **`Tocar Boca`** y toca directamente el conector en la foto.
  2. Completa el formulario con IP, VLAN, equipo conectado, oficina, cable y PoE.
- **Para editar o ajustar posición:**
  1. En **`Seleccionar`**, toca un puerto y usa la barra de ajuste fino (flechas direccionales y `-W +W -H +H`) o **`Editar [Puerto]`**.
  2. Cuando termines, toca **`Editor`** arriba a la derecha para volver al modo **`Terreno`**.

---

## 4. Operación en Terreno: NFC, QR y Ping Directo

### Grabar y usar Etiquetas NFC
1. Abre el rack deseado y toca el ícono **QR** en la barra superior.
2. En la pestaña **Etiqueta del Rack**, toca **`Grabar enlace en Etiqueta NFC`**.
3. Acerca la parte trasera de tu Android a un sticker NFC (`NTAG213` / `NTAG215` / `NTAG216`).
4. **En terreno:** con el NFC de tu teléfono encendido, acerca tu celular a la etiqueta pegada en la puerta del gabinete. Android abrirá **Krais** automáticamente justo en ese rack (incluso si la app estaba cerrada).

### Etiquetas QR Imprimibles
- Desde el mismo diálogo NFC/QR, toca **`Etiqueta PNG`** para generar y compartir/imprimir una tarjeta con el **Código QR**, código del gabinete, ubicación e ID NFC.
- Para leerla en terreno, toca **QR → `Escanear NFC / QR` → `Escanear Código QR con Cámara`**.

### Ping Directo y Prueba de Puertos TCP
1. Toca cualquier puerto del rack (o encuéntralo al instante con el ícono de **Buscar** buscando por IP, oficina o equipo).
2. En la tarjeta inferior **Ping Directo al Nodo**, toca **`Hacer Ping`**.
   - Tu celular enviará paquetes **ICMP reales** por su interfaz Wi-Fi hacia esa IP y mostrará RTT mín/prom/máx, TTL, pérdida de paquetes y un gráfico *sparkline*.
   - Activa **`Continuo`** para monitorear estabilidad mientras mueves o cambias un patch cord.
   - Toca **`Probar puertos TCP`** para verificar si responden servicios (`SSH :22`, `HTTP :80`, `HTTPS :443`, `RDP :3389`, `:8080`, `WinBox :8291`).
