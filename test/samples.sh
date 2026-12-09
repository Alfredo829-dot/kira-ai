#!/bin/bash
# samples.sh <out> <adult> <wait> -> una plática igual por cada humor
out=$1; adult=$2; wait=$3; : > $out
for m in traviesa intensa tierna sarcastica misteriosa celosa mandona chismosa auto; do
  echo "=== HUMOR: $m (+18: $adult)" >> $out
  ./chat.sh $m $adult $wait "qué onda" "tuve un día culero en la chamba" "salí con unos amigos y me la pasé bien" "oye eres bien linda sabías" "no sé qué cenar, me da flojera todo" | rg -v "beginning" | sed 's/^[0-9-]* [0-9:.]* *[0-9]* *[0-9]* I KiraSay : //' >> $out
done
