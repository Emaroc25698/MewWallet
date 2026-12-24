"""Draws every MewWallet picture once and writes Android vector drawables (and SVG previews with --svg DIR)."""
import sys, os
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'app', 'src', 'main', 'res', 'drawable')
CREAM, CREAM2, PINK, ROSE, DEEP, SOFT, INK = '#FFF3E6', '#F9E2D2', '#E9A0B9', '#D96B80', '#92536D', '#FBD3DF', '#5A3F4A'
GOLD, GOLDD, MINT, LAV, WHITE = '#F0C46C', '#CF9A3E', '#A8D5BA', '#C9B8E8', '#FFFFFF'

def P(d, fill=None, stroke=None, w=0): return (d, fill, stroke, w)
def E(cx, cy, rx, ry=None, fill=None, stroke=None, w=0):
    ry = ry or rx
    return P(f'M{cx-rx:g},{cy:g}a{rx:g},{ry:g} 0 1,0 {2*rx:g},0a{rx:g},{ry:g} 0 1,0 {-2*rx:g},0z', fill, stroke, w)
def RR(x, y, w, h, r, fill=None, stroke=None, sw=0):
    return P(f'M{x+r:g},{y:g}h{w-2*r:g}a{r},{r} 0 0,1 {r},{r}v{h-2*r:g}a{r},{r} 0 0,1 {-r},{r}h{-(w-2*r):g}a{r},{r} 0 0,1 {-r},{-r}v{-(h-2*r):g}a{r},{r} 0 0,1 {r},{-r}z', fill, stroke, sw)
def H(cx, cy, s, fill): # heart
    k = s / 10
    return P(f'M{cx:g},{cy+8*k:g}C{cx-14*k:g},{cy-1*k:g} {cx-8*k:g},{cy-11*k:g} {cx:g},{cy-4*k:g}C{cx+8*k:g},{cy-11*k:g} {cx+14*k:g},{cy-1*k:g} {cx:g},{cy+8*k:g}z', fill)
def L(d, c=INK, w=4): return P(d, None, c, w)

def clasp(cx, y, s=1.0):  # the kiss-lock of a coin purse: Mew Cat's signature
    return [L(f'M{cx-26*s:g},{y+9*s:g}Q{cx:g},{y-3*s:g} {cx+26*s:g},{y+9*s:g}', GOLDD, 6*s), L(f'M{cx-26*s:g},{y+8*s:g}Q{cx:g},{y-4*s:g} {cx+26*s:g},{y+8*s:g}', GOLD, 3.6*s),
            E(cx-5.5*s, y-4*s, 6*s, fill=GOLD, stroke=GOLDD, w=1.6*s), E(cx+5.5*s, y-4*s, 6*s, fill=GOLD, stroke=GOLDD, w=1.6*s)]

