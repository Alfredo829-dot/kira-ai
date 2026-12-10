#!/bin/bash
# t15.sh PKG snap NAME | PKG keys | PKG say "texto" | PKG x <extras...>
A="/workspace/panel-cel/toolchain/sdk/platform-tools/adb -s emulator-5580"; P=$1; shift
case "$1" in
 snap) $A shell rm -f /sdcard/Android/data/$P/files/$2.png; $A shell am start -n $P/com.kiraai.app.MainActivity --es t_snap "$2" >/dev/null
       for i in $(seq 1 40); do $A shell ls /sdcard/Android/data/$P/files/$2.png >/dev/null 2>&1 && break; sleep 3; done; sleep 12
       $A pull /sdcard/Android/data/$P/files/$2.png /workspace/kira-ai/screens/${SD:-v15}/$2.png >/dev/null && echo "snap $2";;
 keys) K="gemini=$(cat ~/.secrets/gemini_api_key);openrouter=$(cat ~/.secrets/openrouter_key)"
       $A shell "am start -n $P/com.kiraai.app.MainActivity --es t_keys '$K'" >/dev/null 2>&1; echo "llaves enviadas (no impresas)";;
 say) $A shell am start -n $P/com.kiraai.app.MainActivity --es t_say "'$2'" >/dev/null; echo "dijo: $2";;
 x) shift; $A shell am start -n $P/com.kiraai.app.MainActivity "$@" >/dev/null;;
esac
