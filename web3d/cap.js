// node cap.js <outdir> <frames> "<seg:accion[:arg];...>" [w h]
const puppeteer = require('puppeteer-core'); const fs = require('fs');
(async () => {
  const [out, nf, script, w, h] = [process.argv[2], +process.argv[3], process.argv[4] || '', +(process.argv[5] || 540), +(process.argv[6] || 1140)];
  fs.mkdirSync(out, { recursive: true });
  const b = await puppeteer.launch({ executablePath: '/usr/bin/google-chrome', headless: 'new', args: ['--no-sandbox', '--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
  const p = await b.newPage(); await p.setViewport({ width: w, height: h, deviceScaleFactor: 1 });
  p.on('console', (m) => console.log('PAGE', m.text())); p.on('pageerror', (e) => console.log('ERR', e.message));
  await p.evaluateOnNewDocument(() => { window.__capture = true; });
  await p.goto('http://127.0.0.1:8797/index.html');
  await p.waitForFunction('window.kira && window.kira.isReady()', { timeout: 40000 });
  await p.evaluate(() => { kira.seed(42); kira.setQuality(1); });
  const ev = script ? script.split(';').map((s) => s.split(':')) : []; const used = new Set();
  for (let i = 0; i < nf; i++) {
    const t = i / 30;
    for (let k = 0; k < ev.length; k++) { if (used.has(k) || +ev[k][0] > t) continue; used.add(k); const [_, a, x, y] = ev[k];
      await p.evaluate((a, x, y) => { if (a === 'mood') kira.setMood(x); else if (a === 'talk_on') kira.setTalk(true); else if (a === 'talk_off') kira.setTalk(false); else if (a === 'tap') kira.tap(+x, +y); else kira.gesture(a, x ? +x : undefined); }, a, x, y); }
    await p.evaluate(() => kira.step(1 / 30));
    const data = await p.evaluate(() => document.getElementById('c').toDataURL('image/jpeg', 0.9));
    fs.writeFileSync(`${out}/f${String(i).padStart(4, '0')}.jpg`, Buffer.from(data.split(',')[1], 'base64'));
  }
  await b.close();
})();
