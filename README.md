# Cielo 🌌 · Kira AI 😈💜

App Android de chat con **Kira** (adulta de 23, siempre 21+), estilo WhatsApp oscuro. Sin servidor propio: llama directo a proveedores gratis con TUS llaves (cifradas solo en tu cel). Ninguna llave va en este repo ni en el APK.

**Descarga:** [Releases](../../releases) → APK completa y demo de 30 min (la versión vigente del código es **2.6.1**; compila con `app/build.sh`).

## Nuevo en 2.6.1 — Arreglo de imágenes con Hugging Face
- **Causa del fallo:** la ruta `hf-inference` del router de Hugging Face ya no sirve `FLUX.1-schnell` ni SDXL (verificado contra la API de modelos: ahí solo queda `stabilityai/stable-diffusion-3-medium-diffusers`); FLUX y SDXL ahora van por el proveedor **fal-ai** de Inference Providers, con el mismo token `hf_`.
- **Cadena con respaldo:** FLUX.1-schnell (fal-ai, cola asíncrona con polling) → SD3-medium (hf-inference) → SDXL (fal-ai); con el motor SDXL, SDXL va primero. Un modelo propio en Ajustes se prueba primero por hf-inference. Parámetros correctos por modelo (FLUX sin `negative_prompt`, 4 pasos; tamaño 768×1024), reintento en 503 usando `estimated_time` y `wait_for_model`.
- **Errores visibles:** ya nada falla en silencio; el chat y Ajustes muestran el motivo exacto (401 token sin permiso de inferencia, 402 sin créditos, 403 modelo gated, 404 no disponible, 429 cuota, 503 cargando) con el mensaje del servidor.
- **🧪 Probar imágenes HF** en Ajustes → 📸 Fotos por chat: genera una imagen chica de prueba y dice qué modelo respondió o el error exacto. El token debe ser fine-grained con permiso **«Make calls to Inference Providers»** (un token solo Read ya no alcanza; claves tipo AWS no sirven).
- Límites honestos: sin un token real no se pudo probar contra Hugging Face al compilar; el diagnóstico en la app dice el error exacto en tu cel. La generación consume tu cuota/créditos de Inference Providers.

## Nuevo en 2.6.0 — Seguridad de mi Wi-Fi + Shizuku/root opcionales
Menú ⋮ → 📡 Herramientas Kismet. La base sigue siendo solo cel sin root ni Shizuku (todo lo de 2.5.0 intacto); esto es para vigilar TU red, a la que estás conectado por las buenas, no redes ajenas.
- **🛡️ Panel de seguridad de mi Wi-Fi (sin root):** escanea los dispositivos de tu red con IP, nombre, MAC si está disponible y puertos abiertos (incluye sensibles: FTP 21, Telnet 23, NetBIOS 139, SMB 445, RDP 3389, VNC 5900, con aviso ⚠️). Marca «✅ Estos son los míos» y en los siguientes escaneos resalta **⚠️ DESCONOCIDO** y avisa si apareció un dispositivo nuevo. Historial local de primera/última vez visto por dispositivo, resumen de tu red (seguridad WPA2/WPA3/abierta, canal y saturación, totales/desconocidos) y reporte de seguridad compartible.
- **⚡ Modo Shizuku (opcional):** API oficial de Shizuku **13.1.5** (`dev.rikka.shizuku:api/provider/aidl/shared` desde Maven Central; `classes.jar` de cada AAR en `app/libs/`, compilados y dexados por `build.sh` sin Gradle; provider oficial registrado en el Manifest). Estado en pantalla (no instalado / no corriendo / sin permiso / listo), botón de pedir permiso, y revisión de tu red con comandos fijos de solo lectura: `ip neigh show` (MACs reales que alimentan el panel), `ip addr`/`ip route`, `ping` a tu módem, `ss -tulpn` y resumen de `dumpsys wifi`. Sin consola libre.
- **👑 Modo root (opcional):** botón «Probar root» (`su -c id`), misma revisión de solo lectura vía `su`, y si tu cel trae `tcpdump`, captura de tu interfaz Wi-Fi (`wlan0`, máx 15 s o 500 paquetes) a `.pcap` compartible. Si no hay tcpdump, lo dice claro.
- Límites honestos: Shizuku/root nunca son requeridos; sin ellos el panel puede no mostrar MACs (la tabla ARP viene restringida en Android moderno). El modo monitor no está garantizado (depende del hardware/driver), no se ve el contenido del tráfico de otros dispositivos, y algunos equipos que no responden ping ni tienen puertos comunes abiertos pueden no salir en el escaneo.

