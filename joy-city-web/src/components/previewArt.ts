import { photo, type PhotoKey } from '../data/city'

// Bundled vector covers keep the example feed useful if the photo host is unreachable.
const palettes: Record<PhotoKey, [string, string]> = {
  coffee: ['#f8dfb2', '#bd7951'],
  lake: ['#80bfc9', '#fff1ca'],
  grill: ['#50293b', '#c87244'],
  sky: ['#1a2a57', '#d28aa0'],
  eat: ['#244c49', '#7cb1a1'],
  forest: ['#e4eda0', '#519e75'],
  bread: ['#fff2c5', '#ecad60'],
  live: ['#342056', '#e46d88'],
}
const trees = (fill: string, y: number, step: number) =>
  Array.from({ length: 18 }, (_, i) => {
    const x = ((i * 67) % 370) - 25
    return (
      '<path transform="translate(' +
      x +
      ' ' +
      (y + ((i * 29) % step)) +
      ') scale(' +
      (0.65 + (i % 4) * 0.19) +
      ')" fill="' +
      fill +
      '" d="M0 0L-16 36H-9L-26 68H-17L-33 99H33L17 68H26L9 36H16Z"/>'
    )
  }).join('')
const flecks = Array.from(
  { length: 48 },
  (_, i) =>
    '<circle cx="' +
    ((i * 89) % 320) +
    '" cy="' +
    ((i * 137) % 209) +
    '" r="' +
    ((i % 3) * 0.6 + 0.7) +
    '" fill="#fff7c8" opacity=".78"/>',
).join('')
const cup =
  '<ellipse cx="155" cy="171" rx="105" ry="94" fill="#85402d" opacity=".25"/><circle cx="153" cy="154" r="100" fill="#fff4da"/><circle cx="152" cy="153" r="87" stroke="#edd2a9" fill="none" stroke-width="4"/><path d="M219 141q60 -15 44 21q-14 25 -49 13" fill="none" stroke="#fff" stroke-width="15"/><circle cx="153" cy="154" r="72" fill="#fff"/><circle cx="153" cy="154" r="65" fill="#844321"/><circle cx="153" cy="154" r="58" fill="#c37b44"/><path fill="#fff5da" d="M152 193Q88 150 121 125Q143 110 153 135Q183 98 194 135Q202 156 152 193Z"/><path d="M153 197Q145 162 155 137" fill="none" stroke="#c37b44" stroke-width="4"/>'
const bread =
  '<ellipse cx="7" cy="13" rx="113" ry="55" fill="#8e4b27" opacity=".26"/><ellipse rx="112" ry="56" fill="#b55d2d"/><ellipse cy="-6" rx="108" ry="53" fill="#dd873c"/><path fill="#ffe1a0" d="M-77 19Q-63 -29 -29 -38Q-41 -4 -77 19M-25 28Q-9 -18 28 -42Q15 4 -25 28M31 30Q49 -14 78 -28Q65 10 31 30"/>'
