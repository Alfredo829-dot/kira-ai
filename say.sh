#!/bin/bash
# say.sh "texto" : escribe en el chat de Kira (emulador) y envía
A="/workspace/panel-cel/toolchain/sdk/platform-tools/adb -s emulator-5580"
/workspace/kira-ai/ui.sh tap "Mensaje" >/dev/null; sleep 0.8
$A shell input text "$(echo "$1" | sed 's/ /%s/g')"; sleep 1.2
/workspace/kira-ai/ui.sh tap "Enviar"