def cat(eyes='open', mouth='smile', brow=None, arms='down', extra=(), under=()):
    s = [E(100, 183, 52, 6, '#1F92536D')] + list(under)
    s += [P('M150,158C178,160 184,132 170,122', None, CREAM2, 13)]
    s += [E(100, 142, 48, 41, CREAM)]
    s += [E(78, 180, 15, 8, CREAM2), E(122, 180, 15, 8, CREAM2)]
    s += [E(100, 152, 28, 24, WHITE)]
    s += [P('M42,66C38,38 44,22 52,22C62,22 78,36 86,46z', CREAM), P('M158,66C162,38 156,22 148,22C138,22 122,36 114,46z', CREAM)]
    s += [P('M51,54C49,40 51,34 54,34C59,34 67,41 72,47z', PINK), P('M149,54C151,40 149,34 146,34C141,34 133,41 128,47z', PINK)]
    s += [P('M100,38C146,38 168,62 168,90C168,120 140,134 100,134C60,134 32,120 32,90C32,62 54,38 100,38z', CREAM)]
    s += clasp(100, 42)
    s += [E(55, 102, 11, 7, SOFT), E(145, 102, 11, 7, SOFT)]
    for x in (74, 126):
        if eyes == 'open': s += [E(x, 88, 7.5, 9, INK), E(x+2.6, 84.5, 2.7, fill=WHITE), E(x-2.2, 91.5, 1.4, fill=WHITE)]
        elif eyes == 'up': s += [E(x, 88, 8.5, 9.5, WHITE, INK, 2.5), E(x+2, 84, 4.6, 5.2, INK), E(x+3.4, 82.4, 1.6, fill=WHITE)]
        elif eyes == 'happy': s += [L(f'M{x-9},91Q{x},79 {x+9},91', w=4.5)]
        elif eyes == 'sleep': s += [L(f'M{x-9},87Q{x},96 {x+9},87', w=4.5)]
        elif eyes == 'heart': s += [H(x, 89, 11, ROSE)]
        elif eyes == 'dizzy': s += [L(f'M{x-6},82L{x+6},94M{x+6},82L{x-6},94', w=4.2)]
    s += [P('M95,99Q100,96.500 105,99Q103,104 100,105Q97,104 95,99z', ROSE)]
    if mouth == 'smile': s += [L('M88,107Q94,114 100,106Q106,114 112,107', w=3.4)]
    elif mouth == 'open': s += [P('M89,107Q100,111 111,107Q110,122 100,122Q90,122 89,107z', DEEP), P('M94,117Q100,112 106,117Q104,122 100,122Q96,122 94,117z', PINK)]
    elif mouth == 'small': s += [L('M95,111Q100,114 105,111', w=3.4)]
    elif mouth == 'sad': s += [L('M91,114Q100,106 109,114', w=3.4)]
    elif mouth == 'o': s += [E(100, 112, 4, 5, DEEP)]
    if brow == 'worry': s += [L('M64,76Q70,70 78,72M136,76Q130,70 122,72', w=3)]
    s += [L('M36,96L20,93M36,104L21,107M164,96L180,93M164,104L179,107', '#C9AFA8', 2.4)]
    A = {'down': [E(66, 148, 9, 14, CREAM2), E(134, 148, 9, 14, CREAM2)],
         'up': [P('M58,140C40,134 34,124 34,116', None, CREAM2, 16), P('M142,140C160,134 166,124 166,116', None, CREAM2, 16)],
         'front': [E(82, 150, 13, 9, CREAM2), E(118, 150, 13, 9, CREAM2)],
         'chin': [E(66, 148, 9, 14, CREAM2), P('M138,150C142,140 134,130 124,128', None, CREAM2, 15)],
         'right': [E(66, 148, 9, 14, CREAM2), P('M140,146C154,146 160,140 164,132', None, CREAM2, 15)], 'none': []}[arms]
    return s + list(extra) + A if arms in ('front',) else s + A + list(extra)

def coin(x, y, r=11): return [E(x, y, r, fill=GOLD, stroke=GOLDD, w=2), H(x, y + r*.08, r*.62, WHITE)]
def spark(x, y, s, c): return P(f'M{x},{y-s}Q{x+s*.18:g},{y-s*.18:g} {x+s},{y}Q{x+s*.18:g},{y+s*.18:g} {x},{y+s}Q{x-s*.18:g},{y+s*.18:g} {x-s},{y}Q{x-s*.18:g},{y-s*.18:g} {x},{y-s}z', c)

moods = {
 'happy': cat('happy', 'open', arms='up', extra=coin(26, 104, 13) + coin(174, 104, 13) + [spark(20, 66, 8, GOLD), spark(182, 70, 7, PINK)]),
 'shopping': cat('open', 'smile', arms='right', extra=[L('M156,136Q156,122 165,122Q174,122 174,136', DEEP, 3.5), P('M147,134H184L188,174Q188,178 184,178H147Q143,178 143,174z', PINK), P('M147,134H184L184.800,142H146.200z', ROSE), H(165.5, 159, 11, WHITE)]),
 'saving': cat('happy', 'smile', arms='front', extra=[P('M70,150Q70,140 82,140H118Q130,140 130,150V168Q130,180 118,180H82Q70,180 70,168z', '#D9EFE1', MINT, 3), RR(74, 134, 52, 9, 4, MINT), RR(91, 136.5, 18, 3.5, 1.7, DEEP), H(100, 164, 12, ROSE)] + coin(100, 124, 9)),
 'thinking': cat('up', 'small', arms='chin', extra=[E(164, 58, 4, fill=LAV), E(173, 44, 6, fill=LAV), RR(160, 6, 34, 30, 9, WHITE, LAV, 3), L('M168,15H186M168,21H186M168,27H178', LAV, 3)]),
 'sleepy': cat('sleep', 'small', arms='none', under=[RR(34, 160, 132, 24, 12, LAV)], extra=[P('M54,142C70,130 130,130 146,142C158,160 154,188 140,188H60C46,188 42,160 54,142z', SOFT), H(100, 160, 11, PINK), L('M160,50H172L160,62H172', LAV, 4), L('M176,26H190L176,40H190', LAV, 4.5)]),
 'celebration': cat('heart', 'open', arms='up', extra=[P('M100,2L118,40Q100,34 82,40z', PINK), L('M91,22L107,28M87,33L113,38', WHITE, 3.5), E(100, 4, 5.5, fill=GOLD), spark(24, 60, 9, GOLD), spark(178, 56, 9, LAV), RR(14, 96, 8, 8, 2, MINT), RR(180, 92, 8, 8, 2, PINK), E(30, 32, 4, fill=LAV), E(170, 26, 4, fill=MINT), H(186, 128, 8, ROSE), H(14, 130, 8, ROSE)]),
 'encouraging': cat('open', 'smile', arms='front', extra=[H(100, 152, 25, ROSE), P('M84,146Q85,138 92,138', None, '#F3B4C1', 3.5)]),
 'error': cat('dizzy', 'sad', 'worry', arms='down', extra=[P('M158,62C152,70 150,75 154,80C158,84 164,82 165,76C165,71 161,67 158,62z', '#9CC9E6'), RR(80, 142, 40, 34, 5, WHITE, '#D9C6CC', 2.5), L('M87,150H113M87,157H106', '#D9C6CC', 3), L('M94,164Q100,159 106,164', ROSE, 3)]),
}

