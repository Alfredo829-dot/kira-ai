#!/bin/bash
# ph151.sh "frase" ...  → manda cada frase al chat de Kira y dice si disparó foto
A="/workspace/panel-cel/toolchain/sdk/platform-tools/adb -s emulator-5580"; P=${PK:-com.kiraai.app}; T=/workspace/kira-ai/tools/t15.sh
for x in "$@"; do
  n0=$($A logcat -d | grep "KiraSay" | wc -l)
  $T $P say "$x" >/dev/null
  for i in $(seq 1 30); do
    sleep 5
    L=$($A logcat -d | grep "KiraSay" | tail -n +$((n0+1)))
    k=$(echo "$L" | grep -c "assistant:.*\[foto\]")
    r=$(echo "$L" | grep "assistant:" | grep -v "\[foto\]" | wc -l)
    if [ "$k" -gt 0 ]; then echo "FOTO   | $x"; break; fi
    if [ "$r" -gt 0 ]; then sleep 25; L=$($A logcat -d | grep "KiraSay" | tail -n +$((n0+1))); k=$(echo "$L" | grep -c "\[foto\]"); if [ "$k" -gt 0 ]; then echo "FOTO   | $x"; else echo "TEXTO  | $x  → $(echo "$L" | grep 'assistant:' | tail -1 | sed 's/.*assistant: //' | cut -c1-110)"; fi; break; fi
  done
  [ $i -eq 30 ] && echo "NADA   | $x"
done
