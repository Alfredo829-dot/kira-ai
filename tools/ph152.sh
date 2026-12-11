#!/bin/bash
# ph152.sh LISTFILE → por cada frase: FOTO / TEXTO (y si salió [FOTO] en el log)
A="/workspace/panel-cel/toolchain/sdk/platform-tools/adb -s emulator-5580"; P=${PK:-com.kiraai.app}; T=/workspace/kira-ai/tools/t15.sh
while IFS= read -r x <&3; do
  [ -z "$x" ] || [[ "$x" == \#* ]] && continue
  n0=$($A logcat -d | grep "KiraSay" | wc -l)
  $T $P say "$x" >/dev/null
  res=""
  for i in $(seq 1 40); do
    sleep 4
    L=$($A logcat -d | grep "KiraSay" | tail -n +$((n0+1)))
    k=$(echo "$L" | grep -c "assistant:.*\[foto\]")
    r=$(echo "$L" | grep "assistant:" | grep -v "\[foto\]" | wc -l)
    if [ "$k" -gt 0 ]; then res=FOTO; break; fi
    if [ "$r" -gt 0 ]; then sleep 20; L=$($A logcat -d | grep "KiraSay" | tail -n +$((n0+1))); k=$(echo "$L" | grep -c "\[foto\]"); if [ "$k" -gt 0 ]; then res=FOTO; else res=TEXTO; fi; break; fi
  done
  [ -z "$res" ] && res=NADA
  rep=$(echo "$L" | grep 'assistant:' | grep -v "\[foto\]" | tail -1 | sed 's/.*assistant: //' | cut -c1-90)
  echo "$res | $x | $rep"
done 3< "$1"
