"""Генерирует модели, текстуры, звуки, рецепты и языковые файлы. Запуск: python3 gen_assets.py (нужны Pillow, ffmpeg)."""
import json, math, os, random, struct, subprocess, tempfile, wave
from PIL import Image, ImageDraw

R = 'src/main/resources'
A, D = R + '/assets/maintech', R + '/data/maintech'
for p in (A + '/models/item', A + '/textures/item', A + '/sounds', A + '/lang', D + '/recipes', R + '/META-INF'):
    os.makedirs(p, exist_ok=True)

def dump(path, obj):
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(obj, f, ensure_ascii=False, indent=2)

random.seed(7)
def metal(rgb, name, grain):
    im = Image.new('RGBA', (32, 32))
    for y in range(32):
        for x in range(32):
            k = 1 + 0.18 * math.sin((x + y) / 7) + random.uniform(-grain, grain)
            im.putpixel((x, y), tuple(min(255, int(c * k)) for c in rgb) + (255,))
    im.save(f'{A}/textures/item/{name}.png')

colors = {'titanium': ((168, 164, 156), 'light_gray', 'Титановый', 'Titanium'), 'black': ((48, 48, 52), 'black', 'Чёрный', 'Black'),
          'blue': ((52, 74, 120), 'blue', 'Синий', 'Blue'), 'orange': ((214, 110, 45), 'orange', 'Оранжевый', 'Orange')}
for key, (rgb, *_) in colors.items():
    metal(rgb, f'frame_{key}', 0.06)
    metal(tuple(int(c * 0.85) for c in rgb), f'back_{key}', 0.015)
metal((12, 12, 14), 'black', 0.02)
metal((245, 236, 190), 'flash', 0.03)

screen = Image.new('RGBA', (64, 128), (0, 0, 0, 255))
d = ImageDraw.Draw(screen)
for y in range(3, 125):
    t = y / 128
    d.line([(3, y), (60, y)], fill=(int(27 + 150 * t), int(42 + 30 * t), int(107 + 20 * t), 255))
d.rounded_rectangle([21, 6, 42, 12], 3, fill=(0, 0, 0, 255))
for i, c in enumerate(['#30d158', '#ff453a', '#0a84ff', '#ff9f0a', '#c13584', '#32ade6', '#636366', '#d4a017']):
    x, y = 8 + i % 4 * 13, 30 + i // 4 * 16
    d.rounded_rectangle([x, y, x + 9, y + 9], 2, fill=c)
d.rounded_rectangle([7, 105, 56, 119], 4, fill=(190, 180, 200, 255))
for i, c in enumerate(['#34c759', '#34c759', '#0a84ff', '#636366']):
    d.rounded_rectangle([10 + i * 12, 107, 18 + i * 12, 116], 2, fill=c)
d.rounded_rectangle([22, 122, 41, 123], 1, fill='white')
screen.save(A + '/textures/item/screen.png')

lens = Image.new('RGBA', (32, 32), (70, 70, 76, 255))
d = ImageDraw.Draw(lens)
d.ellipse([3, 3, 28, 28], fill=(8, 8, 14, 255))
d.ellipse([9, 9, 22, 22], fill=(24, 34, 70, 255))
d.ellipse([11, 11, 15, 15], fill=(150, 190, 255, 255))
lens.save(A + '/textures/item/lens.png')

def box(x1, y1, z1, x2, y2, z2, tex, **faces):
    return {'from': [x1, y1, z1], 'to': [x2, y2, z2],
            'faces': {f: {'texture': '#' + faces.get(f, tex), 'uv': [0, 0, 16, 16]}
                      for f in ('north', 'south', 'east', 'west', 'up', 'down')}}

