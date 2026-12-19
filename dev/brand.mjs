// Run from the repository root. Coordinates use the adaptive icon's 108 dp canvas.
import {mkdirSync, writeFileSync} from 'node:fs'
import {dirname} from 'node:path'
import {execFileSync} from 'node:child_process'

const res = 'app/src/main/res'
const brand = 'docs/brand'
function write(path, data) {
  mkdirSync(dirname(path), {recursive: true})
  writeFileSync(path, data + '\n')
}
// docs/icon.png shows the central 68 units of the canvas. A launcher shows the central 72 dp of
// the adaptive layers, so they are zoomed around the centre to frame the mark like the PNG.
// The zoomed mark reaches 32.9 dp from the centre, inside the 33 dp safe zone radius.
const tile = 68
const zoom = +(72 / tile).toFixed(5)
const background = [['M0 0H108V108H0Z', [20,15,86,94], ['#08635B','#003934','#001F20']]]
// Back fold, left ribbon, return, terminal bead.
const mark = [
  ['M51 36L57 32L76 48Q78 49.5 78 53V70Q78 78 70 78H38Q30 78 30 70L38 64V68Q38 70 41 70H67Q70 70 70 67V55Q70 53.5 68 52L53 38Z',
    [60,40,67,78], ['#036849','#54F5BB','#04D899','#008F6C']],
  ['M30 70V52Q30 49 33 47L51 32Q54 29.5 57 32L76 48Q69 42 63 45L57 40Q54 37.5 51 40L40 49Q38 50.5 38 53V69Q38 78 46 78H38Q30 78 30 70Z',
    [45,31,43,78], ['#EEFFFA','#81FFDC','#27F5BC','#00AF7E','#005E4A']],
  ['M44 78Q38 78 38 70H41V61Q41 54 48 54H60V62H51Q49 62 49 64V68Q49 70 52 70H67Q75 70 78 65V70Q78 78 70 78Z',
    [49,54,54,78], ['#6AFFCF','#02E5A1','#00B37F']],
  ['M63 58A5 5 0 1 1 53 58A5 5 0 1 1 63 58Z', [56,55,60,62], ['#FAFF89','#DFFF29','#B5F000']]
]
const mono = [['M34 73V51L54 34L74 51V68.5Q74 74 68.5 74H46V58H58', null, [], 7],
              ['M63 58A5 5 0 1 1 53 58A5 5 0 1 1 63 58Z', null, ['#FFFFFF']]]