const scenes: Record<PhotoKey, string> = {
  coffee:
    '<path d="M-20 76L162 320H-20ZM232 0L322 165V0" fill="#844223" opacity=".26"/>' +
    cup +
    '<path d="M316 45Q222 106 249 1Q300 7 316 45M292 65Q221 42 217 92Q278 117 292 65M28 218Q99 236 60 311Q4 282 28 218" fill="#365e46"/>',
  lake: '<circle cx="204" cy="101" r="57" fill="#fff4c3"/><path d="M-39 173L74 51L179 160L243 93L360 194Z" fill="#5b949a"/><path d="M34 94L74 51L119 98L81 83L69 98L56 81Z" fill="#edf7e6"/><path d="M0 125L128 173L320 122V320H0" fill="#2e6969"/><path d="M0 180H320V320H0Z" fill="#5ca8b4"/><path stroke="#f4e8b9" stroke-width="5" stroke-linecap="round" d="M133 189h110M169 200h48M150 212h55M188 229h35M160 248h44"/><path d="M68 234h75l-15 13h-43Z" fill="#a44937"/><path d="M110 231v-47l29 47Z" fill="#fff4d3"/><path d="M0 320v-75q89 22 141 75" fill="#264649"/>',
  grill:
    '<circle cx="161" cy="165" r="139" fill="#f7e0bc"/><circle cx="161" cy="165" r="122" fill="#fff6db"/><g transform="rotate(-30 160 160)"><path fill="#673628" d="M54 197Q34 100 118 96Q253 56 255 153Q258 226 158 229Q71 258 54 197Z"/><path fill="#ac5331" d="M62 181Q52 101 135 103Q243 65 245 142Q249 212 149 214Q65 235 62 181Z"/><path d="M96 122l30 84M131 107l33 95M168 106l29 84M202 103l23 55" stroke="#69342a" stroke-width="10" stroke-linecap="round"/></g><circle cx="109" cy="79" r="24" fill="#e54b2c"/><circle cx="81" cy="105" r="22" fill="#fc7041"/><path d="M207 214Q200 280 269 234Q252 191 207 214M199 243Q175 281 234 276Q239 249 199 243" fill="#59904c"/>',
  sky:
    flecks +
    '<circle cx="201" cy="84" r="34" fill="#fff5d1"/><path d="M0 208L54 144L158 216L244 125L320 192V320H0Z" fill="#5b5c89"/><path d="M0 220L70 175L170 250L264 164L320 210V320H0Z" fill="#ffe3cf"/>' +
    trees('#1f3457', 213, 68),
  forest:
    '<circle cx="158" cy="125" r="85" fill="#fff4be"/>' +
    trees('#91b55e', 70, 65) +
    trees('#468569', 125, 50) +
    '<path d="M0 203Q170 236 320 178V320H0" fill="#7eaf6c"/><path d="M121 215Q207 216 161 236Q87 253 213 320H90Q31 258 130 232Q170 218 121 215Z" fill="#f4df98"/><path d="M18 0h19l18 293H23ZM267 0h29l-2 295h-39Z" fill="#214e45"/><g fill="#31684c"><circle cx="25" cy="8" r="90"/><circle cx="276" cy="1" r="87"/></g>',
  bread:
    '<path fill="#fdf1df" opacity=".8" d="M-60 112L105 -22L349 198L217 357Z"/><g transform="translate(121 112) rotate(-31)">' +
    bread +
    '</g><g transform="translate(200 207) rotate(-28)">' +
    bread +
    '</g>',
  live:
    flecks +
    '<path d="M33 0L271 260H154ZM286 0L180 265H42Z" fill="#ffd3a3" opacity=".45"/><circle cx="168" cy="148" r="49" fill="#ffb777"/><path d="M0 230H320V320H0Z" fill="#391d45"/>' +
    Array.from(
      { length: 15 },
      (_, i) =>
        '<g transform="translate(' +
        i * 23 +
        ',' +
        (219 + ((i * 17) % 45)) +
        ')" fill="#1a1a39"><circle r="16"/><path d="M-14 12L-42 -38L-20 84H25L20 13Z"/></g>',
    ).join(''),
  eat: '<rect x="39" y="52" width="242" height="180" fill="#d8eee1"/><path d="M40 207L78 144L106 171L174 137L277 166V231H40Z" fill="#8aaf77"/><path d="M160 46V236M40 150H281" stroke="#306568" stroke-width="11"/><path d="M111 0V79M208 0V48" stroke="#253d3e" stroke-width="4"/><circle cx="111" cy="80" r="25" fill="#fed387"/><circle cx="208" cy="57" r="27" fill="#ffe6a5"/><path d="M0 243H320V320H0Z" fill="#633d32"/><ellipse cx="155" cy="248" rx="113" ry="32" fill="#daa568"/><path d="M131 194H178L170 244H140Z" fill="#f8e2c5"/><path d="M152 208Q83 163 110 144Q153 139 152 208Q175 129 214 156Q225 184 152 208" fill="#336748"/>',
}
const uris = new Map<string, string>()
export function previewArt(src: string) {
  const name = (Object.keys(palettes) as PhotoKey[]).find((k) => photo(k) === src) || 'lake'
  const stored = uris.get(name)
  if (stored) return stored
  const [top, bottom] = palettes[name]
  const svg =
    '<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 320 320" width="320" height="320"><linearGradient id="b" x2="0" y2="1"><stop stop-color="' +
    top +
    '"/><stop offset="1" stop-color="' +
    bottom +
    '"/></linearGradient><rect width="320" height="320" fill="url(#b)"/>' +
    scenes[name] +
    '</svg>'
  const value =
    'data:image/svg+xml,' +
    encodeURIComponent(svg).replaceAll("'", '%27').replaceAll('(', '%28').replaceAll(')', '%29')
  uris.set(name, value)
  return value
}