elements = [
    # корпус: три слоя дают скруглённые углы
    box(5.2, 1.0, 7.6, 10.8, 15.0, 8.4, 'frame', north='back'),
    box(4.75, 1.2, 7.6, 5.2, 14.8, 8.4, 'frame', north='back'),
    box(10.8, 1.2, 7.6, 11.25, 14.8, 8.4, 'frame', north='back'),
    box(4.5, 1.6, 7.6, 4.75, 14.4, 8.4, 'frame', north='back'),
    box(11.25, 1.6, 7.6, 11.5, 14.4, 8.4, 'frame', north='back'),
    box(4.85, 1.35, 8.4, 11.15, 14.65, 8.43, 'black', south='screen'),
    box(7.0, 13.75, 8.43, 9.0, 14.25, 8.45, 'black'),
    # блок камер (сзади): площадка, три объектива, вспышка
    box(5.1, 9.9, 7.35, 9.3, 14.6, 7.6, 'frame'),
    box(7.4, 12.6, 7.1, 9.0, 14.2, 7.35, 'frame', north='lens'),
    box(7.4, 10.4, 7.1, 9.0, 12.0, 7.35, 'frame', north='lens'),
    box(5.4, 11.5, 7.1, 7.0, 13.1, 7.35, 'frame', north='lens'),
    box(5.8, 10.4, 7.3, 6.5, 11.1, 7.35, 'flash'),
    # кнопки
    box(4.3, 11.4, 7.75, 4.5, 12.1, 8.25, 'frame'),
    box(4.3, 9.8, 7.75, 4.5, 11.0, 8.25, 'frame'),
    box(4.3, 8.3, 7.75, 4.5, 9.5, 8.25, 'frame'),
    box(11.5, 9.6, 7.75, 11.7, 11.9, 8.25, 'frame'),
    box(11.5, 4.6, 7.8, 11.62, 6.0, 8.2, 'black'),
]
def view(rot, tr, s):
    return {'rotation': rot, 'translation': tr, 'scale': [s, s, s]}
dump(A + '/models/item/phone_base.json', {
    'gui_light': 'front', 'elements': elements,
    'textures': {'screen': 'maintech:item/screen', 'black': 'maintech:item/black', 'lens': 'maintech:item/lens',
                 'flash': 'maintech:item/flash', 'particle': '#frame'},
    'display': {
        'gui': view([8, -22, 0], [0, 0, 0], 1.05),
        'ground': view([0, 0, 0], [0, 2, 0], 0.4),
        'fixed': view([0, 180, 0], [0, 0, 0], 0.9),
        'thirdperson_righthand': view([0, 180, 0], [0, 3, 1], 0.45),
        'thirdperson_lefthand': view([0, 180, 0], [0, 3, 1], 0.45),
        'firstperson_righthand': view([0, -12, 0], [1, 3, 0], 0.5),
        'firstperson_lefthand': view([0, 12, 0], [1, 3, 0], 0.5)}})

lang = {'ru': {'itemGroup.maintech': 'MainTech', 'item.maintech.phone.battery': 'Заряд: %s%%',
               'key.maintech.phone': 'Открыть MainPhone', 'key.categories.maintech': 'MainTech'},
        'en': {'itemGroup.maintech': 'MainTech', 'item.maintech.phone.battery': 'Battery: %s%%',
               'key.maintech.phone': 'Open MainPhone', 'key.categories.maintech': 'MainTech'}}
for key, (_, dye, ru, en) in colors.items():
    dump(f'{A}/models/item/phone_{key}.json', {'parent': 'maintech:item/phone_base', 'textures': {
        'frame': f'maintech:item/frame_{key}', 'back': f'maintech:item/back_{key}'}})
    lang['ru'][f'item.maintech.phone_{key}'] = f'MainPhone ({ru.lower()})'
    lang['en'][f'item.maintech.phone_{key}'] = f'MainPhone ({en})'
    dump(f'{D}/recipes/phone_{key}.json', {'type': 'minecraft:crafting_shaped', 'category': 'equipment',
        'pattern': ['IGI', 'IRI', 'IDI'],
        'key': {'I': {'item': 'minecraft:iron_ingot'}, 'G': {'item': 'minecraft:glass_pane'},
                'R': {'item': 'minecraft:redstone'}, 'D': {'item': f'minecraft:{dye}_dye'}},
        'result': {'item': f'maintech:phone_{key}'}})
dump(A + '/lang/ru_ru.json', lang['ru'])
dump(A + '/lang/en_us.json', lang['en'])

