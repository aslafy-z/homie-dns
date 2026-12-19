// Draws the README pictures (hero, social preview, framed screenshots, diagrams) into docs/readme.
// Run from the repository root, after dev/brand.mjs and dev/screenshots.sh: it reads the mark and
// the icon from docs/brand and the raw screenshots from docs/screenshots.
// Needs rsvg-convert, ImageMagick 7 (magick) and Inter or Adwaita Sans; pngquant (or Python's
// Pillow built with libimagequant) and oxipng shrink the files when installed.
import {mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync} from 'node:fs'
import {execFileSync, spawnSync} from 'node:child_process'
import {tmpdir} from 'node:os'
import {join} from 'node:path'

const out = 'docs/readme'
const brand = 'docs/brand'
const shots = 'docs/screenshots'
const tmp = mkdtempSync(join(tmpdir(), 'readme-art-'))
mkdirSync(out, {recursive: true})

// The app's palette (ui/Theme.kt), which is also the artwork's (dev/brand.mjs).
const c = {
  bg: '#0E1116', surface: '#171C24', high: '#212833', text: '#E6EAF0', muted: '#A3ADBB',
  accent: '#64FBC6', ok: '#04D899', warn: '#FFC46B', white: '#E6EAF0', mint: '#64FBC6', lime: '#DFFF29',
}
const sans = "Inter, 'Adwaita Sans', 'DejaVu Sans', sans-serif"
const mono = "'Adwaita Mono', 'DejaVu Sans Mono', monospace"

const esc = s => s.replace(/&/g, '&amp;').replace(/</g, '&lt;')
function text(x, y, s, {size = 14, weight = 400, fill = c.text, anchor = 'start', family = sans, spacing = 0, opacity = 1} = {}) {
  return `<text x="${x}" y="${y}" font-family="${family}" font-size="${size}" font-weight="${weight}" fill="${fill}"` +
    ` text-anchor="${anchor}" letter-spacing="${spacing}" opacity="${opacity}">${esc(s)}</text>`
}
const svgData = name => 'data:image/svg+xml;base64,' + readFileSync(`${brand}/${name}.svg`).toString('base64')
const mark = (x, y, size) => `<image x="${x}" y="${y}" width="${size}" height="${size}" href="${svgData('mark')}"/>`
function icon(id, x, y, size) {
  const r = size * 0.235
  return `<clipPath id="${id}"><rect x="${x}" y="${y}" width="${size}" height="${size}" rx="${r}"/></clipPath>
<image clip-path="url(#${id})" x="${x}" y="${y}" width="${size}" height="${size}" href="${svgData('icon')}"/>
<rect x="${x + 0.5}" y="${y + 0.5}" width="${size - 1}" height="${size - 1}" rx="${r}" fill="none" stroke="${c.mint}" stroke-opacity=".28"/>`
}

const defs = `<defs>
<linearGradient id="card" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#131C24"/><stop offset="1" stop-color="#0B0F14"/></linearGradient>
<linearGradient id="teal" x1="0" y1="0" x2="0.7" y2="1"><stop offset="0" stop-color="#0C3F3C"/><stop offset=".5" stop-color="#062524"/><stop offset="1" stop-color="#041518"/></linearGradient>
<radialGradient id="glow"><stop offset="0" stop-color="${c.accent}" stop-opacity=".30"/><stop offset=".6" stop-color="${c.accent}" stop-opacity=".07"/><stop offset="1" stop-color="${c.accent}" stop-opacity="0"/></radialGradient>
<radialGradient id="halo"><stop offset="0" stop-color="${c.mint}" stop-opacity=".22"/><stop offset="1" stop-color="${c.mint}" stop-opacity="0"/></radialGradient>
<linearGradient id="bezel" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#4A5563"/><stop offset="1" stop-color="#1A2028"/></linearGradient>
<linearGradient id="neck" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#0C0F14"/><stop offset="1" stop-color="#232A34"/></linearGradient>
<linearGradient id="glare" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#FFFFFF" stop-opacity=".05"/><stop offset=".4" stop-color="#FFFFFF" stop-opacity="0"/></linearGradient>
<marker id="tip" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="7" markerHeight="7" orient="auto"><path d="M1 1L9 5L1 9" fill="none" stroke="${c.accent}" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/></marker>
<marker id="tipMuted" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="7" markerHeight="7" orient="auto"><path d="M1 1L9 5L1 9" fill="none" stroke="${c.muted}" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/></marker>
<marker id="tipWarn" viewBox="0 0 10 10" refX="8" refY="5" markerWidth="7" markerHeight="7" orient="auto"><path d="M1 1L9 5L1 9" fill="none" stroke="${c.warn}" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/></marker>
</defs>`