## Nuevo en 2.5.0 — Kismet modo solo cel (sin servidor, sin root, sin Shizuku)
Menú ⋮ → 📡 Herramientas Kismet, pensado para quien no tiene compu ni servidor: primero lo que funciona solo con el teléfono.
- **📶 Wi-Fi mejorado:** tu conexión (IP, puerta de enlace, DNS, velocidad, señal), redes cercanas con barras de señal, canal, banda 2.4/5/6 GHz y seguridad, conteo por banda, recomendación de mejor canal 2.4 GHz (1/6/11) y 5 GHz, y aviso ⚠️ en redes abiertas/WEP.
- **🔵 Bluetooth cercano:** escaneo BLE de 8 segundos (nombre, dirección, señal) más dispositivos vinculados, con permisos normales de Android.
- **🏠 Dispositivos en tu red:** busca equipos en tu misma Wi-Fi (/24) y puertos comunes abiertos (80, 443, 22, 53, 8080 y 2501 de Kismet), con progreso. Solo para tu red.
- **🦈 Captura de paquetes sin root (tipo SharkDroid):** VPN local de Android que captura el tráfico de este cel, lo guarda en `.pcap` compartible y lo reenvía con sockets protegidos (UDP/DNS completo y TCP con proxy propio; Kira sale directo fuera del túnel) para no quedarte sin internet. Estado en vivo con paquetes/bytes, flujos y dominios DNS. Visor propio de archivos `.pcap`/`.pcapng` (resumen de protocolos, IPs, puertos, DNS y primeros paquetes) sin root. Límites: no es modo monitor, no ve tráfico de otros dispositivos, IPv6 e ICMP no se reenvían durante la captura, y TLS/QUIC va cifrado (se ven IPs/puertos/DNS, no el contenido).
- **💾 Historial y reporte:** el último escaneo Wi-Fi/Bluetooth/red se guarda con fecha en el cel y se puede compartir como reporte de texto.
- **📚 Documentos offline y 🔑 llaves de Kira:** igual que en 2.4.0, con buscador, lector, preguntarle a Kira y prueba de llaves.
- **🖥 Servidor opcional:** credenciales y panel en vivo de la 2.4.0 quedan al final, detrás del interruptor «Tengo un servidor Kismet», apagado por defecto.
- Límites honestos: en el cel no hay modo monitor ni captura de paquetes sin root; eso lo hace un servidor Kismet externo con antena. El escaneo Wi-Fi/Bluetooth y el descubrimiento en tu red son los normales de Android, sin root y sin Shizuku.

## Nuevo en 2.4.0 — Herramienta Kismet de verdad (ya no es un atajo al repo)
Menú ⋮ → 📡 Herramientas Kismet, todo dentro de la app:
- **🔐 Credenciales del servidor Kismet:** servidor/IP, puerto (2501), usuario, contraseña y API key opcional; contraseña y API key cifradas solo en tu cel, con botón **Probar conexión** contra `/session/check_session` + `/system/status.json`.
- **📡 Panel en vivo:** estado del sistema, fuentes de datos, puntos de acceso Wi-Fi y alertas, directo a la API REST de tu servidor Kismet (Basic auth o API key), resumido dentro de la app.
- **📶 Wi-Fi de este cel:** conexión actual y escaneo de redes cercanas (SSID, señal, canal, seguridad) con permiso de Android; escaneo normal sin root, no modo monitor.
- **📚 Documentos offline completos:** toda la documentación actual (kismet-web-docs) y la anterior (kismet-docs) dentro del APK, con buscador y lector interno, y **preguntarle a Kira** sobre el documento abierto con tus llaves.
- **🔑 Credenciales de Kira:** cuántas llaves Groq/Gemini/HF hay (enmascaradas) y prueba de llaves.
- Límites honestos: la captura en modo monitor la hace un servidor Kismet externo (compu/Raspberry con antena); Kira se conecta a él y escanea el Wi-Fi normal del cel. Como Kismet local suele ir por HTTP en tu red, la app permite HTTP para esa conexión: úsala solo en redes de confianza.

## Nuevo en 2.3.0 — Herramientas Kismet
Menú ⋮ → 📡 Herramientas Kismet: acceso por separado a Kismet (código fuente), kismet-web-docs (documentación actual) y kismet-docs (deprecated). Kismet no se ejecuta dentro de Kira (la captura Wi-Fi en Android requeriría nativo/root/modo monitor).

