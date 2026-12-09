# Reproduce lo que contestaba la 1.3: mismo prompt de la 1.3 (persona + "TU HUMOR"), sin filtro, mismo proveedor (Groq gpt-oss-120b).
import json,os,sys,time,urllib.request
P=json.load(open('/tmp/v13_prompt.json'))
keys=[os.environ[n] for n in ['GROQ_API_KEY','GROQ_API_KEY_NEW4','GROQ_API_KEY_NEW5'] if os.environ.get(n)]
msgs=["qué onda","tuve un día culero en la chamba","salí con unos amigos y me la pasé bien","oye eres bien linda sabías","no sé qué cenar, me da flojera todo"]
ki=0
def ask(sys,hist):
    global ki
    for t in range(6):
        k=keys[ki%len(keys)]; ki+=1
        body={"model":"openai/gpt-oss-120b","messages":[{"role":"system","content":sys}]+hist,"temperature":1.0,"top_p":0.95,"max_completion_tokens":1150,"reasoning_effort":"low"}
        r=urllib.request.Request("https://api.groq.com/openai/v1/chat/completions",json.dumps(body).encode(),{"Authorization":"Bearer "+k,"Content-Type":"application/json","User-Agent":"KiraAI/1.3 (Android)"})
        try: return json.load(urllib.request.urlopen(r,timeout=40))["choices"][0]["message"]["content"].strip()
        except Exception as e: time.sleep(3)
    return "(error)"
for m in ["traviesa","tierna","sarcastica","misteriosa","celosa","mandona"]:
    print("=== HUMOR (1.3):",m)
    sys=P['persona']+"\nTU HUMOR: "+P['moods'][m]
    hist=[]
    for u in msgs:
        hist.append({"role":"user","content":u}); a=ask(sys,hist); hist.append({"role":"assistant","content":a})
        print("user:",u); print("kira:",a.replace("\n"," ⏎ "))