/** A TV on its stand showing a screenshot; x, y and w place the screen itself. */
function tv(id, x, y, w, shot, scale) {
  const h = w * 9 / 16, b = w * 0.011, r = w * 0.013
  const size = `${Math.round(w * scale)}x${Math.round(h * scale)}!`
  const png = execFileSync('magick', [`${shots}/${shot}.png`, '-filter', 'Lanczos', '-resize', size, '-strip', 'PNG24:-'], {maxBuffer: 1 << 26})
  const foot = y + h + b + w * 0.034
  return `<ellipse cx="${x + w / 2}" cy="${y + h * 0.52}" rx="${w * 0.68}" ry="${h * 0.78}" fill="url(#glow)"/>
<rect x="${x + w * 0.445}" y="${y + h}" width="${w * 0.11}" height="${foot - y - h}" fill="url(#neck)"/>
<rect x="${x + w * 0.33}" y="${foot}" width="${w * 0.34}" height="${w * 0.009}" rx="${w * 0.0045}" fill="#2A323D"/>
<rect x="${x - b}" y="${y - b}" width="${w + 2 * b}" height="${h + 2 * b}" rx="${r}" fill="#05070A" stroke="url(#bezel)"/>
<clipPath id="${id}"><rect x="${x}" y="${y}" width="${w}" height="${h}" rx="${r * 0.3}"/></clipPath>
<image clip-path="url(#${id})" x="${x}" y="${y}" width="${w}" height="${h}" href="data:image/png;base64,${png.toString('base64')}"/>
<rect clip-path="url(#${id})" x="${x}" y="${y}" width="${w}" height="${h}" fill="url(#glare)"/>`
}

/** A dark rounded card that reads on GitHub's light and dark pages alike. */
function card(w, h, r = 22, fill = 'url(#card)') {
  return `<rect x=".5" y=".5" width="${w - 1}" height="${h - 1}" rx="${r}" fill="${fill}" stroke="${c.accent}" stroke-opacity=".16"/>`
}
function chip(x, y, label, {size = 13, fill = c.accent, pad = 12} = {}) {
  const w = Math.round(label.length * size * 0.53 + 2 * pad), h = size * 2.1
  return [w, `<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="${h / 2}" fill="${fill}" fill-opacity=".12" stroke="${fill}" stroke-opacity=".35"/>` +
    text(x + w / 2, y + h / 2 + size * 0.36, label, {size, weight: 500, fill, anchor: 'middle'})]
}
function chips(x, y, labels, options) {
  let s = ''
  for (const label of labels) {
    const [w, one] = chip(x, y, label, options)
    s += one
    x += w + 8
  }
  return s
}
function box(x, y, w, h, {stroke = c.accent, opacity = 0.4, fill = c.surface, dash = ''} = {}) {
  return `<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="12" fill="${fill}" stroke="${stroke}" stroke-opacity="${opacity}"${dash && ` stroke-dasharray="${dash}"`}/>`
}
function arrow(d, {stroke = c.accent, tip = 'tip', dash = '', width = 2} = {}) {
  return `<path d="${d}" fill="none" stroke="${stroke}" stroke-width="${width}" stroke-linecap="round" stroke-linejoin="round" marker-end="url(#${tip})"${dash && ` stroke-dasharray="${dash}"`}/>`
}