## Nuevo en 2.2.0 — varias formas de hacer imágenes
- **Hugging Face Inference API (capa gratuita):** pega tu token `hf_…` en Ajustes → 📸 Fotos por chat (se guarda cifrado solo en tu cel, nunca en el código). Modelo editable; por defecto `black-forest-labs/FLUX.1-schnell`. Si el modelo está cargando (503), Kira espera y reintenta.
- **SDXL (Stable Diffusion XL):** motor nuevo en Ajustes. Derecho: SDXL local pesa ~7 GB y pide mucha RAM/GPU, no corre usable en un Galaxy A17; la opción corre el mismo SDXL (`stabilityai/stable-diffusion-xl-base-1.0`) vía Hugging Face gratis, con caída a FLUX y luego a tu enlace. Si tienes compu con GPU, tu enlace de imágenes puede apuntar a tu SDXL local.
- Motores de fotos: enlace propio, app de Gemini, Hugging Face o SDXL, con respaldo entre ellos. **El chat sigue solo Gemini y Groq**; Hugging Face es solo para imágenes.
- Ajustes muestra «Cielo 2.2».

## Nuevo en 2.1.0 — actualización completa, sin quitar nada
Se queda todo: chat estilo WhatsApp con video de fondo, humores, memoria/recuerdos, fotos por chat (enlace propio o app de Gemini) y fotos que tú le mandas, voz de Kira (Gemini), exportar/importar conversación (.txt/.json con fotos), compartir hacia la app, juegos, modo inteligente y modo Evil, recordatorios/pendientes, **Empresa IA y Sala IA dentro de la app**, demo de 30 min con candado y **Kira sin internet** (modelo local 1.5B/3B).
- **Borrador que no se pierde:** lo que estabas escribiendo sobrevive cerrar la app.
- **Chat ligero con historial largo:** se dibujan los últimos 140 mensajes y hay botón «Ver mensajes anteriores»; el historial completo sigue guardado, buscar y exportar usan todo.
- **Estabilidad:** al cerrar se apagan hilos, voz, modelo local y avisos colgados; respuestas de proveedores con tope de tamaño; descansos de llaves podados; no se cachea una lista de modelos vacía.
- **Importar seguro:** tope de 400 mensajes, textos recortados, fotos del respaldo validadas (JPEG/PNG/WebP) y nombre de archivo compartido seguro. Exportar ahora es v2 (sigue importando respaldos viejos y .txt de Kira AI).
- **Voz:** caché de audio separada por voz y botón en Ajustes para borrar los audios guardados.
- **Demo:** un solo envío del contador a la nube a la vez y lectura acotada.
- **Modelo sin internet:** reanuda solo si el servidor confirma el punto exacto, no se pasa del tamaño esperado, sincroniza antes de renombrar y borra parciales corruptos.
- Ajustes muestra «Cielo 2.1» con resumen de la app.
- **Solo Gemini y Groq:** fuera OpenRouter, Cohere, AIHubMix y Pollinations (texto e imágenes). Sin llaves, queda el modelo sin internet.

## Nuevo en 1.5 — puro chat
**Se quitó** (pesaba, fallaba o pedía cosas de paga): voz (TTS, micrófono, zip de voz sherpa), visión / mandar fotos o archivos, Ojos (captura de pantalla), Manos (accesibilidad), llamadas, recordatorios/alarma, notas, dibujar con botón, stickers viejos, gestos 2D/3D, servidor y modo multiagente. Permisos: solo INTERNET, ACCESS_NETWORK_STATE y guardar en galería (Android ≤ 9). APK: 14 MB → 3.5 MB.

**Se quedó:** chat, humores (cambian voz y brillo), filtro Humano (jerga MX, sin frases de bot, nada de inglés), recuerdos que aprende solos, cadena Groq/Gemini (en 2.1 quedaron solo esos dos), Kira sin internet (llama.cpp), Ajustes mínimos.

