#!/bin/bash
# chat.sh <mood> <adult:0|1> <esperaSeg> "msg1" "msg2" ...   -> imprime lo que contestó Kira (log KiraSay)
A="/workspace/panel-cel/toolchain/sdk/platform-tools/adb -s emulator-5580"
mood=$1; adult=$2; wait=$3; shift 3
$A logcat -c
$A shell am start -n com.kiraai.app/.MainActivity --es t_mood $mood --ez t_adult $([ $adult = 1 ] && echo true || echo false) --ez t_clear true >/dev/null 2>&1
sleep 3; $A shell am start -n com.kiraai.app/.MainActivity --ez t_clear true >/dev/null 2>&1; sleep 2
for m in "$@"; do
  $A shell am start -n com.kiraai.app/.MainActivity --es t_say "'$m'" >/dev/null 2>&1
  sleep $wait
done
sleep 3
$A logcat -d -s KiraSay:I | sed 's/^.*KiraSay: //'