const pillow = `import sys
from PIL import Image
image = Image.open(sys.argv[1]).convert('RGBA')
image.quantize(256, method=Image.Quantize.LIBIMAGEQUANT).save(sys.argv[1], optimize=True)`

/** Faint rings behind the TV, fading out toward the text on their left; the caller clips them. */
function rings(cx, cy, r) {
  return `<linearGradient id="ring" gradientUnits="userSpaceOnUse" x1="${cx - r * 2.4}" y1="0" x2="${cx}" y2="0">` +
    `<stop offset=".3" stop-color="${c.mint}" stop-opacity="0"/><stop offset="1" stop-color="${c.mint}"/></linearGradient>` +
    [1, 1.45, 1.9, 2.35].map((k, i) =>
      `<circle cx="${cx}" cy="${cy}" r="${r * k}" fill="none" stroke="url(#ring)" stroke-opacity="${0.16 - i * 0.03}"/>`).join('')
}

function render(name, w, h, scale, body) {
  const svg = join(tmp, name + '.svg'), png = `${out}/${name}.png`
  writeFileSync(svg, `<svg xmlns="http://www.w3.org/2000/svg" width="${w}" height="${h}" viewBox="0 0 ${w} ${h}">\n${defs}\n${body}\n</svg>\n`)
  execFileSync('rsvg-convert', ['-z', String(scale), svg, '-o', png])
  execFileSync('magick', [png, '-strip', '-define', 'png:compression-level=9', png])
  // A 256-color palette cuts each file to about a third and the look survives it: pngquant, or
  // the same library through Pillow. Then the best lossless packing at hand.
  if (spawnSync('pngquant', ['--force', '--skip-if-larger', '--speed', '1', '--strip', '--output', png, png]).error) {
    spawnSync('python3', ['-c', pillow, png])
  }
  spawnSync('oxipng', ['-o', '4', '--strip', 'safe', '-q', png])
}

const tagline = ['Pick the DNS server your Android TV uses,', 'from the sofa, with the remote.']
const facts = ['Android TV and phones', 'DNS-only VPN', 'DoT and DoH', 'About 7 MB']

function wordmark(x, y, size) {
  return `<text x="${x}" y="${y}" font-family="${sans}" font-size="${size}" font-weight="700" letter-spacing="${-size * 0.052}">` +
    `<tspan fill="${c.white}">Homie</tspan><tspan fill="${c.mint}" dx="${size * 0.046}">DNS</tspan></text>`
}

// Hero: 1000 x 400 on the page, drawn at twice that.
render('hero', 1000, 400, 2, `${card(1000, 400, 28, 'url(#teal)')}
<clipPath id="heroClip"><rect width="1000" height="400" rx="28"/></clipPath>
<g clip-path="url(#heroClip)">
<ellipse cx="60" cy="30" rx="420" ry="260" fill="url(#halo)"/>
${rings(758, 190, 150)}
</g>
${icon('heroIcon', 56, 62, 76)}
${wordmark(150, 116, 46)}
${text(56, 196, tagline[0], {size: 23, weight: 600, fill: c.white})}
${text(56, 228, tagline[1], {size: 23, weight: 600, fill: c.white})}
${text(56, 272, 'Arrows, OK and Back are all it needs.', {size: 16, fill: '#B9D8D2'})}
${chips(56, 304, facts, {fill: c.mint})}
${tv('heroTv', 566, 82, 384, 'home', 2)}`)

// Social preview: GitHub asks for 1280 x 640 and may crop the edges.
render('social-preview', 1280, 640, 1, `<rect width="1280" height="640" fill="url(#teal)"/>
<ellipse cx="80" cy="40" rx="560" ry="360" fill="url(#halo)"/>
${rings(965, 326, 190)}
${icon('socialIcon', 80, 136, 104)}
${wordmark(208, 210, 64)}
${text(80, 320, tagline[0], {size: 29, weight: 600, fill: c.white})}
${text(80, 361, tagline[1], {size: 29, weight: 600, fill: c.white})}
${text(80, 418, 'Arrows, OK and Back are all it needs.', {size: 21, fill: '#B9D8D2'})}
${chips(80, 464, facts.slice(0, 3), {size: 17, fill: c.mint, pad: 16})}
${tv('socialTv', 730, 186, 470, 'home', 1)}`)

