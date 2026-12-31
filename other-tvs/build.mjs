// Makes Sahn for LG (sahn-lg.ipk), Samsung (sahn-samsung.wgt) and Fire TVs that run Vega OS (sahn-vega.vpkg)
// from the same index.html the Android app shows.
//   cd other-tvs && npm install && npm run build
// The Vega one also needs Amazon's free Vega SDK, and is left out without it. "debug" after build.mjs makes one Chrome can look into.
// Nothing private goes in: settings.json is not read. The Samsung file is unsigned; the tool that installs it signs it.
import { readFileSync, writeFileSync, mkdirSync, rmSync, readdirSync, renameSync, copyFileSync, existsSync, cpSync } from 'node:fs'
import { execFileSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'
import { gunzipSync, gzipSync, zstdDecompressSync } from 'node:zlib'
import { transformSync } from 'esbuild'

const here = fileURLToPath(new URL('.', import.meta.url)), root = here + '../', out = here + 'build/'
const read = f => readFileSync(f, 'utf8')
const version = /versionName="([\d.]+)"/.exec(read(root + 'tv-app/AndroidManifest.xml'))[1].split('.').concat('0', '0').slice(0, 3).join('.')
const TARGET = 'chrome85' // Samsung's 2022 TVs. LG's 2022 TVs have 87
const swap = (t, a, b) => { if (t.split(a).length != 2) throw Error('Expected once: ' + String(a).slice(0, 80)); return t.split(a).join(b) }

// ---- Older CSS ----
const split = s => { let d = 0, l = ['']; for (const c of s) { if (c == '(' || c == '[') d++; if (c == ')' || c == ']') d--; if (c == ',' && !d) l.push(''); else l[l.length - 1] += c } return l.map(x => x.trim()) }
const weigh = s => { const n = re => (s.match(re) || []).length, b = s.replace(/\[[^\]]*\]/g, '.x').replace(/:not\(/g, '('); s = b; return [n(/#[\w-]/g), n(/\.[\w-]|(?<!:):[\w-]/g), n(/(^|[\s>+~(])[a-z]/g)] }
// a:is(b,c) becomes ab,ac, each made to count as much as the strongest of them, as :is() does
function spread(sel) {
  const at = sel.indexOf(':is('); if (at < 0) return [sel]
  let d = 0, end = at + 3; for (; end < sel.length; end++) { if (sel[end] == '(') d++; if (sel[end] == ')' && !--d) break }
  const parts = split(sel.slice(at + 4, end)), w = parts.map(weigh), top = w.reduce((a, b) => (a[0] - b[0] || a[1] - b[1] || a[2] - b[2]) >= 0 ? a : b)
  return parts.flatMap((p, i) => {
    let pad = ''
    if (w[i][0] < top[0]) pad = ':not(#_)'.repeat(top[0] - w[i][0])
    else if (w[i][1] < top[1]) pad = ':not(._)'.repeat(top[1] - w[i][1])
    else if (w[i][2] < top[2]) pad = ':not(_)'.repeat(top[2] - w[i][2])
    const before = sel.slice(0, at), after = sel.slice(end + 1)
    if (/^[a-z]/.test(p) && /[\w\])-]$/.test(before)) throw Error('Cannot join ' + sel)
    return spread(before + p + pad + after)
  })
}
const olderCss = css => transformSync(css, { loader: 'css', target: TARGET, charset: 'utf8' }).code
  .replace(/([^{};]*:is\([^{};]*)\{/g, (_, s) => split(s).flatMap(spread).join(',') + '{') + `
@supports not (aspect-ratio:1){.ly .po{width:12.67rem}.ly .po.sm{width:10.33rem}.gx #card .po,.gx .pk .po{width:9.33rem}.fpo{width:14.67rem}.pv u{height:0;padding-top:62.5%}[data-home=lock] #card .po{width:auto}}
`
const olderJs = js => transformSync(js, { loader: 'js', target: TARGET, charset: 'utf8' }).code

function page(kind) {
  let t = read(root + 'index.html').replaceAll(':focus-visible', ':focus')
  t = swap(t, "CSS.supports('inset','0')", "CSS.supports('content-visibility','auto')")
  t = swap(t, 'This TV needs an update before it can show Sahn', 'This TV is too old to show Sahn')
  t = swap(t, "In the TV\\'s settings, install any system update. Then update Android System WebView in its app store.", 'It needs a TV from 2022 or newer.')
  t = t.replace(/<style>([\s\S]*?)<\/style>/, (_, c) => '<style>\n' + olderCss(c) + '</style>')
  let n = 0
  t = t.replace(/<script>([\s\S]*?)<\/script>/g, (_, c) => (n++ ? '<script>\n' + olderJs(c) : '<script>' + c) + '</script>')
  if (n != 2) throw Error('Expected two scripts')
  const bridge = '<script>\n' + `var BOX_KIND='${kind}',BOX_VERSION='${version.replace(/\.0$/, '')}';\n` + read(here + 'bridge.js') + '</script>\n'
  t = t.replace('<script>', () => (kind == 'samsung' ? '<script src="$WEBAPIS/webapis/webapis.js"></script>\n' : '') + bridge + '<script>')
  if (/:is\(|:focus-visible/.test(t)) throw Error('Something newer than ' + TARGET + ' is left')
  return t
}
const icon = (size, to) => execFileSync('sips', ['-z', size, size, root + 'site/img/icon-512.png', '--out', to], { stdio: 'ignore' })

// LG's packager writes the name of whoever built it next to every file. This takes it out
function nameless(ipk) {
  const parts = [ipk.subarray(0, 8)]
  for (let p = 8; p < ipk.length;) {
    const head = Buffer.from(ipk.subarray(p, p + 60)), size = +head.toString('latin1', 48, 58)
    let body = ipk.subarray(p + 60, p + 60 + size); p += 60 + size + size % 2
    if (head.toString('latin1', 0, 16).includes('.tar.gz')) {
      const tar = gunzipSync(body)
      for (let i = 0; i + 512 <= tar.length && tar[i];) {
        const h = tar.subarray(i, i + 512)
        h.fill(0, 265, 329); h.fill(32, 148, 156)
        h.write(h.reduce((a, b) => a + b, 0).toString(8).padStart(6, '0') + '\0 ', 148, 'latin1')
        i += 512 + Math.ceil((parseInt(h.toString('latin1', 124, 136), 8) || 0) / 512) * 512
      }
      body = gzipSync(tar, { level: 9 })
    }
    head.write(String(body.length).padEnd(10), 48, 'latin1')
    parts.push(head, body); if (body.length % 2) parts.push(Buffer.from('\n'))
  }
  return Buffer.concat(parts)
}

rmSync(out, { recursive: true, force: true })
for (const k of ['lg', 'samsung', 'vega']) { mkdirSync(out + k, { recursive: true }); writeFileSync(out + k + '/index.html', page(k)) }
writeFileSync(out + 'lg/appinfo.json', swap(read(here + 'lg/appinfo.json'), 'VERSION', version))
icon(80, out + 'lg/icon80.png'); icon(130, out + 'lg/icon130.png')
execFileSync(here + 'node_modules/.bin/ares-package', ['--no-minify', out + 'lg', '-o', out], { stdio: 'inherit' })
renameSync(out + readdirSync(out).find(f => f.endsWith('.ipk')), out + 'sahn-lg.ipk')
writeFileSync(out + 'sahn-lg.ipk', nameless(readFileSync(out + 'sahn-lg.ipk')))
writeFileSync(out + 'samsung/config.xml', swap(read(here + 'samsung/config.xml'), 'VERSION', version))
copyFileSync(root + 'site/img/icon-512.png', out + 'samsung/icon.png')
execFileSync('zip', ['-qrX', out + 'sahn-samsung.wgt', '.'], { cwd: out + 'samsung' })

// Built in /tmp, because Amazon's tools write the folder's full name, and so yours, into the app. Its Amazon parts are downloaded once, into vega/node_modules
const sdk = process.env.HOME + '/vega/env', v = here + 'vega/', w = '/private/tmp/sahn-vega/', kindOf = process.argv[2] == 'debug' ? 'debug' : 'release'
if (existsSync(sdk)) {
  if (!existsSync(v + 'node_modules')) execFileSync('npm', ['ci'], { cwd: v, stdio: 'inherit' })
  rmSync(w, { recursive: true, force: true }); mkdirSync(w + 'assets/image', { recursive: true })
  copyFileSync(out + 'vega/index.html', w + 'assets/index.html')
  copyFileSync(root + 'site/img/icon-512.png', w + 'assets/image/icon.png')
  for (const f of readdirSync(v)) if (f != 'node_modules') cpSync(v + f, w + f, { recursive: true })
  cpSync(v + 'node_modules', w + 'node_modules', { recursive: true, verbatimSymlinks: true, mode: 2 })
  writeFileSync(w + 'manifest.toml', swap(read(v + 'manifest.toml'), 'VERSION', version))
  execFileSync('/bin/sh', ['-c', '. "$HOME/vega/env" && npm run ' + (kindOf == 'debug' ? 'debug' : 'build')], { cwd: w, stdio: 'inherit' })
  for (const cpu of ['armv7', 'aarch64']) { // armv7 is for real Fire TVs, aarch64 for the virtual one on a Mac
    const made = readFileSync(w + `build/${cpu}-${kindOf}/sahn_${cpu}.vpkg`)
    if (kindOf == 'release' && zstdDecompressSync(made).includes(process.env.HOME)) throw Error('Your folder name got into the Vega file')
    writeFileSync(out + (cpu == 'armv7' ? 'sahn-vega.vpkg' : 'vega/sahn-virtual.vpkg'), made)
  }
  rmSync(w, { recursive: true, force: true })
}
console.log('Sahn ' + version + ' is in other-tvs/build')