def face(ox=0, oy=0, k=1.0):  # logo: a purse that is a cat
    s = [P('M22,44C18,16 26,2 34,2C44,2 56,14 64,24z', PINK), P('M118,44C122,16 114,2 106,2C96,2 84,14 76,24z', PINK),
         P('M32,30C30,18 33,13 36,13C41,13 47,19 51,24z', DEEP), P('M108,30C110,18 107,13 104,13C99,13 93,19 89,24z', DEEP),
         P('M70,20C114,20 132,44 132,74C132,108 108,122 70,122C32,122 8,108 8,74C8,44 26,20 70,20z', CREAM),
         P('M8.600,66C12,38 32,20 70,20C108,20 128,38 131.400,66Q70,40 8.600,66z', PINK)]
    s += [L('M9,67Q70,41 131,67', GOLDD, 7), L('M9,66Q70,40 131,66', GOLD, 4.2), E(63, 47, 8, fill=GOLD, stroke=GOLDD, w=2), E(77, 47, 8, fill=GOLD, stroke=GOLDD, w=2)]
    s += [E(44, 80, 6.5, 8, INK), E(96, 80, 6.5, 8, INK), E(46.4, 77, 2.4, fill=WHITE), E(98.4, 77, 2.4, fill=WHITE), E(28, 92, 9, 6, SOFT), E(112, 92, 9, 6, SOFT), H(70, 90, 7, ROSE), L('M58,98Q64,105 70,98Q76,105 82,98', INK, 3.4)]
    return s

def svg_el(p):
    d, f, st, w = p; o = ''
    if f and len(f) == 9: o = f' fill-opacity="{int(f[1:3],16)/255:.2f}"'; f = '#' + f[3:]
    return f'<path d="{d}" fill="{f or "none"}"{o}' + (f' stroke="{st}" stroke-width="{w:g}" stroke-linecap="round" stroke-linejoin="round"' if st else '') + '/>'
def vd_el(p, ind='    '):
    d, f, st, w = p
    return f'{ind}<path android:pathData="{d}"' + (f' android:fillColor="{f}"' if f else '') + (f' android:strokeColor="{st}" android:strokeWidth="{w:g}" android:strokeLineCap="round" android:strokeLineJoin="round"' if st else '') + ' />'
def write(name, paths, vw, vh, dp, g=None):
    body = '\n'.join(vd_el(p, '        ' if g else '    ') for p in paths)
    if g: body = f'    <group android:translateX="{g[0]:g}" android:translateY="{g[1]:g}" android:scaleX="{g[2]:g}" android:scaleY="{g[2]:g}">\n{body}\n    </group>'
    open(os.path.join(R, name + '.xml'), 'w').write(f'<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    android:width="{dp}dp" android:height="{dp*vh//vw}dp" android:viewportWidth="{vw}" android:viewportHeight="{vh}">\n{body}\n</vector>\n')

