// Draws the HomieDNS mark everywhere it appears: the Android vector drawables and adaptive icon
// in app/src/main/res, the SVG sources in docs/brand and their PNG exports.
// Run from the repository root. Needs rsvg-convert, ImageMagick 7 (magick) and Inter Bold, or
// Adwaita Sans when Inter is not installed.
import {mkdirSync, writeFileSync} from 'node:fs'
import {dirname} from 'node:path'
import {execFileSync} from 'node:child_process'

const res = 'app/src/main/res'
const brand = 'docs/brand'
function write(path, data) {
  mkdirSync(dirname(path), {recursive: true})
  writeFileSync(path, data + '\n')
}

// The mark on a 100 unit canvas: the open roof, the ribbon folded under it, the bead it ends on.
// Each paint is a linear gradient in the same units: start x, start y, end x, end y, then colors.
const mark = [
  ['M6 69 V45 Q6 40 11 36 L44 9 Q50 4 56 9 L92 38 Q95 41 95 45 V59 Q95 63 91 60 L54 30 Q50 27 46 30 L28 45 Q24 48 24 53 V66 Q24 77 37 78 L17 86 Q6 81 6 69Z',
    [6, 6, 74, 75], ['#D7FFF2', '#64FBC6', '#05C795']],
  ['M6 65 Q9 75 20 74 C35 73 37 55 56 55 H69 V74 H57 C46 74 44 93 23 93 Q6 93 6 75Z',
    [6, 65, 57, 90], ['#006451', '#00B68B', '#48F7B9']],
  ['M83 65 A12 12 0 1 1 59 65 A12 12 0 1 1 83 65Z',
    [59, 53, 75, 77], ['#F4FF9E', '#DFFF29', '#B8F315']],
]
// The tile behind the mark runs from its top left corner to 70 % of its width at the bottom.
const tile = ['#0C3F3C', '#062524', '#041518']
// A launcher shows the central 72 dp of the 108 dp adaptive layers. The mark takes 58 dp of
// them: its farthest point is 32.2 dp from the centre, inside the 33 dp safe zone radius.
const canvas = 108, shown = 72, size = 58
const inset = (canvas - size) / 2
const edge = (canvas - shown) / 2
const ink = '#E6EAF0', mint = '#64FBC6'
const sans = "Inter, 'Adwaita Sans', sans-serif"

// Android vector drawables.
function vector(dp, viewport, body) {
  return `<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="${dp}dp" android:height="${dp}dp"
    android:viewportWidth="${viewport}" android:viewportHeight="${viewport}">
${body}
</vector>`
}
function path(d, xy, colors, mono) {
  if (mono) return `    <path android:fillColor="#FFFFFFFF" android:pathData="${d}" />`
  const [a, b, c, e] = xy
  return `    <path android:pathData="${d}">
      <aapt:attr name="android:fillColor">
        <gradient android:type="linear" android:startX="${a}" android:startY="${b}" android:endX="${c}" android:endY="${e}">
${colors.map((z, i) => '          <item android:offset="' + i / (colors.length - 1) + '" android:color="' + z + '" />').join('\n')}
        </gradient>
      </aapt:attr>
    </path>`
}
function drawable(name, dp, {mono = false, adaptive = false} = {}) {
  let body = mark.map(([d, xy, colors]) => path(d, xy, colors, mono)).join('\n')
  if (adaptive) {
    body = `  <group android:scaleX="${size / 100}" android:scaleY="${size / 100}" android:translateX="${inset}" android:translateY="${inset}">\n${body}\n  </group>`
  }
  write(`${res}/drawable/${name}.xml`, vector(dp, adaptive ? canvas : 100, body))
}
drawable('ic_launcher_foreground', canvas, {adaptive: true})
drawable('ic_launcher_monochrome', canvas, {mono: true, adaptive: true})
// The notification icon is an alpha mask: the system supplies its color.
drawable('ic_notification', 24, {mono: true})
// The mark alone, for the app's own screens.
drawable('ic_homie_mark', 48)
write(`${res}/drawable/ic_launcher_background.xml`,
  vector(canvas, canvas, path(`M0 0H${canvas}V${canvas}H0Z`, [edge, edge, edge + 0.7 * shown, edge + shown], tile)))
for (const api of [26, 33]) {
  write(`${res}/mipmap-anydpi-v${api}/ic_launcher.xml`, `<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
  <background android:drawable="@drawable/ic_launcher_background" />
  <foreground android:drawable="@drawable/ic_launcher_foreground" />${api === 33 ? '\n  <monochrome android:drawable="@drawable/ic_launcher_monochrome" />' : ''}
</adaptive-icon>`)
}