RATE = 44100
def sound(name, notes):
    """notes: (частота Гц или 0 для паузы, длительность с, громкость)"""
    samples = []
    for freq, dur, vol in notes:
        n = int(RATE * dur)
        for i in range(n):
            env = min(1, i / 200) * (1 - i / n) ** 1.5
            t = i / RATE
            samples.append(vol * env * (math.sin(2 * math.pi * freq * t) + 0.25 * math.sin(4 * math.pi * freq * t)) / 1.25)
    with tempfile.TemporaryDirectory() as tmp:
        with wave.open(tmp + '/s.wav', 'wb') as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
            w.writeframes(b''.join(struct.pack('<h', int(s * 32000)) for s in samples))
        subprocess.run(['ffmpeg', '-loglevel', 'error', '-y', '-i', tmp + '/s.wav', '-c:a', 'libvorbis', f'{A}/sounds/{name}.ogg'], check=True)

sound('notify', [(1046, .12, .6), (1568, .35, .6)])
sound('ring', [(f, .14, .7) for f in (784, 988, 1175, 988, 784, 988, 1175, 1568)])
sound('click', [(1800, .025, .35)])
sound('lock', [(700, .05, .5), (420, .09, .5)])
sound('unlock', [(520, .05, .5), (900, .12, .5)])
dump(A + '/sounds.json', {n: {'sounds': ['maintech:' + n]} for n in ('notify', 'ring', 'click', 'lock', 'unlock')})
dump(R + '/pack.mcmeta', {'pack': {'description': 'MainTech', 'pack_format': 15}})

# ---------------------------------------------------------------- 0.2: корпус, значки, музыка
from PIL import ImageFont
G = A + '/textures/gui'
os.makedirs(G + '/apps', exist_ok=True)

def rr(d, box, r, k, **kw):
    d.rounded_rectangle([v * k for v in box], r * k, **kw)

# Корпус телефона: логические координаты экрана 160x320, текстура покрывает x -10..170, y -8..328.
def frame():
    k, big = 4, 2
    s = k * big
    im = Image.new('RGBA', (180 * s, 336 * s))
    d = ImageDraw.Draw(im)
    def r(box, rad, fill):
        x1, y1, x2, y2 = box
        d.rounded_rectangle([(x1 + 10) * s, (y1 + 8) * s, (x2 + 10) * s - 1, (y2 + 8) * s - 1], rad * s, fill=fill)
    for b in ((-8, 46, -3, 62), (-8, 70, -3, 96), (-8, 102, -3, 128), (163, 84, 168, 128)):
        r(b, 2, (142, 142, 150, 255))
    r((-5, -5, 165, 325), 23, (168, 168, 176, 255))
    r((-4, -4, 164, 324), 22, (214, 214, 220, 255))
    r((-3, -3, 163, 323), 21, (10, 10, 12, 255))
    r((2, 2, 158, 318), 16, (0, 0, 0, 0))  # прозрачное окно экрана
    return im.resize((180 * k, 336 * k), Image.LANCZOS)
frame().save(G + '/frame.png')

def icon(name, top, bottom, draw):
    n = 288
    grad = Image.new('RGBA', (n, n))
    g = ImageDraw.Draw(grad)
    for y in range(n):
        t = y / n
        g.line([(0, y), (n, y)], fill=tuple(int(a + (b - a) * t) for a, b in zip(top, bottom)) + (255,))
    draw(ImageDraw.Draw(grad), 3)  # координаты рисунка 96x96
    mask = Image.new('L', (n, n))
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, n - 1, n - 1], 66, fill=255)
    grad.putalpha(mask)
    grad.resize((96, 96), Image.LANCZOS).save(f'{G}/apps/{name}.png')

W_, K_ = (255, 255, 255), (30, 30, 34)
def poly(d, k, pts, fill): d.polygon([(x * k, y * k) for x, y in pts], fill=fill)
def el(d, k, box, fill=None, **kw): d.ellipse([v * k for v in box], fill=fill, **kw)
def ln(d, k, pts, fill, w): d.line([(x * k, y * k) for x, y in pts], fill=fill, width=int(w * k), joint='curve')
def box_(d, k, b, r, fill, **kw): rr(d, b, r, k, fill=fill, **kw)
def text(d, k, xy, s, size, fill):
    try: font = ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf', size * k)
    except OSError: font = ImageFont.load_default()
    d.text((xy[0] * k, xy[1] * k), s, font=font, fill=fill, anchor='mm')