// One card per screen: the TV, then a caption the README repeats as text.
const screens = [
  ['home', 'Home', "On or off with one switch, and where the system's DNS goes"],
  ['picker', 'DNS server', "The router's, a public resolver or your own"],
  ['protocol', 'Protocol', 'Standard DNS, DNS-over-TLS or DNS-over-HTTPS'],
  ['ip', 'Your own address', "Typed with the arrows or the remote's digit keys"],
  ['recent', 'Recent queries', 'The last 100, in memory only, with every answer record'],
  ['advanced', 'Advanced', 'A DNS per network, and what the network offers'],
]
for (const [shot, title, caption] of screens) {
  render('screen-' + shot, 640, 440, 2, `${card(640, 440)}
${tv('tv', 50, 34, 540, shot, 2)}
${text(320, 398, title, {size: 17, weight: 600, anchor: 'middle'})}
${text(320, 420, caption, {size: 13, fill: c.muted, anchor: 'middle'})}`)
}

// Why: what Android does with the DNS servers a network offers, without and with HomieDNS.
function why(x, title, color, on) {
  const side = on ? c.muted : c.warn
  return `${chips(x + 28, 26, [title], {fill: color})}
${box(x + 28, 122, 112, 76, {stroke: c.muted, opacity: 0.45})}
${text(x + 84, 156, 'Your TV', {size: 15, weight: 600, anchor: 'middle'})}
${text(x + 84, 176, 'every lookup', {size: 12, fill: c.muted, anchor: 'middle'})}
${box(x + 232, 84, 236, 64, {stroke: c.ok, opacity: 0.6})}
${text(x + 250, 111, 'IPv4 DNS server, from DHCP', {size: 13.5, weight: 600})}
${text(x + 250, 131, 'your Pi-hole or home lab resolver', {size: 12, fill: c.muted})}
<g opacity="${on ? 0.45 : 1}">${box(x + 232, 174, 236, 64, {stroke: side, opacity: 0.6, dash: on ? '5 5' : ''})}
${text(x + 250, 201, 'IPv6 DNS servers', {size: 13.5, weight: 600})}
${text(x + 250, 221, 'from router advertisements', {size: 12, fill: c.muted})}</g>
${arrow(`M${x + 146} 148C${x + 190} 148 ${x + 186} 116 ${x + 224} 116`, {stroke: c.ok, width: on ? 3 : 2})}
${on ? text(x + 350, 262, 'ignored', {size: 12, weight: 500, fill: c.muted, anchor: 'middle'})
    : arrow(`M${x + 146} 172C${x + 190} 172 ${x + 186} 206 ${x + 224} 206`, {stroke: c.warn, tip: 'tipWarn'})}
${text(x + 28, 290, on ? 'Every lookup reaches your resolver.' : 'Some lookups skip your resolver:', {size: 14, weight: 600, fill: on ? c.ok : c.warn})}
${text(x + 28, 311, on ? 'Local names work, filtering holds.' : 'local names fail, filtering leaks.', {size: 13, fill: c.muted})}`
}
render('why', 1000, 340, 2, `${card(1000, 340)}
<path d="M500 28V312" stroke="${c.accent}" stroke-opacity=".16"/>
${why(0, 'Without HomieDNS', c.warn, false)}
${why(500, 'With Router, IPv4 only', c.accent, true)}`)