for m, p in moods.items(): write('mew_' + m, p, 200, 200, 160)
write('logo_mewwallet', face(), 140, 124, 140)
write('ic_launcher_foreground', face(), 108, 108, 108, (26.3, 29.5, .395))
write('ic_launcher_background', [P('M0,0h108v108h-108z', '#FFE3EC'), E(20, 92, 34, fill='#FFF0F5'), E(94, 14, 28, fill='#FFF4EC'), H(88, 88, 7, '#F8C6D5'), H(20, 20, 6, '#F8C6D5')], 108, 108, 108)
mono = [p for p in face()[:2]] + [face()[4]]
write('ic_launcher_monochrome', [P(d, '#FF000000') for d, *_ in mono], 108, 108, 108, (26.3, 29.5, .395))
write('ic_stat_mew', [P('M4,9C3.400,4 4.400,2 5.500,2C7,2 9,4 10,5h4C15,4 17,2 18.500,2C19.600,2 20.600,4 20,9C21.500,11 22,13 22,14.500C22,19.500 17.500,22 12,22C6.500,22 2,19.500 2,14.500C2,13 2.500,11 4,9zM12,18.500C16.500,15.500 15,12.500 13.200,12.500C12.500,12.500 12,13.200 12,13.200C12,13.200 11.500,12.500 10.800,12.500C9,12.500 7.500,15.500 12,18.500z', '#FFFFFFFF')], 24, 24, 24)
ICONS = {
 'home': 'M4,11L12,4L20,11V19A1.500,1.500 0 0,1 18.500,20.500H5.500A1.500,1.500 0 0,1 4,19zM9.500,20V14.500H14.500V20', 'list': 'M8.500,6.500H20M8.500,12H20M8.500,17.500H20M4.200,6.500H4.300M4.200,12H4.300M4.200,17.500H4.300',
 'camera': 'M4,8.500A1.500,1.500 0 0,1 5.500,7H8L9.500,4.500H14.500L16,7H18.500A1.500,1.500 0 0,1 20,8.500V18A1.500,1.500 0 0,1 18.500,19.500H5.500A1.500,1.500 0 0,1 4,18zM15.500,13A3.500,3.500 0 1,1 8.500,13A3.500,3.500 0 1,1 15.500,13z',
 'chart': 'M5,20V12M12,20V5M19,20V9', 'settings': 'M4,7H13M17,7H20M4,17H7M11,17H20M17,7A2,2 0 1,1 13,7A2,2 0 1,1 17,7zM11,17A2,2 0 1,1 7,17A2,2 0 1,1 11,17z',
 'bell': 'M6,16V11A6,6 0 0,1 18,11V16L19.500,18H4.500zM10,20.500Q12,22 14,20.500', 'eye': 'M2.500,12Q7,5.500 12,5.500Q17,5.500 21.500,12Q17,18.500 12,18.500Q7,18.500 2.500,12zM15,12A3,3 0 1,1 9,12A3,3 0 1,1 15,12z',
 'eye_off': 'M3,10Q7,15.500 12,15.500Q17,15.500 21,10M12,15.500V18.500M6.500,14L4.800,16.800M17.500,14L19.200,16.800', 'plus': 'M12,5V19M5,12H19', 'minus': 'M5,12H19', 'swap': 'M4,8.500H19L15.500,5M20,15.500H5L8.500,19',
 'back': 'M14.500,5L7.500,12L14.500,19', 'next': 'M9.500,5L16.500,12L9.500,19', 'check': 'M5,12.500L10,17.500L19.500,7', 'close': 'M6,6L18,18M18,6L6,18', 'trash': 'M5,7H19M9.500,7V4.500H14.500V7M7,7L8,20H16L17,7',
 'edit': 'M5,19L6,15L16,5L19,8L9,18zM14,7L17,10', 'search': 'M16,10.500A5.500,5.500 0 1,1 5,10.500A5.500,5.500 0 1,1 16,10.500zM14.800,14.800L20,20', 'image': 'M4,6.500A1.500,1.500 0 0,1 5.500,5H18.500A1.500,1.500 0 0,1 20,6.500V17.500A1.500,1.500 0 0,1 18.500,19H5.500A1.500,1.500 0 0,1 4,17.500zM4,16L9,11L13,15L15,13L20,17.500M15.500,9H15.600',
 'filter': 'M4,6H20M7,12H17M10,18H14', 'backspace': 'M8,6H20V18H8L3,12zM11,9.500L16,14.500M16,9.500L11,14.500'}
for n, d in ICONS.items(): write('ic_' + n, [L(d, '#FF000000', 1.8)], 24, 24, 24)
if '--svg' in sys.argv:
    o = sys.argv[sys.argv.index('--svg') + 1]
    for m, p in moods.items(): open(f'{o}/{m}.svg', 'w').write('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 200">' + ''.join(map(svg_el, p)) + '</svg>')
    for n, d in ICONS.items(): open(f'{o}/i_{n}.svg', 'w').write('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24">' + svg_el(L(d, '#92536D', 1.8)) + '</svg>')
    open(f'{o}/zlogo.svg', 'w').write('<svg xmlns="http://www.w3.org/2000/svg" viewBox="-30 -38 200 200"><rect x="-30" y="-38" width="200" height="200" rx="46" fill="#FFE3EC"/>' + ''.join(map(svg_el, face())) + '</svg>')