def gear(d, k):
    for i in range(10):
        a = i * math.pi / 5
        ln(d, k, [(48, 48), (48 + 33 * math.cos(a), 48 + 33 * math.sin(a))], W_, 10)
    el(d, k, (22, 22, 74, 74), W_); el(d, k, (34, 34, 62, 62), (110, 110, 118)); el(d, k, (42, 42, 54, 54), W_)

icons = {
    'phone': ((100, 225, 110), (30, 165, 60), lambda d, k: (ln(d, k, [(30, 24), (26, 38), (36, 56), (50, 68), (66, 72), (72, 62)], W_, 11), el(d, k, (22, 16, 40, 34), W_), el(d, k, (62, 56, 80, 72), W_))),
    'messages': ((110, 230, 100), (25, 175, 50), lambda d, k: (el(d, k, (16, 20, 80, 68), W_), poly(d, k, [(26, 56), (20, 80), (44, 66)], W_))),
    'browser': ((90, 190, 255), (20, 90, 220), lambda d, k: (el(d, k, (16, 16, 80, 80), outline=W_, width=5 * k), el(d, k, (34, 16, 62, 80), outline=W_, width=4 * k), ln(d, k, [(18, 48), (78, 48)], W_, 4))),
    'music': ((255, 100, 120), (240, 35, 70), lambda d, k: (ln(d, k, [(40, 68), (40, 28), (70, 22), (70, 60)], W_, 6), el(d, k, (24, 60, 44, 76), W_), el(d, k, (54, 52, 74, 68), W_))),
    'calendar': ((255, 255, 255), (235, 235, 240), lambda d, k: (text(d, k, (48, 24), 'ДЕНЬ', 15, (255, 60, 50)), text(d, k, (48, 60), '1', 40, K_))),
    'photos': ((255, 255, 255), (225, 230, 240), lambda d, k: (box_(d, k, (16, 22, 80, 74), 8, (90, 180, 255)), el(d, k, (58, 30, 72, 44), (255, 204, 0)), poly(d, k, [(16, 70), (38, 42), (60, 74), (18, 74)], (60, 160, 80)), poly(d, k, [(40, 74), (62, 52), (80, 70), (78, 74)], (40, 120, 60)))),
    'camera': ((200, 200, 206), (130, 130, 138), lambda d, k: (box_(d, k, (14, 30, 82, 74), 9, K_), box_(d, k, (34, 22, 62, 34), 4, K_), el(d, k, (32, 36, 64, 68), (200, 200, 206)), el(d, k, (38, 42, 58, 62), (30, 45, 90)), el(d, k, (43, 46, 49, 52), W_))),
    'weather': ((80, 170, 255), (30, 100, 220), lambda d, k: (el(d, k, (50, 16, 80, 46), (255, 210, 40)), el(d, k, (14, 44, 46, 74), W_), el(d, k, (30, 32, 66, 72), W_), el(d, k, (50, 46, 80, 74), W_), box_(d, k, (28, 56, 66, 74), 4, W_))),
    'maps': ((170, 225, 150), (110, 190, 120), lambda d, k: (ln(d, k, [(0, 66), (96, 30)], W_, 13), ln(d, k, [(34, 0), (60, 96)], (255, 214, 90), 11), el(d, k, (48, 20, 76, 48), (235, 60, 60)), poly(d, k, [(50, 40), (74, 40), (62, 62)], (235, 60, 60)), el(d, k, (56, 28, 68, 40), W_))),
    'notes': ((255, 255, 255), (245, 242, 232), lambda d, k: (d.rectangle([0, 0, 96 * k, 26 * k], fill=(255, 204, 40)), [ln(d, k, [(16, y), (80, y)], (185, 185, 190), 3) for y in (40, 54, 68, 82)])),
    'reminders': ((255, 255, 255), (235, 235, 240), lambda d, k: [(el(d, k, (16, y - 7, 30, y + 7), c), ln(d, k, [(40, y), (80, y)], (150, 150, 156), 4)) for y, c in ((26, (10, 132, 255)), (48, (255, 69, 58)), (70, (255, 159, 10)))]),
    'clock': ((45, 45, 50), (10, 10, 12), lambda d, k: (el(d, k, (12, 12, 84, 84), W_), ln(d, k, [(48, 48), (48, 24)], K_, 5), ln(d, k, [(48, 48), (66, 56)], K_, 5), ln(d, k, [(48, 48), (34, 70)], (255, 149, 0), 2))),
    'news': ((255, 255, 255), (232, 232, 238), lambda d, k: (box_(d, k, (16, 18, 80, 78), 6, (230, 50, 80)), text(d, k, (48, 49), 'N', 42, W_))),
    'health': ((255, 255, 255), (238, 238, 244), lambda d, k: (el(d, k, (20, 24, 52, 56), (255, 55, 95)), el(d, k, (44, 24, 76, 56), (255, 55, 95)), poly(d, k, [(22, 46), (74, 46), (48, 76)], (255, 55, 95)))),
    'wallet': ((55, 55, 62), (20, 20, 24), lambda d, k: [box_(d, k, (16, y, 80, y + 40), 7, c) for y, c in ((16, (10, 132, 255)), (26, (48, 209, 88)), (36, (255, 159, 10)), (46, (225, 210, 185)))]),
    'calc': ((70, 70, 76), (28, 28, 32), lambda d, k: [el(d, k, (18 + i % 3 * 22, 18 + i // 3 * 22, 34 + i % 3 * 22, 34 + i // 3 * 22), (255, 159, 10) if i % 3 == 2 else (210, 210, 215)) for i in range(9)]),
    'market': ((60, 190, 255), (10, 100, 240), lambda d, k: (box_(d, k, (24, 36, 72, 76), 7, W_), d.arc([34 * k, 18 * k, 62 * k, 52 * k], 180, 360, fill=W_, width=5 * k), text(d, k, (48, 56), 'M', 22, (10, 110, 240)))),
    'settings': ((165, 165, 172), (95, 95, 102), gear),
    'tube': ((255, 60, 70), (210, 0, 30), lambda d, k: poly(d, k, [(34, 24), (74, 48), (34, 72)], W_)),
    'tiktok': ((40, 40, 46), (5, 5, 8), lambda d, k: [(ln(d, k, [(50 + o, 66), (50 + o, 22), (62 + o, 34), (72 + o, 36)], c, 8), el(d, k, (30 + o, 54, 54 + o, 76), c)) for o, c in ((-3, (37, 244, 238)), (3, (254, 44, 85)), (0, W_))]),
    'social': ((160, 60, 200), (245, 130, 50), lambda d, k: (box_(d, k, (18, 18, 78, 78), 18, None, outline=W_, width=6 * k), el(d, k, (33, 33, 63, 63), outline=W_, width=6 * k), el(d, k, (60, 26, 70, 36), W_))),
    'snake': ((60, 170, 90), (20, 100, 50), lambda d, k: (ln(d, k, [(20, 70), (44, 70), (44, 44), (70, 44), (70, 28)], (190, 255, 120), 12), el(d, k, (18, 22, 32, 36), (255, 80, 60)))),
}
for name, (top, bottom, draw) in icons.items():
    icon(name, top, bottom, draw)

# Пять коротких собственных мелодий (моно, чтобы звук был объёмным в мире).
def note(semi): return 440 * 2 ** ((semi - 9) / 12)
songs = [([0, 4, 7, 12, 11, 7, 4, 7], 0.5, [-12, -5, -7, -5]), ([7, 7, 10, 12, 10, 7, 5, 3], 0.25, [-12, -12, -9, -7]),
         ([-3, 0, 4, 9, 7, 4, 0, -1], 0.66, [-15, -19, -17, -20]), ([4, 7, 9, 12, 9, 7, 4, 2], 0.4, [-8, -3, -5, -10]),
         ([0, 12, 0, 7, 3, 15, 3, 10], 0.2, [-24, -24, -21, -19])]
for index, (melody, beat, bass) in enumerate(songs):
    total = int(RATE * 32)
    buf = [0.0] * total
    def add(start, dur, freq, vol):
        a, n = int(start * RATE), int(dur * RATE)
        for i in range(min(n, total - a)):
            env = min(1, i / 400) * (1 - i / n) ** 1.2
            buf[a + i] += vol * env * (math.sin(2 * math.pi * freq * i / RATE) + 0.2 * math.sin(4 * math.pi * freq * i / RATE))
    for step in range(int(32 / beat)):
        phrase = step // len(melody)
        add(step * beat, beat * 1.6, note(melody[(step + (phrase % 3)) % len(melody)]), 0.32)
        if step % 4 == 0: add(step * beat, beat * 4, note(bass[phrase % len(bass)]), 0.28)
    with tempfile.TemporaryDirectory() as tmp:
        with wave.open(tmp + '/s.wav', 'wb') as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
            w.writeframes(b''.join(struct.pack('<h', int(max(-1, min(1, v)) * 30000)) for v in buf))
        subprocess.run(['ffmpeg', '-loglevel', 'error', '-y', '-i', tmp + '/s.wav', '-c:a', 'libvorbis', '-q:a', '2', f'{A}/sounds/track{index}.ogg'], check=True)

sounds = {n: {'sounds': ['maintech:' + n]} for n in ('notify', 'ring', 'click', 'lock', 'unlock')}
sounds['shutter'] = {'sounds': ['maintech:shutter']}
for i in range(5):
    sounds[f'track{i}'] = {'sounds': [{'name': f'maintech:track{i}', 'stream': True, 'attenuation_distance': 24}]}
sound('shutter', [(2400, .03, .6), (0, .04, 0), (1500, .05, .5)])
dump(A + '/sounds.json', sounds)

# Значки, переделанные в собственном стиле MainTech.
for name, top, bottom, draw in (
    ('tube', (255, 130, 50), (215, 45, 40), lambda d, k: (box_(d, k, (18, 38, 78, 76), 7, W_), poly(d, k, [(17, 24), (74, 14), (77, 28), (20, 38)], W_), [poly(d, k, [(x, 28), (x + 9, 24), (x + 17, 30), (x + 8, 33)], (215, 45, 40)) for x in (24, 46)], poly(d, k, [(41, 47), (60, 57), (41, 67)], (215, 45, 40)))),
    ('tiktok', (20, 190, 180), (70, 60, 190), lambda d, k: (box_(d, k, (30, 16, 66, 80), 8, W_), poly(d, k, [(39, 40), (48, 28), (57, 40)], (70, 60, 190)), poly(d, k, [(39, 56), (48, 68), (57, 56)], (70, 60, 190)))),
    ('social', (250, 170, 60), (220, 60, 110), lambda d, k: (el(d, k, (22, 20, 46, 44), W_), box_(d, k, (14, 48, 54, 76), 14, W_), el(d, k, (56, 28, 74, 46), W_), box_(d, k, (52, 50, 82, 76), 12, W_))),
    ('news', (90, 105, 130), (45, 55, 75), lambda d, k: (box_(d, k, (16, 18, 80, 78), 6, W_), d.rectangle([24 * k, 26 * k, 72 * k, 38 * k], fill=K_), d.rectangle([24 * k, 45 * k, 45 * k, 68 * k], fill=(120, 170, 230)), [ln(d, k, [(52, y), (72, y)], (140, 140, 150), 3) for y in (47, 57, 67)])),
    ('health', (255, 90, 90), (200, 30, 80), lambda d, k: ln(d, k, [(12, 50), (30, 50), (38, 30), (50, 70), (60, 42), (66, 50), (84, 50)], W_, 7)),
    ('wallet', (170, 110, 65), (110, 65, 35), lambda d, k: (box_(d, k, (22, 16, 70, 46), 4, (90, 200, 110)), box_(d, k, (14, 30, 82, 76), 9, (80, 48, 28)), box_(d, k, (56, 44, 86, 62), 7, (205, 160, 100)), el(d, k, (62, 49, 70, 57), W_))),
    ('music', (175, 80, 230), (90, 40, 160), lambda d, k: (el(d, k, (14, 14, 82, 82), K_), el(d, k, (24, 24, 72, 72), outline=(75, 75, 85), width=2 * k), el(d, k, (34, 34, 62, 62), (255, 170, 50)), el(d, k, (45, 45, 51, 51), W_))),
):
    icon(name, top, bottom, draw)