// How it works: only DNS enters the tunnel.
render('how-it-works', 1000, 372, 2, `${card(1000, 372)}
<rect x="262" y="46" width="404" height="178" rx="16" fill="${c.accent}" fill-opacity=".05" stroke="${c.accent}" stroke-opacity=".5" stroke-dasharray="6 6"/>
${mark(278, 57, 22)}
${text(306, 73, 'HomieDNS, a VPN that carries DNS only', {size: 13, weight: 600, fill: c.accent})}
${box(36, 98, 160, 104, {stroke: c.muted, opacity: 0.45})}
${text(116, 144, 'Apps', {size: 16, weight: 600, anchor: 'middle'})}
${text(116, 166, 'on the TV or phone', {size: 12.5, fill: c.muted, anchor: 'middle'})}
${box(282, 98, 172, 104)}
${text(368, 128, 'Virtual DNS server', {size: 14.5, weight: 600, anchor: 'middle'})}
${text(368, 156, '10.111.222.1', {size: 12.5, fill: c.accent, anchor: 'middle', family: mono})}
${text(368, 176, 'fd00:c0c4:d25::1', {size: 12.5, fill: c.accent, anchor: 'middle', family: mono})}
${box(494, 98, 152, 104)}
${text(570, 136, 'Forwarder', {size: 14.5, weight: 600, anchor: 'middle'})}
${text(570, 158, 'in its own', {size: 12.5, fill: c.muted, anchor: 'middle'})}
${text(570, 175, 'small process', {size: 12.5, fill: c.muted, anchor: 'middle'})}
${box(752, 74, 212, 152, {stroke: c.ok, opacity: 0.6})}
${text(858, 104, 'The DNS server you chose', {size: 14.5, weight: 600, anchor: 'middle'})}
${text(858, 130, "Router's, public or your own", {size: 12.5, fill: c.muted, anchor: 'middle'})}
${chips(777, 148, ['Port 53', 'DoT', 'DoH'], {size: 12, fill: c.ok, pad: 11})}
${text(858, 206, 'answers return the same way', {size: 11.5, fill: c.muted, anchor: 'middle'})}
${arrow('M202 150H274')}
${text(238, 138, 'DNS', {size: 12, weight: 600, fill: c.accent, anchor: 'middle'})}
${arrow('M460 150H486')}
${arrow('M652 150H744')}
${text(698, 124, 'Wi-Fi or', {size: 11.5, fill: c.muted, anchor: 'middle'})}
${text(698, 139, 'Ethernet', {size: 11.5, fill: c.muted, anchor: 'middle'})}
${box(752, 272, 212, 60, {stroke: c.muted, opacity: 0.45})}
${text(858, 300, 'Everything else', {size: 14.5, weight: 600, anchor: 'middle'})}
${text(858, 319, 'straight to the network', {size: 12, fill: c.muted, anchor: 'middle'})}
${arrow('M116 208V290Q116 302 128 302H744', {stroke: c.muted, tip: 'tipMuted', dash: '2 7'})}
${text(440, 290, 'The rest of the traffic never enters the tunnel', {size: 13, fill: c.muted, anchor: 'middle'})}`)

// Memory: the two processes, and the one that stays.
render('memory', 1000, 212, 2, `${card(1000, 212)}
<g opacity=".7">${box(40, 40, 400, 132, {stroke: c.muted, opacity: 0.6, dash: '5 5', fill: 'none'})}
${text(64, 76, 'The screen', {size: 17, weight: 600})}
${text(64, 102, 'Its own process, with all the UI code.', {size: 13.5, fill: c.muted})}
${text(64, 123, 'It exits as soon as you leave it.', {size: 13.5, fill: c.muted})}
${chips(64, 136, ['gone when you leave'], {size: 12, fill: c.muted, pad: 11})}</g>
${box(480, 40, 480, 132, {stroke: c.accent, opacity: 0.6})}
${text(504, 76, 'The VPN', {size: 17, weight: 600})}
${text(504, 102, 'A small process of its own:', {size: 13.5, fill: c.muted})}
${text(504, 123, 'a DNS forwarder, no UI code in use.', {size: 13.5, fill: c.muted})}
${chips(504, 136, ['the only one that stays'], {size: 12, pad: 11})}
${text(936, 104, 'about', {size: 14, fill: c.muted, anchor: 'end'})}
${text(936, 150, '7 MB', {size: 44, weight: 700, fill: c.mint, anchor: 'end', spacing: -1})}`)

rmSync(tmp, {recursive: true})
