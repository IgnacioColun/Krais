# Guía Completa de Instalación y Operación en Android — Krais v2.0.0

Esta guía detalla cómo instalar **Krais** en tu teléfono Android y cómo escanear racks para generar planos vectoriales ordenados, asignar puntos de red y operar en terreno.

---

## 1. Descargar e Instalar el APK en tu Celular

1. Entra desde el navegador de tu teléfono a:
   `https://github.com/IgnacioColun/Krais/releases/latest`
2. En **Assets**, toca **`Krais-v2.0.0.apk`** para descargarlo.
3. Abre el archivo `.apk` descargado.
4. Si aparece el aviso *"Por tu seguridad, tu teléfono no puede instalar aplicaciones desconocidas de esta fuente"*:
   - Toca **Configuración** → activa **Permitir de esta fuente** → vuelve atrás y toca **Instalar**.
5. Abre **Krais** desde el cajón de aplicaciones.

---

## 2. Escanear un Rack y Generar su Plano Ordenado

1. Al abrir Krais por primera vez verás la pantalla limpia de bienvenida. Toca **`Escanear Rack con Cámara`** (o **`Desde Foto`** / **`Armar Manual`**).
2. En el escáner CameraX, encuadra el gabinete ayudándote de las guías y del indicador de nivel horizontal (puedes encender la linterna si hay poca luz).
3. Krais analizará automáticamente los equipos de arriba hacia abajo (Patch Panels, Switches, Firewall/Router, Ordenadores 1U, PDU, UPS) y generará la vista previa del **plano vectorial ordenado**.
   - **Opcional (IA Visión Pro):** En **Ajustes → IA Visión de Racks (Gemini)** o directamente en la pantalla de revisión puedes ingresar tu API Key gratuita de Google AI Studio para reconocimiento de modelos exactos, puertos SFP y Firewalls incluso con cables encima. Sin API Key, Krais utiliza su motor local **100% offline**.
4. Ajusta si deseas nombre, código, ubicación, cantidad de puertos o tipo de equipo en vivo y toca **`Guardar Plano Ordenado`**.

---

## 3. Asignar Puntos de Red (Área, Roseta, IP, VLAN)

1. Toca cualquier puerto del plano generado (en Patch Panel, Switch, Firewall o PDU).
2. Completa los datos del punto:
   - **Área / Oficina / Punto** (ej. `Farmacia`, `Recepción`, `Bodega`) usando el teclado o los chips rápidos.
   - **Roseta / Toma** (ej. `R-04`) y **Cable / Patch**.
   - **Equipo conectado** (ej. `PC Caja Farmacia`).
   - **Dirección IP** (con sugerencia automática de subred si ya existen IPs en el rack) y **VLAN**.
   - **Conectar cable a puerto del rack** para vincular Patch Panel ↔ Switch y dibujar el cable virtual entre ambos.
3. Toca **`Guardar y Siguiente`** para pasar inmediatamente al siguiente puerto y documentar todo el rack en minutos.
4. Usa **`Tabla de Puntos`** arriba para ver o filtrar todos los puntos del gabinete, o cambia **`Color: Área`** para distinguir visualmente cada sector.

---

## 4. Operación en Terreno: NFC, QR, Ping y Respaldos

- **Etiquetas NFC y QR:** Toca el ícono **QR** en la barra superior para grabar el enlace `krais://rack/<id>` en una etiqueta NFC o generar/compartir la tarjeta PNG imprimible.
- **Ping ICMP y Sonda TCP:** Desde la ficha de cualquier puerto con IP, toca **`Hacer Ping`**, activa **`Continuo`** o prueba puertos TCP (`22`, `80`, `443`, `3389`, `8080`, `8291`).
- **Foto Original de Referencia:** Si creaste el rack desde una foto, el botón **`Foto Real`** abajo a la izquierda te permite consultarla en cualquier momento.
- **Respaldo Portátil (`.krais.json`):** Exporta e importa todos tus racks, planos, puntos asignados y fotos desde **Ajustes**.
