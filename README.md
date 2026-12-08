# Kira AI 😈💜

App Android (APK) de chat con **Kira**, estilo WhatsApp oscuro. Funciona **sin servidor**: llama directo a **Groq** (primero, hasta 5 llaves rotando) y **Gemini** (respaldo) con tus llaves gratis, guardadas **cifradas solo en tu cel** (AES-GCM con clave del Android Keystore). Ninguna llave va en este repo ni en el APK.

**Descarga:** ver [Releases](../../releases) → `KiraAI-1.2.0.apk` (las anteriores siguen ahí de respaldo)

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

## Nuevo en 1.3 — más movimientos (el fondo sigue quieto)
- Respira, ladea y asiente la cabeza con pausas naturales; mueve la cadera y a veces los hombros.
- Gestos que reaccionan al chat: se acerca cuando le escribes, se ríe (rebote de hombros), coqueta (ladea lento y mueve la cadera), celosa (voltea la cara), triste (baja la cabeza), y reacciona a tus emojis.
- Tócala: cabeza, pelo o cuerpo reaccionan distinto (brinquito + parpadeo, el pelo se columpia).
- Si te quedas callado un rato mira a los lados o se estira.
- Pelo con física (resorte) que sigue la cabeza; colitas y trenzas con puntas que se columpian.
- Parpadeo lento de sueño en humor tierna y misteriosa.
- El humor controla qué tanto se mueve. Ajustes → 💃 Movimiento: suave / normal / vivo (o apágalo).

## Nuevo en 1.2 — Kira viva tipo Live2D
- El fondo se queda **quieto**; ya no se mueve toda la imagen. Solo se mueve **ella**, con una malla (`drawBitmapMesh`) sobre su mismo recorte:
  respira (suben hombros y pecho, ~4 s), ladea la cabeza desde el cuello (la cara/máscara es rígida, no se deforma),
  el pelo y las trenzas se mecen con retraso, parpadea con párpados hechos de su misma máscara (cada 2–6 s, a veces doble)
  y abre tantito la boca cuando escribe o habla. El humor cambia cómo se mueve (traviesa ladea más, misteriosa casi quieta…).
- Partículas del fondo apagadas de fábrica (se prenden en 🌈 Tema). Switch "Kira quieta" para ahorrar batería.
- ⋮ → 👀 Ver a Kira (sin chat): la ves completa; toca para volver.
- Pesos de la malla y párpados: `art/make12.py` → `app/res/raw/kira_rig.bin` y `kira_lid_*.webp`.

## Nuevo en 1.1
- **Más intensa y humana**: 9 humores (traviesa, intensa, tierna, sarcástica, misteriosa, celosa, mandona, chismosa o auto), modo intenso y barra de intensidad +18, aprende lo que te gusta y lo que no. Siempre adulta de 23; si sale algo de menores el +18 se apaga solo.
- **Kira viva**: respira, se mece, parpadea y le brillan los ojos; partículas según el tema; puntitos de "escribiendo"; burbujas que entran animadas; reacciones con estallido de emojis. Se puede apagar la animación (ahorra batería).
- **7 temas** de fondo (Kira igualita): noche, neón rosa, rojo pasión, lluvia, oro, bosque, nieve.
- **Barra de herramientas**: Humor, Juegos (8: verdad o reto, qué prefieres, adivina la peli, 20 preguntas, trivia, historia en cadena, batalla de rimas, reto del día), Sorpréndeme, Dibujar (Pollinations, gratis sin llave), Investigar (Wikipedia/DuckDuckGo con fuente), Notas, Recuérdame (notificación a la hora exacta, sobrevive reinicio), Tema.
- **Stickers propios de Kira** (9) y reacciones ❤️😂😈🔥😮😢; Kira también te reacciona y manda stickers.
- Mantén presionada una burbuja: reaccionar, copiar, compartir, leer en voz alta, guardar como recuerdo, otra respuesta, guardar imagen, borrar.
- Kira te escribe sola (saludo si regresas tras 3 h, y si te quedas callado 4 min).
- Buscar en el chat y exportarlo a texto.
- **Voz neural mexicana sin internet** (sherpa-onnx + Piper es_MX, se baja una vez ~23 MB desde Ajustes) y micrófono dentro de la app sin pitido.
- Más proveedores gratis: Groq x5 → OpenRouter x2 → Cohere → AIHubMix → Gemini x4 → servidor → Pollinations (sin llave).

## Licencias de terceros
- sherpa-onnx v1.13.8 (Apache-2.0) para la voz neural. Ver `third_party/README.md`.
- Voz Piper `es_MX-claude-high` (Apache-2.0, HirCoir/Piper-TTS-Spanish).
- Imágenes y texto de respaldo: Pollinations.ai (gratis, sin llave; pone marca de agua).

## Compilar (sin Gradle)
`app/build.sh` usa aapt2 + javac + d8 + apksigner (UI en Views normales, sin Compose).
`TEST=1 app/build.sh` arma una variante SOLO para emulador que permite http (para `test/mock_server.py`).

## Arte
`art/cut.py` (rembg birefnet) recorta a Kira del fondo blanco y `art/make.py` arma el fondo degradado morado/negro, el avatar y el ícono. Sin IA generativa: es la imagen original.