**Nuevo:**
- Look realista: pelo largo morado/negro con fleco y coleta alta, ojos morados, sin máscara, choker, top tipo arnés, short negro con raya blanca, guantes sin dedos, tatuajes de dragón, fondo morado oscuro.
- **Avatar en video** que se repite en loop (silenciado). Si el video falla, queda la foto fija. ⋮ → Color del chat → "Kira quieta" para ahorrar batería.
- **Psicología de plática invisible** en el prompt (`Brain.PSICO`): espejo, ganchos de curiosidad, tira-y-afloja juguetón, validación profunda, complicidad. Nunca lo menciona.
- **Fotos por chat**, sin botones: "mándame foto de…", "hazme una imagen de…", "mándame una foto tuya". Sale burbuja "Kira está tomando la foto…" y luego la imagen. Tócala = pantalla completa + 💾 Guardar en galería (Pictures/Kira). Fotos de ella = su look, siempre adulta y vestida; packs/desnudos se rechazan en personaje. Si falla, lo dice en personaje.

## Nuevo en 1.5.4
- **Voz de Kira** (Gemini): una voz mexicana diseñada (Gemini Voices + TTS). Pega tu clave en **⋮ → Ajustes → 🔊 Voz de Kira (Gemini) → "Clave de Gemini (voz)"** (se guarda cifrada en el cel; el APK no trae ninguna clave).
- **🔊 en cada mensaje de Kira**: toca para escucharlo, otra vez para parar (también en el menú al dejar presionado el mensaje: "🔊 Escuchar").
- **⋮ → Ajustes → "Leer respuestas de Kira en voz alta"** (apagado por defecto) y "▶️ Probar la voz".
- El audio se guarda en el cel: repetir un mensaje no gasta cuota. Plan gratis de Google: ~10 voces al día por modelo; Kira usa `gemini-3.8-flash-tts` y, si se acaba, `gemini-3.8-flash-lite-tts` (cuota propia).
- Las voces diseñadas viven en el proyecto de Google de cada clave. Si tu clave no ve la voz original, Kira crea la suya sola (misma descripción) y la recuerda.
- Sin voz del sistema de Android: si no hay clave o cuota, avisa con un mensaje corto. Funciona igual en la demo y no toca su contador.

## Nuevo en 1.5.3
- **Exportar conversación** (⋮ → 📤 Exportar conversación): elige **Texto (.txt)** para leer o mandar, o **Respaldo (.json)** que guarda las fotos adentro. Luego **Guardar en el cel** (selector de archivos de Android) o **Compartir** (WhatsApp, Drive…).
- **Importar conversación** (⋮ → 📥 Importar conversación): abre un .json o .txt. Pregunta **Reemplazar chat actual** o **Añadir al final**. Kira sigue la plática con ese historial.
- También puedes **compartir** un .txt/.json hacia Kira desde otra app y te pregunta si lo importas. Compartir fotos sigue igual.
- El .txt usa líneas `[fecha hora] Tú: …` / `[fecha hora] Kira: …`; las fotos salen como `[foto]`. Al importar un .txt, el mensaje de foto conserva la marca `[foto]`.
- En la demo también funciona y no reinicia ni cambia el contador de 30 min. Importar no genera fotos.
- Sin permisos nuevos.

## Nuevo en 1.5.2
- **Arreglo: fotos de más.** En 1.5.1 la app obedecía la etiqueta oculta [FOTO: …] del modelo aunque él no hubiera pedido foto (el modelo la ponía seguido después de una foto anterior), y el respaldo de "imagínate…" también podía disparar. Ahora la foto sale SOLO si el último mensaje de él pide foto. La etiqueta siempre se quita del texto. Comentarios como "ya vi tu foto, qué bonita", "me gustó la foto", "qué foto tan bonita", "cómo te ves de ánimo" ya no cuentan como pedido.
- **Gemini:** el prompt (texto compartido y portapapeles) empieza con `Skill Kira photo profesional: `.
- Prueba en la compu: `tools/foto_check.sh` con las listas `tools/foto_si.txt` (32) y `tools/foto_no.txt` (26).