function vector(name, paths, size=108, viewport=108) {
  const group = viewport===108
    ? '  <group android:pivotX="54" android:pivotY="54" android:scaleX="'+zoom+'" android:scaleY="'+zoom+'">'
    : '  <group android:translateX="-25" android:translateY="-25">'
  const body = paths.map(([d,xy,colors,w]) => {
    const path = '  <path android:pathData="'+d+'"'
    if(w) return path+' android:strokeColor="#FFFFFF" android:strokeWidth="'+w+'" android:strokeLineCap="round" android:strokeLineJoin="round"/>'
    if(!xy) return path+' android:fillColor="'+colors[0]+'"/>'
    const [x,y,u,v]=xy
    const stops = colors.map((c,i)=>'        <item android:offset="'+(i/(colors.length-1))+'" android:color="'+c+'"/>')
    return [path+'>','    <aapt:attr name="android:fillColor">',
      '      <gradient android:type="linear" android:startX="'+x+'" android:startY="'+y+'" android:endX="'+u+'" android:endY="'+v+'">',
      ...stops,'      </gradient>','    </aapt:attr>','  </path>'].join('\n')
  })
  write(res+'/drawable/'+name+'.xml', [
    '<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"',
    '  android:width="'+size+'dp" android:height="'+size+'dp"',
    '  android:viewportWidth="'+viewport+'" android:viewportHeight="'+viewport+'">',
    group, ...body, '  </group>',
    '</vector>'].join('\n'))
}
vector('ic_launcher_background',background)
vector('ic_launcher_foreground',mark)
vector('ic_launcher_monochrome',mono)
vector('ic_notification',mono,24,58)
write(res+'/mipmap-anydpi-v33/ic_launcher.xml',`<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
  <background android:drawable="@drawable/ic_launcher_background"/>
  <foreground android:drawable="@drawable/ic_launcher_foreground"/>
  <monochrome android:drawable="@drawable/ic_launcher_monochrome"/>
</adaptive-icon>`)
function paths(list, prefix) {
  return list.map(([d,xy,colors,w],i)=>{
    if(w) return '<path d="'+d+'" fill="none" stroke="white" stroke-width="'+w+'" stroke-linecap="round" stroke-linejoin="round"/>'
    if(!xy) return '<path d="'+d+'" fill="'+colors[0]+'"/>'
    const [x,y,u,v]=xy
    const id=prefix+i
    return `<linearGradient id="${id}" gradientUnits="userSpaceOnUse" x1="${x}" y1="${y}" x2="${u}" y2="${v}">`+
      colors.map((c,j)=>`<stop offset="${j/(colors.length-1)}" stop-color="${c}"/>`).join('')+
      `</linearGradient><path d="${d}" fill="url(#${id})"/>`
  }).join('\n')
}
function svg(name,box,content) {
  write(brand+'/'+name+'.svg','<svg xmlns="http://www.w3.org/2000/svg" viewBox="'+box+'">\n'+content+'\n</svg>')
}
const glyph=paths(mark,'m')
svg('mark','28 28 52 52',glyph)
svg('icon',[54-tile/2,54-tile/2,tile,tile].join(' '),paths(background,'bg')+glyph)
svg('tv','0 0 320 180',`<g transform="scale(3 1.7)">${paths(background,'bg')}</g>
<g transform="translate(-33 -18) scale(2)">${glyph}</g>
<text x="144" y="91" fill="#F2FFFC" font-family="Inter" font-weight="700" font-size="46" letter-spacing="-2">Homie</text>
<text x="147" y="131" fill="#64FBC6" font-family="Inter" font-weight="700" font-size="32" letter-spacing="4">DNS</text>`)
function png(name,width,file) {
  mkdirSync(dirname(file),{recursive:true})
  execFileSync('inkscape',[brand+'/'+name+'.svg','-w',String(width),'--export-filename='+file])
  execFileSync('convert',[file,'-strip','-depth','8','PNG24:'+file])
}
png('icon',512,'docs/icon.png')
png('tv',320,res+'/drawable-xhdpi/banner.png')
png('tv',1280,brand+'/tv-banner.png')
svg('feature','0 0 1024 500',`<g transform="scale(10 5)">${paths(background,'bg')}</g>
<g transform="translate(-10 -20) scale(5)">${glyph}</g>
<text x="425" y="249" fill="#F2FFFC" font-family="Inter" font-weight="700" font-size="136" letter-spacing="-6">Homie</text>
<text x="432" y="367" fill="#64FBC6" font-family="Inter" font-weight="700" font-size="94" letter-spacing="12">DNS</text>`)
png('feature',1024,brand+'/feature.png')
const zoomed = content => `<g transform="translate(54 54) scale(${zoom}) translate(-54 -54)">${content}</g>`
svg('preview','0 0 360 112',`<rect width="360" height="112" fill="#16232B"/>
<clipPath id="round"><circle cx="54" cy="54" r="36"/></clipPath>
<clipPath id="square"><rect x="18" y="18" width="72" height="72" rx="17"/></clipPath>
<g transform="translate(0 2)" clip-path="url(#round)">${zoomed(paths(background,'r')+glyph)}</g>
<g transform="translate(84 2)" clip-path="url(#square)">${zoomed(paths(background,'s')+paths(mark,'q'))}</g>
<g transform="translate(168 2)"><circle cx="54" cy="54" r="36" fill="#236759"/>${zoomed(paths(mono,'a'))}</g>
<g transform="translate(265 20) scale(.666667)" clip-path="url(#round)">${zoomed(paths(background,'t')+paths(mark,'u'))}</g>
<g transform="translate(321 34) scale(.41)">${paths(mono,'b')}</g>`)
png('preview',360,brand+'/preview.png')
