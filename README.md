# Kira AI 😈💜

App Android (APK) de chat con **Kira**, estilo WhatsApp oscuro. Funciona **sin servidor**: llama directo a **Groq** (primero, hasta 5 llaves rotando) y **Gemini** (respaldo) con tus llaves gratis, guardadas **cifradas solo en tu cel** (AES-GCM con clave del Android Keystore). Ninguna llave va en este repo ni en el APK.

**Descarga:** ver [Releases](../../releases) → `KiraAI-1.0.0.apk`

## Qué trae
- Chat estilo WhatsApp: Kira de fondo a pantalla completa, "en línea" / "escribiendo...", chip HOY, "••• Kira está escribiendo...", burbujas ~30% transparentes. La barra sube encima del teclado y el fondo NO se encoge.
- Personalidad: Kira, adulta de 23 (siempre 21+), juguetona y medio dark, habla como persona real por WhatsApp en jerga mexicana, sin narrar acciones. Modo **+18** opcional (plática de texto entre adultos) con los mismos límites duros que Mi BFF AI: nada con menores ni juvenil, nada sin consentimiento, nada con personas reales.
- Llaves: Groq x5 round-robin, 60 s de descanso por llave si da 429/401, luego Gemini, luego URL del servidor (opcional, backend Node original en `original/`).
- Recuerdos locales: "Kira, recuerda: …" + pantalla para ver/borrar.
- Modo multiagente opcional: Planificador → Especialista → Crítica (3 llamadas).
- Visión: clip 📎 para mandar foto (Groq visión o Gemini multimodal).
- 👁 **Ojos**: MediaProjection con el permiso oficial; solo captura cuando tú pides (cámara 📹 arriba, "Kira, mira mi pantalla" o la notificación "👁 Mirar").
- ✋ **Manos**: Servicio de Accesibilidad que lee el texto de pantalla y toca / desliza / escribe / atrás / inicio / recientes / abre apps. **Cada acción pide "¿Permitir?"** (en el chat o en una tarjeta encima de la otra app). Pausa en 1 toque: chip en el chat, notificación fija o mosaico "Manos Kira".
- Herramientas: dictado, voz (TTS), modo manos libres (📞), copiar/compartir, alarma, temporizador, calendario, ajustes.

## Compilar (sin Gradle)
`app/build.sh` usa aapt2 + javac + d8 + apksigner (UI en Views normales, sin Compose).
`TEST=1 app/build.sh` arma una variante SOLO para emulador que permite http (para `test/mock_server.py`).

## Arte
`art/cut.py` (rembg birefnet) recorta a Kira del fondo blanco y `art/make.py` arma el fondo degradado morado/negro, el avatar y el ícono. Sin IA generativa: es la imagen original.