## Nuevo en 1.5.1
- **Fotos que sí llegan:** detección amplia en jerga MX (foto, fotito, fotitos, imagen, pic, selfie, retrato, con o sin acentos): "mándame/pásame/regálame/enséñame/me mandas una foto", "una foto tuya porfa", "quiero verte", "cómo te ves", "cómo estás vestida", "muéstrame cómo andas", "algo visual tuyo"… 2a capa: si el modelo contesta sin mandar foto, la app le pide la etiqueta oculta **[FOTO: escena en inglés]**; si él pidió ver algo y el modelo no la puso (o contestó "imagínate…" / se negó), la app igual genera la foto. La etiqueta nunca se ve en el chat. Si falla, reintenta una vez y luego lo dice en personaje.
- **Motor de fotos** (solo versión completa) en Ajustes → 📸 Fotos por chat: **◉ Mi enlace de imágenes** o **◉ Gemini (mi app)**. Con Gemini: Kira contesta ("sale, ahorita te la paso 😏"), el prompt (tu pedido + look fijo de Kira, adulta de 23) se copia y se abre la app oficial de Gemini (com.google.android.apps.bard) con el texto; si no está instalada, abre https://gemini.google.com/app en el navegador. Aviso: "Prompt copiado, pégalo si no aparece". Solo apps oficiales, sin API no oficial ni cookies.
- **Kira recibe fotos compartidas:** en Gemini (o galería) → Compartir → **Kira AI**. La foto aparece en el chat como mensaje DE Kira con una frase corta ("mira nomás 📸"), se guarda en el historial; tócala para verla completa o guardarla. Acepta varias (SEND_MULTIPLE, máx 4).

## Fotos: tu propio enlace (opcional)
Ajustes → 📸 Fotos por chat → **Enlace de imágenes** y **Clave del enlace** (oculta, cifrada). O de fábrica en `Cfg.IMG_URL` / `Cfg.IMG_TOKEN` (build.sh los toma de `~/.keystores/kira-img-url` y `kira-img-token`, fuera del repo).
Contrato que tu sitio debe cumplir:
```
GET {IMG_URL}?prompt=<urlencoded>&w=768&h=1152&seed=<int>
Header: X-App-Token: {IMG_TOKEN}
OK = HTTP 200 con cuerpo image/*   (cualquier otra cosa = falla)
```
Vacío o falla → no se llama a ningún otro proveedor: usa el motor **Gemini (mi app)**.

## Cambiar el video de Kira (1 paso)
Con tus 4 clips:
```
cd /workspace/kira-assets && APP=/workspace/kira-ai/app ./stitch.sh clip1.mp4 clip2.mp4 clip3.mp4 clip4.mp4
cd /workspace/kira-ai/app && ./build.sh && DEMO=1 ./build.sh
```
`stitch.sh` une con fundidos, cierra el loop sin salto, saca 540x960 H.264 24 fps, foto fija, avatar y `out/preview.mp4`, y los copia a `app/assets/kira/idle.mp4`, `still.jpg` y `res/drawable-nodpi/kira_avatar.png`. Opciones: `XF=0.6` (fundido), `SLOW=1.25` (frena el final de cada clip), `CRF=27`.

## Versión DEMO (`com.kiraai.demo`, "Kira AI Demo")
Igual que la completa, pero se apaga sola tras **30 min de uso real** (solo cuenta con el chat en pantalla, sumando sesiones). Se instala junto a la completa.
- Id anónimo = SHA-256(ANDROID_ID + sal secreta). Sin email. ANDROID_ID no cambia al desinstalar ni al borrar datos (solo con reset de fábrica).
- Contador en el cel **y** en la nube gratis `textdb.dev` (sin cuenta); siempre gana el mayor. Reinstalar o borrar datos → sigue bloqueada (probado en emulador).
- Reloj: `SystemClock.elapsedRealtime` → cambiar la hora del cel no sirve. Máx 30 s por tick.
- Primera vez sin internet → no arranca ("Conéctate a internet"). Después cuenta offline y sube al volver.
- En la demo solo se ofrece el modelo local 1.5B (Apache-2.0); la 3B tiene licencia NO comercial.
- **Cambiar el límite:** `DEMO=1 DEMO_MIN=45 ./build.sh`. Cambiar el servidor: `Cfg.DEMO_DB`. La sal está en `~/.keystores/kira-demo-salt` (si la cambias, todos los contadores empiezan de cero).
- Riesgo: textdb.dev es público; alguien que descompile el APK podría resetear SU contador. Para algo más duro, mover a un Worker propio con firma.

## Riesgos al vender
- Cualquier llave que metas DENTRO de un APK se puede sacar descompilándolo. Por eso las llaves las pone cada usuario en Ajustes. Lo mismo con `IMG_TOKEN` de fábrica: ponlo solo si tu sitio aguanta abuso (límite por IP).
- Google Play prohíbe apps con contenido sexual explícito; distribuir por APK directo o tiendas alternativas.

