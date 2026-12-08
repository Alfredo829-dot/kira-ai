# Kira AI Experimental v7

Proyecto fuente Android (Kotlin + Jetpack Compose) y backend Node.js. Esta versión añade una arquitectura experimental modular: Kira Brain (memoria + orquestación multiagente), Kira Eyes (endpoint de análisis de imágenes), Kira Hands (base para herramientas Android con confirmación) y Kira Evolution (propuestas revisables de cambios de software).

## Qué está implementado

### Android
- Chat con Gemini/Groq a través del backend; las claves no se guardan en el APK.
- Selector de razonamiento: chat directo o modo experimental multiagente.
- Identificador local aleatorio para separar los recuerdos de cada instalación.
- Acción explícita para guardar el último mensaje del usuario como recuerdo.
- Panel de métricas básicas del dispositivo y solicitud de permiso oficial de MediaProjection.
- Herramientas Android ya existentes: dictado, TTS, copiar/compartir, intents de ajustes, reloj y calendario.

### Backend
- `POST /chat`: chat con contexto de recuerdos explícitos y failover Gemini/Groq.
- `POST /agent`: flujo Planner → Specialist → Critic; devuelve plan y respuesta revisada.
- `GET /memory`: lista recuerdos de la instalación identificada por `X-Kira-User-Id`.
- `POST /memory`: guarda un recuerdo explícito `{ "content": "..." }`.
- `DELETE /memory/:id`: elimina un recuerdo.
- `POST /vision`: analiza una imagen enviada en base64 usando Gemini multimodal. Acepta `image/jpeg`, `image/png` o `image/webp`.
- `POST /evolution/propose`: genera una propuesta técnica con archivos afectados, pruebas y reversión; no modifica el código por sí sola.
- `GET /health`: estado y módulos disponibles.

Los recuerdos se guardan en `backend/data/memories.json` con permisos de archivo restrictivos. Configura un volumen persistente en el hosting o se perderán al recrear el contenedor. La app permite guardar de forma explícita; también se reconoce el mensaje `Kira, recuerda: ...`.

## Configuración del backend

Requisitos: Node.js 20 o posterior.

```bash
cd backend
npm install
cp .env.example .env
npm start
```

Configura en el entorno del servidor:

- `AI_PROVIDER=auto` (Gemini primero y Groq como respaldo), `gemini` o `groq`.
- `GEMINI_API_KEY` y `GROQ_API_KEY`.
- `GEMINI_MODEL` (por defecto `gemini-2.5-flash`).
- `GROQ_MODEL` (por defecto `llama-3.3-70b-versatile`).
- `GEMINI_VISION_MODEL` (opcional; por defecto usa `GEMINI_MODEL`).
- `KIRA_DATA_DIR` (opcional; directorio persistente para recuerdos).
- `PORT` (lo asigna normalmente el hosting).

Publica detrás de HTTPS. Antes de distribuir la app, protege el backend con autenticación por usuario, límites de uso, cuotas y monitoreo. `X-Kira-User-Id` solo separa los recuerdos; no autentica a una persona y puede falsificarse si el backend queda público.

## Conectar Android

En `app/build.gradle.kts`, configura `CHAT_API_URL` con la URL HTTPS del backend terminada en `/chat`:

```kotlin
buildConfigField("String", "CHAT_API_URL", "\"https://TU-DOMINIO/chat\"")
```

El cliente deriva `/agent` y `/memory` desde esa URL base. No uses `localhost` desde el teléfono para llegar a tu computadora.

## Crear APK

1. Abre `KiraAI_Android_Project` en Android Studio.
2. Espera la sincronización de Gradle.
3. Configura la URL HTTPS y las variables del backend.
4. Ejecuta en un dispositivo o emulador y prueba chat directo, modo experimental y guardado de recuerdos.
5. Genera el APK desde **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

Este ZIP contiene código fuente, no un APK compilado. No se pudo ejecutar una compilación Gradle en el entorno de preparación.

## Límites técnicos importantes

- **Kira Eyes:** el endpoint de visión está implementado, pero la app Android todavía no transmite la pantalla ni adjunta capturas automáticamente. El permiso MediaProjection existente solo solicita autorización; no inicia un servicio de captura continuo. No se debe anunciar visión en vivo hasta implementar el servicio foreground, notificación persistente, captura de frames y envío consentido a `/vision`.
- **Kira Hands:** las acciones actuales abren intents del sistema; no existe control universal ni silencioso del dispositivo. La automatización futura debe usar APIs oficiales, accesibilidad solo con consentimiento y confirmación para acciones sensibles.
- **Kira Evolution:** propone cambios y pruebas; no reescribe, compila ni despliega el APK autónomamente.
- **Memoria:** solo guarda información cuando el usuario lo solicita. Proporciona controles para eliminar recuerdos desde API; una futura interfaz puede listar y borrar cada recuerdo.
- **Multiagente:** cada petición experimental puede consumir hasta tres llamadas al proveedor (planner, specialist, critic), por lo que puede costar más y tardar más que el chat directo.
- La memoria actual usa JSON local en el backend; para despliegues con varias réplicas conviene migrar a una base de datos con autenticación y aislamiento por usuario.

## Seguridad y privacidad

No incluyas claves de Gemini/Groq en el APK. Usa HTTPS, autenticación real, rate limiting y almacenamiento persistente privado. No envíes capturas de pantalla sin acción y consentimiento claros. Los recuerdos son datos personales: permite revisarlos y borrarlos y limita su retención.