// SVG sources. The same paths and paints; ids carry a prefix so several marks can share a file.
function glyph(prefix, x = 0, y = 0, width = 100) {
  const shapes = mark.map(([d, [a, b, c, e], colors], i) =>
    `<linearGradient id="${prefix}${i}" gradientUnits="userSpaceOnUse" x1="${a}" y1="${b}" x2="${c}" y2="${e}">` +
    colors.map((z, j) => `<stop offset="${j / (colors.length - 1)}" stop-color="${z}"/>`).join('') +
    `</linearGradient><path d="${d}" fill="url(#${prefix}${i})"/>`).join('\n')
  return `<g transform="translate(${x} ${y}) scale(${width / 100})">\n${shapes}\n</g>`
}
const defs = `<defs>
<linearGradient id="tile" x1="0" y1="0" x2="0.7" y2="1">${tile.map((z, i) => `<stop offset="${i / 2}" stop-color="${z}"/>`).join('')}</linearGradient>
<linearGradient id="sweep" x1="0" y1="1" x2="1" y2="0"><stop offset="0" stop-color="#032426"/><stop offset="0.5" stop-color="#08635B"/><stop offset="1" stop-color="#13CA9F"/></linearGradient>
<linearGradient id="route" x1="0" y1="1" x2="0.65" y2="0"><stop offset="0" stop-color="#007D68"/><stop offset="0.5" stop-color="#03D9A2"/><stop offset="1" stop-color="#8AFFDD"/></linearGradient>
<radialGradient id="fog"><stop stop-color="#08635B" stop-opacity=".68"/><stop offset="1" stop-color="#08635B" stop-opacity="0"/></radialGradient>
</defs>`
const halo = (x, y, rx, ry, opacity) => `<ellipse cx="${x}" cy="${y}" rx="${rx}" ry="${ry}" fill="url(#fog)" opacity="${opacity}"/>`
// The ribbon again, as a quiet wave along the bottom of the wide pictures.
const wave = 'M-80 784C178 1116 431 756 642 974Q739 1078 998 1138'
const flow = (x, y, scale, opacity) => `<g transform="translate(${x} ${y}) scale(${scale})" opacity="${opacity}">
<path d="${wave}L640 1220L-80 1220Z" fill="url(#sweep)" opacity=".2"/>
<path d="M-60 832C180 1124 392 738 658 1005Q799 1140 1110 1150L980 1230C418 1247 490 930 222 1002Q43 1068 -60 976Z" fill="url(#route)" opacity=".12"/>
<path d="${wave}" fill="none" stroke="${mint}" stroke-width="2" stroke-linecap="round" opacity=".2"/>
</g>`
const word = (x, y, px) =>
  `<text x="${x}" y="${y}" font-family="${sans}" font-weight="700" font-size="${px}" letter-spacing="${-0.052 * px}">` +
  `<tspan fill="${ink}">Homie</tspan><tspan fill="${mint}" dx="${0.046 * px}">DNS</tspan></text>`
function svg(name, w, h, content) {
  write(`${brand}/${name}.svg`, `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${w} ${h}">\n${content}\n</svg>`)
}
function png(name, width, file) {
  mkdirSync(dirname(file), {recursive: true})
  execFileSync('rsvg-convert', ['-w', String(width), `${brand}/${name}.svg`, '-o', file])
  execFileSync('magick', [file, '-strip', '-depth', '8', '-define', 'png:exclude-chunks=date,time', 'PNG24:' + file])
}

svg('mark', 100, 100, glyph('m'))
// The launcher icon as a square: the 72 dp a launcher shows, at 512 px.
const k = 512 / shown
svg('icon', 512, 512, `${defs}
<rect width="512" height="512" fill="url(#tile)"/>
${glyph('m', (inset - edge) * k, (inset - edge) * k, size * k)}`)
png('icon', 512, 'docs/icon.png')

// The Android TV launcher banner, 320 x 180 dp, with the app's name in it.
svg('tv', 1280, 720, `${defs}
<rect width="1280" height="720" fill="url(#tile)"/>
${halo(950, 510, 760, 583, 0.61)}
${flow(-25, 57, 0.655, 0.87)}
${glyph('m', 113, 193, 330)}
${word(488, 410, 136)}`)
png('tv', 320, `${res}/drawable-xhdpi/banner.png`)
png('tv', 1280, `${brand}/tv-banner.png`)

svg('feature', 1024, 500, `${defs}
<rect width="1024" height="500" fill="url(#tile)"/>
${halo(788, 260, 676, 500, 1)}
${flow(-40, -142, 0.664, 0.8)}
${glyph('m', 652, 84, 324)}
${word(70, 232, 95)}
<text x="75" y="307" font-family="${sans}" font-size="30" letter-spacing="-0.6" fill="${ink}">Choose the DNS server your TV uses.</text>`)
png('feature', 1024, `${brand}/feature.png`)
