#!/bin/bash
# ui.sh tap "texto"  | ui.sh shot nombre | ui.sh dump
A="/workspace/panel-cel/toolchain/sdk/platform-tools/adb -s emulator-5580"
case "$1" in
 tap) $A shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; $A shell cat /sdcard/u.xml > /tmp/u.xml
   python3 - "$2" <<'PY'
import re,sys,subprocess
import html; x=html.unescape(open('/tmp/u.xml').read()); want=sys.argv[1]
nodes=list(re.finditer(r'<node [^>]*>',x))
def tv(n): return ((re.search(r' text="([^"]*)"',n) or [0,""])[1], (re.search(r'content-desc="([^"]*)"',n) or [0,""])[1])
import os
if os.environ.get('LAST'): nodes=nodes[::-1]
nodes=sorted(nodes,key=lambda m: 0 if want in tv(m.group(0)) else 1)
for m in nodes:
    n=m.group(0); t=(re.search(r" text=\"([^\"]*)\"",n) or [0,""])[1]; d=(re.search(r"content-desc=\"([^\"]*)\"",n) or [0,""])[1]
    if want in t or want in d:
        b=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',n).group(1))))
        cx,cy=(b[0]+b[2])//2,(b[1]+b[3])//2
        subprocess.run("/workspace/panel-cel/toolchain/sdk/platform-tools/adb -s emulator-5580 shell input tap %d %d"%(cx,cy),shell=True); print('tap',t or d,cx,cy); break
else: print('NOTFOUND',want)
PY
 ;;
 long) $A shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; $A shell cat /sdcard/u.xml > /tmp/u.xml
   python3 - "$2" <<'PY'
import re,sys,subprocess
import html; x=html.unescape(open('/tmp/u.xml').read()); want=sys.argv[1]
for m in reversed(list(re.finditer(r'<node [^>]*>',x))):
    n=m.group(0); t=(re.search(r' text="([^"]*)"',n) or [0,""])[1]
    if want in t:
        b=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',n).group(1)))); cx,cy=(b[0]+b[2])//2,(b[1]+b[3])//2
        subprocess.run("/workspace/panel-cel/toolchain/sdk/platform-tools/adb -s emulator-5580 shell input swipe %d %d %d %d 900"%(cx,cy,cx,cy),shell=True); print('long',t,cx,cy); break
else: print('NOTFOUND',want)
PY
 ;;
 shot) $A exec-out screencap -p > /workspace/kira-ai/screens/$2.png; echo saved $2;;
 dump) $A shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; $A shell cat /sdcard/u.xml | grep -o 'text="[^"]\+"' | head -60;;
esac
