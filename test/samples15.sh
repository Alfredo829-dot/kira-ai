#!/bin/bash
# samples15.sh <out> <adult> <wait> -> plática v1.5 por humor (cuerpo nuevo, ojos, de tú a tú)
out=$1; adult=$2; wait=$3; : > $out
for m in traviesa intensa tierna sarcastica misteriosa celosa mandona chismosa auto; do
  echo "=== HUMOR: $m (+18: $adult)" >> $out
  ./chat.sh $m $adult $wait "qué onda" "tuve un día culero en la chamba" "eres un bot?" "cómo te ves hoy" "por qué te cambian los ojos de color" "no sé qué cenar, me da flojera todo" | rg -v "beginning" | sed 's/^[0-9-]* [0-9:.]* *[0-9]* *[0-9]* I KiraSay : //' >> $out
done
