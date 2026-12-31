// Presses the remote on all three builds in Chrome, with stand-ins for what the TV itself answers.
//   node test.mjs [folder for pictures]
// It can't tell how a real TV draws, or whether an app's name is still right.
import { spawn } from 'node:child_process'
import { mkdtempSync, writeFileSync, mkdirSync, rmSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { fileURLToPath } from 'node:url'
const here = fileURLToPath(new URL('.', import.meta.url)), pics = process.argv[2]
const chrome = process.env.CHROME || '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome'
const FAKE = {
  lg: `window.log=[];window.PalmSystem={platformBack(){log.push('left')}};window.PalmServiceBridge=function(){this.call=(u,j)=>{const o=JSON.parse(j);log.push(o.id+(o.params?' '+JSON.stringify(o.params):''));setTimeout(()=>this.onservicecallback(JSON.stringify(o.id=='hulu'?{returnValue:false,errorCode:-101}:o.id.includes('settings')?{returnValue:false,errorCode:-104}:{returnValue:true})),50)}};`,
  samsung: `window.log=[];window.keys=[];window.webapis={appcommon:{AppCommonScreenSaverState:{SCREEN_SAVER_OFF:0,SCREEN_SAVER_ON:1},setScreenSaver(s){log.push('saver '+s)}}};window.tizen={ApplicationControl:function(o,u,m,c,d){this.d=d},ApplicationControlData:function(k,v){this.k=k;this.v=v},tvinputdevice:{registerKey(k){keys.push(k)}},application:{getCurrentApplication:()=>({exit(){log.push('left')}}),getAppsInfo(f){setTimeout(f,200,window.LIST||[{id:'111299001912'},{id:'3201907018807'},{id:'3201601007625'},{id:'3201504001965'}])},launch(id,ok,no){log.push(id);setTimeout(()=>/3201601007625/.test(id)?no({name:'NotFoundError'}):ok(),50)},launchAppControl(c,id,ok,no){log.push(id+' '+c.d[0].v[0]);setTimeout(ok,50)}}};`,
  vega: `window.log=[];window.ReactNativeWebView={postMessage(j){const m=JSON.parse(j);log.push(m.do=='leave'?'left':m.do=='read'?'read':m.url);setTimeout(()=>TV.answer(m.id,m.do=='open'&&!/B00F4A1GN6/.test(m.url)?true:m.do=='station'?m.url.replace('stream','n05'):null),50)}};`
}
const wait = ms => new Promise(r => setTimeout(r, ms))
let bad = 0
const is = (name, got, want) => { const ok = typeof want == 'function' ? want(got) : JSON.stringify(got) == JSON.stringify(want); if (!ok) bad++; console.log(ok ? '  ok  ' : '  BAD ', name, ok ? '' : JSON.stringify(got)) }
let port = 9400 + process.pid % 400
for (const kind of ['lg', 'samsung', 'vega']) {
  console.log(kind)
  const dir = mkdtempSync(tmpdir() + '/sahn-'), p = spawn(chrome, ['--headless=new', '--remote-debugging-port=' + ++port, '--user-data-dir=' + dir, '--window-size=1920,1080', '--mute-audio', '--no-first-run', 'about:blank'], { stdio: 'ignore' })
  let tab; for (let i = 0; i < 50 && !tab; i++) { await wait(200); tab = await fetch(`http://127.0.0.1:${port}/json`).then(r => r.json()).then(l => l.find(x => x.type == 'page')).catch(() => 0) }
  const ws = new WebSocket(tab.webSocketDebuggerUrl), open = {}, errors = []; let n = 0
  await new Promise(r => ws.onopen = r)
  ws.onmessage = m => { m = JSON.parse(m.data); if (m.id) open[m.id](m.result || m.error); if (m.method == 'Runtime.exceptionThrown') errors.push(m.params.exceptionDetails.exception?.description?.slice(0, 200) || m.params.exceptionDetails.text) }
  const cmd = (method, params = {}) => new Promise(r => { open[++n] = r; ws.send(JSON.stringify({ id: n, method, params })) })
  const js = async e => { const r = await cmd('Runtime.evaluate', { expression: e, awaitPromise: true, returnByValue: true }); return r.exceptionDetails ? 'ERR ' + r.exceptionDetails.exception?.description?.slice(0, 200) : r.result?.value }
  const down = (k, key = '', repeat = false) => cmd('Input.dispatchKeyEvent', { type: 'keyDown', windowsVirtualKeyCode: k, key, autoRepeat: repeat }), up = (k, key = '') => cmd('Input.dispatchKeyEvent', { type: 'keyUp', windowsVirtualKeyCode: k, key })
  const press = async (k, key) => { await down(k, key); await up(k, key); await wait(700) }
  const shot = async name => { if (!pics) return; mkdirSync(pics, { recursive: true }); const r = await cmd('Page.captureScreenshot', { format: 'png' }); writeFileSync(`${pics}/${kind}-${name}.png`, Buffer.from(r.data, 'base64')) }
  const BACK = { lg: 461, samsung: 10009, vega: 27 }[kind], PLAY = { lg: 415, samsung: 10252, vega: 179 }[kind], focusApp = a => js(`show('home',0);document.querySelector('[data-app="'+APPS.findIndex(a=>a[0]=='${a}')+'"]').focus();calm();log.length=0`)
  await cmd('Runtime.enable'); await cmd('Page.enable'); await cmd('Page.addScriptToEvaluateOnNewDocument', { source: FAKE[kind] })
  await cmd('Emulation.setDeviceMetricsOverride', { width: 1920, height: 1080, deviceScaleFactor: 1, mobile: false })
  await cmd('Page.navigate', { url: 'file://' + here + 'build/' + kind + '/index.html' }); await wait(7000)
  is('asks for a city first', await js('view'), 'city'); await shot('city')
  is('with a letter selected', await js('document.activeElement.dataset.k'), 'A'); await press(39, 'ArrowRight'); is('the remote moves over the letters', await js('document.activeElement.dataset.k'), 'B')
  await js('document.activeElement.blur()'); for (let i = 0; i < 3; i++) await press(40, 'ArrowDown') // nothing selected, as after a restart
  is('and finds them from nothing', await js('!!document.activeElement.dataset.k'), true)
  for (const c of 'chicago') { await js(`[...document.querySelectorAll('.kb button')].find(b=>b.textContent.trim().toLowerCase()=='${c}').focus()`); await press(13, 'Enter') }
  const CITY = "[...pane().querySelectorAll('button')].find(b=>/Chicago/.test(b.textContent)&&/Illinois|United States/.test(b.textContent))"
  for (let i = 0; i < 20 && !await js('!!' + CITY); i++) await wait(500)
  await js(CITY + '.focus()'); await press(13, 'Enter'); is('then for a look', await js('view'), 'hello')
  await js(`[...pane().querySelectorAll('button')].find(b=>b.textContent.trim()=='Done').focus()`); await press(13, 'Enter'); await wait(4000)
  is('then opens Home', await js('view'), 'home'); await shot('home')
  is('no private settings', await js('fetch("settings.json").then(r=>r.json())'), {})
  await js('document.activeElement.blur();document.querySelector(".app").focus();calm()'); const a = await js('document.activeElement.dataset.app'); await press(39, 'ArrowRight')
  is('arrows move', await js('document.activeElement.dataset.app'), v => v != a)
  await focusApp('YouTube'); await press(13, 'Enter')
  is('YouTube opens', await js('log'), [{ lg: 'youtube.leanback.v4', samsung: '111299001912', vega: 'amzns://apps/android?asin=B07T771SPH' }[kind]]); await js('unzoom()')
  await js('log.length=0;TV.video("abcdefghijk")'); await wait(200); is('a video opens in YouTube', await js('log[0]'), v => /v=abcdefghijk/.test(v))
  await focusApp('Hulu'); await press(13, 'Enter'); await wait(500)
  is('a missing app says so', await js('$("toast").textContent'), kind == 'vega' ? "Hulu didn't open. Try it from the TV's own home" : "Hulu isn't on this TV")
  is(kind == 'lg' ? 'and leaves Home' : 'and stays on Home', await js('have.has(APPS.findIndex(a=>a[0]=="Hulu"))'), kind != 'lg')
  is('something is still selected', await js('document.activeElement.tagName'), 'BUTTON'); await shot('missing')
  await focusApp('Netflix'); await down(13, 'Enter'); await wait(300); await down(13, 'Enter', kind != 'vega'); await wait(600); await up(13, 'Enter'); await wait(400)
  is('holding Select gives app options', await js('view+" "+log.length'), 'app 0'); await shot('hold')
  await press(BACK); is('Back goes back', await js('view'), 'home')
  await js('log.length=0'); await press(BACK); is('Back on Home asks first', await js('$("toast").textContent+log.length'), 'Press Back again to leave Sahn0')
  await press(BACK); is('and leaves the second time', await js('log.includes("left")'), true)
  for (const v of ['quran', 'apps', 'prayer', 'weather', 'settings', 'update']) { await js(`show('${v}',0)`); await wait(900); is(v + ' opens', await js('view+" "+(pane().textContent.length>20)'), v + ' true'); await shot(v) }
  await js('show("home",0)'); await press(PLAY); is('Play starts the Quran', await js('!!want'), true); await wait(5500)
  if (kind == 'samsung') is('no screen saver over it', await js('log.at(-1)'), 'saver 0')
  if (kind == 'vega') is('a station that moves to http is followed over https', await js('au.src'), v => /^https:\/\/n05\.radiojar/.test(v))
  await press(kind == 'lg' ? 19 : PLAY); is('Pause stops it', await js('!!want'), false)
  await js('start()'); await js('Object.defineProperty(document,"hidden",{value:true,configurable:true});document.dispatchEvent(new Event("visibilitychange"))'); is('another app stops it', await js('!!want'), false)
  await js('Object.defineProperty(document,"hidden",{value:false,configurable:true});document.dispatchEvent(new Event("visibilitychange"))'); await wait(500); is('coming back selects something', await js('document.activeElement.tagName'), 'BUTTON')
  // As if the TV was switched off before localStorage reached the disk
  await wait(500); await js('localStorage.removeItem("place");Storage.prototype.setItem=()=>{};localStorage.saves=1'); await cmd('Page.reload'); await wait(4000)
  is('a lost city comes back', await js('place&&place.name'), v => /Chicago/.test(v))
  is('no script errors', errors, [])
  console.log('  lists from web pages:', JSON.stringify(await js(`Promise.all(['live.json','find.json?q=makkah','theaters.json'].map(u=>fetch(u).then(r=>u+' '+r.status)))`)))
  p.kill(); await wait(500); rmSync(dir, { recursive: true, force: true, maxRetries: 5 })
}
console.log(bad ? bad + ' wrong' : 'All fine'); process.exit(bad ? 1 : 0)