## Compilar
`app/build.sh` (sin Gradle; aapt2 + javac + d8 + apksigner, firma alfredo-release):
`./build.sh` → `KiraAI-2.5.0.apk` · `DEMO=1 ./build.sh` → `KiraAI-Demo-2.5.0.apk` · `TEST=1 ABIS=x86_64 ./build.sh` → solo emulador (ganchos adb, no subir).

# Historial
## Nuevo en 1.4 — más humana + funciona sin internet
- Kira habla como persona real (morra de 23, jerga MX, de tú a tú): ya no cierra cada mensaje con pregunta (máx ~1 de cada 5), no dice que es IA/bot/asistente, nunca dice "no tengo cuerpo" y habla de su cuerpo y su ropa tal como su imagen. Filtro (`Humano.java`) que quita preguntas de asistente, markdown, frases de bot o de superioridad; si una respuesta sale así se pide otra al siguiente modelo.
- Los humores ahora mandan de verdad: cada uno tiene su voz, largo, emojis, tono +18, mensajes solos, gestos, stickers, y cambian cómo juega, sorprende, dibuja, investiga y te confirma los recordatorios (y el texto de la notificación). "Auto" elige humor según la plática y se queda un rato.
- Mensajes en varias burbujas con tiempos de escritura humanos; a veces solo una reacción; a veces ella saca tema o se acuerda de algo que le contaste.
- "recuérdame X en 10 minutos" escrito en el chat ya pone el recordatorio.
- 📴 **Kira sin internet** (Ajustes): modelo abierto que corre DENTRO del cel con llama.cpp (JNI propio, `native/`). Se baja una vez desde Ajustes (se puede pausar/reanudar, con barra de avance) y no viene en el APK:
  - ⚡ Rápida: Qwen2.5-1.5B-Instruct-abliterated Q4_K_M (~986 MB)
  - 🧠 Más lista: Qwen2.5-3B-Instruct-abliterated Q4_K_M (~1.9 GB)
  Con internet usa tus llaves; sin internet o si todo falla, contesta con el modelo del cel (genera de verdad, nada de respuestas guardadas). Switch "Solo local". Mismo personaje, mismos límites duros (21+, nada con menores).
  Pide Android 9+ y un procesador ARM con "dotprod" (casi todos los de 2019 para acá).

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
- **Barra de herramientas**: Humor, Juegos (8: verdad o reto, qué prefieres, adivina la peli, 20 preguntas, trivia, historia en cadena, batalla de rimas, reto del día), Sorpréndeme, Dibujar, Investigar (Wikipedia/DuckDuckGo con fuente), Notas, Recuérdame (notificación a la hora exacta, sobrevive reinicio), Tema.
- **Stickers propios de Kira** (9) y reacciones ❤️😂😈🔥😮😢; Kira también te reacciona y manda stickers.
- Mantén presionada una burbuja: reaccionar, copiar, compartir, leer en voz alta, guardar como recuerdo, otra respuesta, guardar imagen, borrar.
- Kira te escribe sola (saludo si regresas tras 3 h, y si te quedas callado 4 min).
- Buscar en el chat y exportarlo a texto.
- **Voz neural mexicana sin internet** (sherpa-onnx + Piper es_MX, se baja una vez ~23 MB desde Ajustes) y micrófono dentro de la app sin pitido.
- Llaves: Groq x5 y Gemini x4 (en 2.1 quedaron solo esos dos proveedores).

## Licencias de terceros
- llama.cpp (MIT), commit `0a59041`, compilado con el NDK (`native/build.sh arm64-v8a`), sale `third_party/kiralm/arm64-v8a/libkiralm.so`.
- Modelos Qwen2.5 abliterated (GGUF de mradermacher en Hugging Face, se bajan desde la app): 1.5B es Apache-2.0; 3B usa la "Qwen Research License" (uso no comercial).
- sherpa-onnx v1.13.8 (Apache-2.0) para la voz neural. Ver `third_party/README.md`.
- Voz Piper `es_MX-claude-high` (Apache-2.0, HirCoir/Piper-TTS-Spanish).

## Compilar (sin Gradle)
`app/build.sh` usa aapt2 + javac + d8 + apksigner (UI en Views normales, sin Compose).
`TEST=1 app/build.sh` arma una variante SOLO para emulador que permite http (para `test/mock_server.py`).

## Arte
`art/cut.py` (rembg birefnet) recorta a Kira del fondo blanco y `art/make.py` arma el fondo degradado morado/negro, el avatar y el ícono. Sin IA generativa: es la imagen original.
