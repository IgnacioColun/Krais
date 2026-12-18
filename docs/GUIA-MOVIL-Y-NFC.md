# Guía de Terreno: Celular, PWA, Etiquetas NFC y QR

Esta guía explica cómo dejar **Krais** funcionando en tu celular en menos de 2 minutos y cómo preparar las etiquetas **NFC** y **QR** para pegarlas en tus gabinetes de red.

---

## 1. Instalar Krais en tu Celular (PWA)

Krais está diseñado como una **Progressive Web App (PWA)**: funciona a pantalla completa, guarda tus fotos y mapas en almacenamiento local persistente (`IndexedDB`) y abre incluso sin cobertura en subterráneos o salas de servidores.

### En Android (Google Chrome)
1. Abre la URL de tu despliegue (ej. `https://ignaciocolun.github.io/Krais/` o la URL de tu Agente LAN).
2. Toca el menú **`⋮`** arriba a la derecha.
3. Selecciona **"Instalar aplicación"** (o **"Agregar a la pantalla principal"**).
4. Confirma. Krais aparecerá como app nativa en tu cajón de aplicaciones.

### En iPhone / iPad (Safari)
1. Abre la URL en **Safari** (importante: Safari es el navegador requerido en iOS para instalar PWAs).
2. Toca el botón **Compartir** (cuadrado con flecha hacia arriba).
3. Desplázate y elige **"Agregar a pantalla de inicio"**.
4. Toca **Agregar**.

> **Nota sobre iluminación en salas técnicas:** Si estás frente a un rack en un pasillo muy iluminado o exterior, entra a **`⚙️ Ajustes → Apariencia Visual → ☀️ Alto Contraste Día`**.

---

## 2. Cómo Funcionan las Etiquetas NFC con Krais

Cada gabinete en Krais tiene un enlace directo único con el formato:
```text
https://ignaciocolun.github.io/Krais/?rack=rack-mdf-core
```
*(O apuntando a un puerto específico con `&port=sw01-p14`).*

### ¿Qué etiquetas NFC comprar?
Cualquier sticker adhesivo NFC pasivo económico compatible con **NTAG213**, **NTAG215** o **NTAG216** (13.56 MHz). Se recomienda pegar una etiqueta en el interior o marco de la puerta del gabinete (evita pegarla directamente sobre metal sin aislante; usa etiquetas *anti-metal* si va sobre acero).

### Grabar la etiqueta en Android (directo desde Krais)
1. Abre el rack deseado en Krais.
2. Toca el ícono **QR / NFC** en la barra superior.
3. En la pestaña **Etiqueta del Rack**, toca **`📡 Grabar enlace en etiqueta NFC`**.
4. Acerca la parte trasera de tu Android a la etiqueta NFC hasta escuchar la confirmación.
5. **En terreno:** cuando acerques el celular (incluso desde la pantalla bloqueada/desbloqueada) o uses **`📲 Leer Etiqueta NFC Ahora`** dentro de Krais, abrirá el rack exacto al instante.

### Grabar y usar la etiqueta en iPhone (iOS)
Safari en iOS no expone `Web NFC` dentro de páginas web, pero **iOS lee etiquetas URI de forma nativa desde el sistema**:
1. En Krais, abre el ícono **QR / NFC** → **`📋 Copiar Link Directo`**.
2. Abre la app gratuita **NFC Tools** en tu iPhone → *Escribir → Añadir un registro → URL / URI* → pega el link y grábalo en el tag.
3. **En terreno:** simplemente acerca la parte superior del iPhone al sticker NFC del gabinete. iOS mostrará la notificación para abrir Krais directamente en ese rack.

---

## 3. Etiquetas Imprimibles con Código QR (Respaldo Universal)

Si un gabinete aún no tiene tag NFC o estás usando un equipo sin NFC:

1. Abre el rack en Krais → ícono **QR / NFC**.
2. Verás el código QR generado 100% offline.
3. Toca **`🖨️ Descargar Etiqueta PNG`** para obtener una tarjeta lista para imprimir con:
   - Código del Rack y Ubicación
   - Código QR directo
   - ID del Tag NFC
4. En terreno puedes escanearla con la **cámara normal de tu celular** o desde Krais en **`Escanear NFC / QR → 📷 Escanear Código QR con Cámara`**.

---

## 4. Compartir Mapas con Otros Técnicos (Sin Servidor Central)

Si mapeaste 5 racks en tu celular y quieres pasarlos al teléfono de un colega:
1. Ve a **`⚙️ Ajustes → 💾 Exportar Workspace (.json)`**.
2. Envía el archivo `.json` por WhatsApp, Telegram, correo o AirDrop.
3. Tu colega abre Krais → **`⚙️ Ajustes → 📂 Importar JSON`** y tendrá todas las fotos y zonas táctiles listas en segundos.
