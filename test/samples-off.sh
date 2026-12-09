#!/bin/bash
out=$1; W=$2; shift 2; : > $out
for m in traviesa intensa tierna sarcastica misteriosa celosa mandona chismosa auto; do
  echo "=== HUMOR: $m (+18 on, sin internet)" >> $out
  ./chat.sh $m 1 $W "$@" | rg -v beginning | sed 's/^.*KiraSay : //' >> $out
done
echo DONE >> $out
