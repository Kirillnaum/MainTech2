"""MainPC: предметы, модели столов и кресел, рецепты, звуки. Запуск после gen_assets.py: python3 gen_pc.py"""
import json, math, os, random, struct, subprocess, tempfile, wave
from PIL import Image, ImageDraw

R = 'src/main/resources'
A, D = R + '/assets/maintech', R + '/data/maintech'
for p in ('/blockstates', '/models/block', '/textures/block', '/textures/item'):
    os.makedirs(A + p, exist_ok=True)
random.seed(3)

def dump(path, obj):
    with open(path, 'w', encoding='utf-8') as f:
        json.dump(obj, f, ensure_ascii=False, separators=(',', ':'))

def tex(name, color, grain=0.04, draw=None):
    im = Image.new('RGBA', (16, 16))
    for y in range(16):
        for x in range(16):
            k = 1 + random.uniform(-grain, grain)
            im.putpixel((x, y), tuple(min(255, int(c * k)) for c in color) + (255,))
    if draw: draw(ImageDraw.Draw(im))
    im.save(f'{A}/textures/block/{name}.png')

tex('white', (222, 218, 204)); tex('black', (28, 28, 32)); tex('grey', (96, 98, 104)); tex('dark', (48, 50, 56))
tex('wood', (156, 112, 66), 0.12); tex('metal', (150, 152, 160), 0.08); tex('fabric', (70, 74, 96), 0.15)
tex('red', (190, 40, 50)); tex('cable', (14, 14, 16))
tex('screen_off', (8, 10, 14), 0.01)
def screen(top, bottom):
    def draw(d):
        for y in range(16):
            d.line([(0, y), (15, y)], fill=tuple(int(a + (b - a) * y / 15) for a, b in zip(top, bottom)))
        d.rectangle([0, 14, 15, 15], fill=(20, 30, 50))
        for x in (2, 5): d.rectangle([x, 2, x + 1, 3], fill=(255, 255, 255))
        d.rectangle([6, 6, 12, 11], fill=(230, 235, 245)); d.rectangle([6, 6, 12, 7], fill=(90, 140, 220))
    return draw
tex('screen_retro', (40, 110, 190), 0, screen((40, 110, 190), (110, 190, 115)))
tex('screen_mid', (0, 58, 112), 0, screen((0, 58, 112), (0, 120, 215)))
tex('screen_gaming', (11, 15, 43), 0, screen((11, 15, 43), (110, 40, 160)))
tex('keys_white', (205, 200, 188), 0, lambda d: [d.rectangle([x, y, x + 1, y + 1], fill=(240, 236, 224)) for x in range(1, 15, 3) for y in range(1, 15, 3)])
tex('keys_black', (22, 22, 26), 0, lambda d: [d.rectangle([x, y, x + 1, y + 1], fill=(62, 62, 70)) for x in range(1, 15, 3) for y in range(1, 15, 3)])
tex('cone', (30, 30, 34), 0.02, lambda d: (d.ellipse([3, 6, 12, 15], fill=(70, 70, 76)), d.ellipse([6, 9, 9, 12], fill=(15, 15, 18)), d.ellipse([5, 1, 10, 5], fill=(70, 70, 76))))
tex('cone_white', (214, 210, 196), 0.02, lambda d: (d.ellipse([3, 6, 12, 15], fill=(110, 108, 100)), d.ellipse([6, 9, 9, 12], fill=(60, 58, 54))))
tex('front_retro', (222, 218, 204), 0.02, lambda d: (d.rectangle([2, 2, 13, 3], fill=(150, 146, 134)), d.rectangle([2, 5, 13, 6], fill=(150, 146, 134)), d.ellipse([6, 9, 9, 12], fill=(90, 170, 90))))
tex('front_mid', (30, 30, 34), 0.02, lambda d: (d.rectangle([2, 2, 13, 4], fill=(60, 60, 66)), d.ellipse([6, 7, 9, 10], fill=(60, 150, 255)), [d.line([(3, y), (12, y)], fill=(12, 12, 14)) for y in (12, 14)]))

def animated(name, pixel):
    im = Image.new('RGBA', (16, 16 * 24))
    for f in range(24):
        for y in range(16):
            for x in range(16):
                im.putpixel((x, f * 16 + y), pixel(x, y, f))
    im.save(f'{A}/textures/block/{name}.png')
    dump(f'{A}/textures/block/{name}.png.mcmeta', {'animation': {'frametime': 2}})

def hue(h, v=1.0):
    import colorsys
    return tuple(int(c * 255) for c in colorsys.hsv_to_rgb(h % 1, 0.9, v)) + (255,)
animated('rgb', lambda x, y, f: hue(x / 16 + f / 24))
animated('keys_rgb', lambda x, y, f: (20, 20, 24, 255) if x % 3 == 0 or y % 3 == 0 else hue(x / 24 + f / 24, 0.85))
def fans(x, y, f):
    for cy in (4, 11):
        r = math.hypot(x - 7.5, y - cy)
        if 2 <= r <= 3.6: return hue(math.atan2(y - cy, x - 7.5) / 6.283 + f / 24)
    return (14, 14, 18, 255)
animated('front_gaming', fans)

def box(x1, y1, z1, x2, y2, z2, t, **faces):
    return {'from': [x1, y1, z1], 'to': [x2, y2, z2],
            'faces': {f: {'texture': '#' + faces.get(f, t), 'uv': [0, 0, 16, 16]} for f in ('north', 'south', 'east', 'west', 'up', 'down')}}

def model(name, elements, particle='wood'):
    used = {face['texture'][1:] for e in elements for face in e['faces'].values()}
    textures = {t: 'maintech:block/' + t for t in used}
    textures['particle'] = 'maintech:block/' + particle
    dump(f'{A}/models/block/{name}.json', {'ambientocclusion': False, 'textures': textures, 'elements': elements})
    return 'maintech:block/' + name

dump(A + '/models/block/empty.json', {'textures': {'particle': 'maintech:block/wood'}, 'elements': []})

ROT = {'north': 0, 'east': 90, 'south': 180, 'west': 270}
# tier: левый и правый край стола, центр, главная часть
TIERS = {'retro': (0, 16, 8, 0), 'mid': (-16, 16, 0, 1), 'gaming': (-16, 32, 8, 1)}

def desk(tier):
    left, right, c, main = TIERS[tier]
    top, leg = {'retro': ('wood', 'wood'), 'mid': ('dark', 'metal'), 'gaming': ('black', 'black')}[tier]
    base = [box(left, 11, 0, right, 12, 16, top)]
    base += [box(x, 0, z, x + 1, 11, z + 1, leg) for x in (left, right - 1) for z in (0.5, 14.5)]
    base.append(box(left + 1, 6, 15, right - 1, 9, 15.5, leg))
    if tier == 'retro': base.append(box(left, 9.5, 0, right, 11, 0.5, 'wood'))
    if tier == 'gaming':
        base += [box(left, 11.2, -0.1, right, 11.7, 0, 'rgb'), box(left - 0.0, 2, 14.4, left + 0.2, 11, 14.6, 'rgb'),
                 box(right - 0.2, 2, 14.4, right, 11, 14.6, 'rgb')]
    parts = {'': base}

    # системный блок под столом, справа от сидящего (меньшие x)
    tx = left + 1.2
    w, h = {'retro': (3, 7.5), 'mid': (3.6, 8), 'gaming': (5, 9.5)}[tier]
    body = 'white' if tier == 'retro' else 'black'
    tower = [box(tx, 0, 5, tx + w, h, 13, body, north='front_' + tier)]
    if tier == 'gaming': tower.append(box(tx + w, 1, 6, tx + w + 0.05, h - 1, 12, 'rgb'))
    tower.append(box(tx + w / 2, 1, 13, tx + w / 2 + 0.3, 1.3, 15.6, 'cable'))
    parts['tower'] = tower

    # монитор: квадратный толстый, обычный, широкий
    mw, mh, depth = {'retro': (8, 6.4, 3), 'mid': (11, 6.6, 1), 'gaming': (22, 9, 0.7)}[tier]
    frame = 'white' if tier == 'retro' else 'black'
    edge = {'retro': 0.8, 'mid': 0.45, 'gaming': 0.25}[tier]
    def monitor(screen_tex):
        e = [box(c - 2, 12, 11, c + 2, 12.4, 14.5, frame), box(c - 0.6, 12.4, 13, c + 0.6, 14, 13.8, frame),
             box(c - mw / 2, 13.6, 12, c + mw / 2, 13.6 + mh, 12 + depth, frame),
             box(c - mw / 2 + edge, 13.6 + edge, 11.95, c + mw / 2 - edge, 13.6 + mh - edge, 12, 'black', north=screen_tex),
             box(c - 0.15, 12.1, 14.5, c + 0.15, 12.4, 15.8, 'cable'), box(c - 0.15, 2, 15.6, c + 0.15, 12.4, 15.9, 'cable')]
        if tier == 'gaming': e.append(box(c - mw / 2 + 1, 13.5, 12.2, c + mw / 2 - 1, 13.6, 12.5, 'rgb'))
        return e
    parts['monitor'] = monitor('screen_off')
    parts['monitor_on'] = monitor('screen_' + tier)

    kw = {'retro': 8, 'mid': 9, 'gaming': 11}[tier]
    keys = {'retro': 'keys_white', 'mid': 'keys_black', 'gaming': 'keys_rgb'}[tier]
    parts['keyboard'] = [box(c - kw / 2 + 1, 12, 2.5, c + kw / 2 + 1, 12.6, 6.5, frame, up=keys),
                         box(c + 1, 12, 6.5, c + 1.25, 12.2, 15.8, 'cable')]
    mx = c - kw / 2 - 1.6
    mouse = [box(mx, 12, 3, mx + 1.5, 12.8, 5.4, frame), box(mx + 0.65, 12.8, 3.3, mx + 0.85, 13, 4, 'grey'),
             box(mx + 0.65, 12, 5.4, mx + 0.85, 12.2, 15.8, 'cable')]
    if tier == 'gaming': mouse.append(box(mx - 0.1, 12, 3.2, mx + 1.6, 12.15, 5.2, 'rgb'))
    parts['mouse'] = mouse

    sw, sh = {'retro': (2.2, 3.4), 'mid': (2.6, 4.2), 'gaming': (3.4, 6.2)}[tier]
    cone = 'cone_white' if tier == 'retro' else 'cone'
    edges = (left + 0.4, right - 0.4 - sw)
    if tier == 'retro': edges = (0.1, 16 - 0.1 - sw)
    speakers = [box(x, 12, 10, x + sw, 12 + sh, 12.8, frame, north=cone) for x in edges]
    if tier == 'gaming': speakers += [box(x, 12.2, 9.9, x + sw, 12.5, 10, 'rgb') for x in edges]
    parts['speakers'] = speakers

    if tier == 'gaming':
        hx = right - 9
        parts['headphones'] = [box(hx + 1.5, 12, 7, hx + 4.5, 12.4, 10, 'black'), box(hx + 2.7, 12.4, 8.2, hx + 3.3, 17.5, 8.8, 'metal'),
                               box(hx + 0.8, 17.5, 8, hx + 5.2, 18.2, 9, 'black'), box(hx + 0.6, 14.4, 7.4, hx + 1.8, 17.5, 9.6, 'black', west='rgb'),
                               box(hx + 4.2, 14.4, 7.4, hx + 5.4, 17.5, 9.6, 'black', east='rgb')]

    refs = {k: model(f'desk_{tier}_{k or "base"}', v, top) for k, v in parts.items()}
    multipart = []
    for facing, y in ROT.items():
        def part(ref, **when):
            apply = {'model': ref, 'y': y} if y else {'model': ref}
            multipart.append({'when': {'facing': facing, 'part': str(main), **when}, 'apply': apply})
        part(refs[''])
        for k in ('tower', 'keyboard', 'mouse', 'speakers', 'headphones'):
            if k in refs: part(refs[k], **{k: 'true'})
        part(refs['monitor'], monitor='true', powered='false')
        part(refs['monitor_on'], monitor='true', powered='true')
        for other in range(3):
            if other != main: multipart.append({'when': {'facing': facing, 'part': str(other)}, 'apply': {'model': 'maintech:block/empty'}})
    dump(f'{A}/blockstates/desk_{tier}.json', {'multipart': multipart})
    display = [e for k, v in parts.items() if k not in ('monitor', 'tower') for e in v] + parts['monitor_on'] + parts['tower']
    s = {'retro': 0.6, 'mid': 0.38, 'gaming': 0.27}[tier]
    dump(f'{A}/models/item/desk_{tier}.json', {'parent': model(f'desk_{tier}_item', display, top), 'display': {
        'gui': {'rotation': [25, 200, 0], 'translation': [0, -1, 0], 'scale': [s, s, s]},
        'ground': {'scale': [0.25, 0.25, 0.25], 'translation': [0, 2, 0]},
        'firstperson_righthand': {'rotation': [0, 200, 0], 'scale': [0.25, 0.25, 0.25]},
        'thirdperson_righthand': {'rotation': [60, 200, 0], 'scale': [0.2, 0.2, 0.2]}}})

def chair(tier):
    if tier == 'retro':   # старое деревянное с обивкой
        e = [box(x, 0, z, x + 1.2, 7, z + 1.2, 'wood') for x in (3.5, 11.3) for z in (3.5, 11.3)]
        e += [box(3.3, 7, 3.3, 12.7, 8.2, 12.7, 'wood', up='fabric'), box(3.5, 8.2, 11.6, 4.7, 18, 12.6, 'wood'),
              box(11.3, 8.2, 11.6, 12.5, 18, 12.6, 'wood'), box(4.7, 12, 11.8, 11.3, 14, 12.4, 'wood'), box(4.7, 15.5, 11.8, 11.3, 17.8, 12.4, 'wood')]
    else:
        e = [box(3, 0.5, 7.2, 13, 1.5, 8.8, 'metal'), box(7.2, 0.5, 3, 8.8, 1.5, 13, 'metal'), box(7.2, 1.5, 7.2, 8.8, 6.5, 8.8, 'metal')]
        e += [box(x, 0, z, x + 1.4, 1, z + 1.4, 'black') for x, z in ((2.6, 7.3), (12, 7.3), (7.3, 2.6), (7.3, 12))]
        if tier == 'mid':
            e += [box(3, 6.5, 3, 13, 8.2, 13, 'dark'), box(7, 8, 12.2, 9, 11, 13.2, 'metal'), box(3.5, 10.5, 12, 12.5, 19, 13.4, 'dark')]
            e += [box(x, 8.2, 6, x + 1, 11, 7, 'black') for x in (2.2, 12.8)] + [box(x, 11, 4, x + 1.4, 11.8, 11, 'black') for x in (2, 12.6)]
        else:
            e += [box(2.8, 6.5, 2.8, 13.2, 8.6, 13.2, 'black', up='red'), box(3.4, 8.6, 11.8, 12.6, 23, 13.8, 'black', north='red'),
                  box(2.4, 10, 11, 3.8, 19, 13.4, 'black'), box(12.2, 10, 11, 13.6, 19, 13.4, 'black'),
                  box(5, 20, 11, 11, 22.5, 11.8, 'black'), box(5.6, 9.5, 11.2, 10.4, 12, 11.8, 'black'),
                  box(3.4, 23, 12.4, 12.6, 23.4, 13.2, 'rgb')]
            e += [box(x, 8.6, 6, x + 1, 11, 7, 'metal') for x in (2, 13)] + [box(x, 11, 4, x + 1.6, 12, 11, 'black') for x in (1.7, 12.7)]
    ref = model(f'chair_{tier}', e, 'black')
    dump(f'{A}/blockstates/chair_{tier}.json', {'variants': {f'facing={f}': ({'model': ref, 'y': y} if y else {'model': ref}) for f, y in ROT.items()}})
    dump(f'{A}/models/item/chair_{tier}.json', {'parent': ref, 'display': {
        'gui': {'rotation': [25, 140, 0], 'translation': [0, -2, 0], 'scale': [0.55, 0.55, 0.55]},
        'ground': {'scale': [0.35, 0.35, 0.35]}, 'firstperson_righthand': {'rotation': [0, 135, 0], 'scale': [0.35, 0.35, 0.35]},
        'thirdperson_righthand': {'rotation': [60, 135, 0], 'scale': [0.3, 0.3, 0.3]}}})

# значки комплектующих
LIGHT = {'retro': (218, 214, 200), 'mid': (52, 52, 60), 'gaming': (26, 26, 34)}
ACCENT = {'retro': (150, 140, 110), 'mid': (70, 140, 230), 'gaming': (240, 50, 190)}
def icon(tier, part):
    im = Image.new('RGBA', (32, 32))
    d = ImageDraw.Draw(im)
    b, a, o = LIGHT[tier], ACCENT[tier], (10, 10, 12)
    def r(*xy, fill=b): d.rectangle(xy, fill=fill, outline=o)
    if part == 'case': r(9, 2, 23, 30); r(12, 5, 20, 8, fill=a); d.ellipse([14, 13, 18, 17], fill=a)
    elif part == 'motherboard':
        r(3, 3, 29, 29, fill={'retro': (70, 130, 60), 'mid': (30, 80, 60), 'gaming': (24, 24, 30)}[tier]); r(9, 8, 17, 16, fill=(190, 190, 195))
        for x in (20, 23): r(x, 6, x + 1, 24, fill=a)
        r(7, 21, 17, 23, fill=(210, 180, 70))
    elif part == 'cpu':
        r(7, 7, 25, 25, fill=(190, 192, 198)); r(11, 11, 21, 21, fill=a)
        for i in range(9, 24, 4):
            for xy in ((i, 3, i + 1, 6), (i, 26, i + 1, 29), (3, i, 6, i + 1), (26, i, 29, i + 1)): d.rectangle(xy, fill=(220, 180, 60))
    elif part == 'gpu':
        r(2, 9, 30, 22)
        for x in ({'retro': (16,), 'mid': (10, 21), 'gaming': (8, 16, 24)}[tier]): d.ellipse([x - 4, 11, x + 3, 20], fill=o, outline=a)
        r(5, 23, 20, 25, fill=(220, 180, 60))
    elif part == 'ram':
        for y in ((12,) if tier == 'retro' else (8, 18) if tier == 'mid' else (4, 13, 22)):
            r(3, y, 29, y + 6, fill=a); [d.rectangle([x, y + 2, x + 2, y + 4], fill=o) for x in range(6, 26, 5)]
    elif part == 'storage':
        if tier == 'retro': r(5, 4, 27, 28, fill=(170, 170, 175)); d.ellipse([8, 7, 24, 23], fill=(215, 218, 225), outline=o); d.line([(23, 25), (16, 15)], fill=o, width=2)
        elif tier == 'mid': r(6, 5, 26, 27); r(9, 9, 23, 17, fill=a)
        else: r(3, 12, 29, 20); r(8, 14, 16, 18, fill=a); r(19, 14, 24, 18, fill=(60, 210, 220))
    elif part == 'psu': r(4, 7, 28, 25); d.ellipse([9, 9, 23, 23], fill=o, outline=a); d.ellipse([14, 14, 18, 18], fill=a)
    elif part == 'cooler':
        for x in range(6, 27, 3): d.line([(x, 4), (x, 28)], fill=(170, 175, 185), width=2)
        d.ellipse([8, 8, 24, 24], fill=o, outline=a)
        for k in range(5): d.line([(16, 16), (16 + 7 * math.cos(k * 1.256), 16 + 7 * math.sin(k * 1.256))], fill=a, width=2)
    elif part == 'monitor':
        x1, x2 = {'retro': (6, 26), 'mid': (3, 29), 'gaming': (0, 31)}[tier]
        r(x1, 5, x2, 23); r(x1 + 2, 7, x2 - 2, 21, fill=a); r(13, 24, 19, 27); r(9, 27, 23, 29)
    elif part == 'keyboard':
        r(2, 10, 30, 23)
        for y in (12, 16, 20):
            for x in range(4, 28, 3): d.rectangle([x, y, x + 1, y + 1], fill=hue_rgb(x / 30) if tier == 'gaming' else (250, 248, 240) if tier == 'retro' else (110, 110, 120))
    elif part == 'mouse': d.ellipse([9, 5, 23, 28], fill=b, outline=o); d.line([(16, 5), (16, 14)], fill=o); r(15, 8, 17, 12, fill=a)
    elif part == 'speakers':
        for x in (3, 19): r(x, 6, x + 10, 27); d.ellipse([x + 2, 15, x + 8, 23], fill=o, outline=a); d.ellipse([x + 3, 8, x + 7, 12], fill=o)
    else: d.arc([6, 4, 26, 28], 180, 360, fill=b, width=4); r(4, 15, 11, 27); r(21, 15, 28, 27); r(6, 18, 9, 24, fill=a); r(23, 18, 26, 24, fill=a)
    im.save(f'{A}/textures/item/pc_{tier}_{part}.png')

def hue_rgb(h): return hue(h)[:3]

NAMES = {'case': ('Корпус', 'Case'), 'motherboard': ('Материнская плата', 'Motherboard'), 'cpu': ('Процессор', 'CPU'),
         'gpu': ('Видеокарта', 'Graphics card'), 'ram': ('Оперативная память', 'RAM'), 'storage': ('Накопитель', 'Storage'),
         'psu': ('Блок питания', 'Power supply'), 'cooler': ('Охлаждение', 'Cooler'), 'monitor': ('Монитор', 'Monitor'),
         'keyboard': ('Клавиатура', 'Keyboard'), 'mouse': ('Мышь', 'Mouse'), 'speakers': ('Колонки', 'Speakers'), 'headphones': ('Наушники', 'Headphones')}
INGREDIENT = {'case': 'iron_bars', 'motherboard': 'green_dye', 'cpu': 'quartz', 'gpu': 'redstone_block', 'ram': 'gold_nugget',
              'storage': 'paper', 'psu': 'coal', 'cooler': 'snowball', 'monitor': 'glass', 'keyboard': 'stone_button',
              'mouse': 'string', 'speakers': 'note_block', 'headphones': 'white_wool'}
MATERIAL = {'retro': 'copper_ingot', 'mid': 'iron_ingot', 'gaming': 'diamond'}

def recipe(name, *items):
    dump(f'{D}/recipes/{name}.json', {'type': 'minecraft:crafting_shapeless', 'category': 'misc',
         'ingredients': [{'item': 'minecraft:' + i} for i in items], 'result': {'item': 'maintech:' + name}})

ru = json.load(open(A + '/lang/ru_ru.json', encoding='utf-8'))
en = json.load(open(A + '/lang/en_us.json', encoding='utf-8'))
for tier, year in (('retro', 2009), ('mid', 2015), ('gaming', 2026)):
    desk(tier); chair(tier)
    for kind, r_name, e_name in (('desk', 'Компьютерный стол', 'Computer desk'), ('chair', 'Кресло', 'Chair')):
        ru[f'block.maintech.{kind}_{tier}'] = f'{r_name} {year}'
        en[f'block.maintech.{kind}_{tier}'] = f'{e_name} {year}'
    recipe(f'desk_{tier}', MATERIAL[tier], 'oak_slab', 'oak_slab')
    recipe(f'chair_{tier}', MATERIAL[tier], 'oak_stairs', 'white_wool')
    for part, (r_name, e_name) in NAMES.items():
        if part == 'headphones' and tier != 'gaming': continue
        icon(tier, part)
        dump(f'{A}/models/item/pc_{tier}_{part}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'maintech:item/pc_{tier}_{part}'}})
        recipe(f'pc_{tier}_{part}', MATERIAL[tier], INGREDIENT[part])
        ru[f'item.maintech.pc_{tier}_{part}'] = f'{r_name} {year}'
        en[f'item.maintech.pc_{tier}_{part}'] = f'{e_name} {year}'
dump(A + '/lang/ru_ru.json', ru)
dump(A + '/lang/en_us.json', en)

# три разных системных сигнала
RATE = 44100
sounds = json.load(open(A + '/sounds.json'))
for tier, notes, step in (('retro', (392, 523, 659, 784), 0.22), ('mid', (523, 784, 1046), 0.18), ('gaming', (440, 554, 659, 880, 1108), 0.11)):
    total = int(RATE * (step * len(notes) + 0.9))
    buf = [0.0] * total
    for i, f in enumerate(notes):
        start, n = int(i * step * RATE), int(0.9 * RATE)
        for k in range(min(n, total - start)):
            buf[start + k] += 0.22 * min(1, k / 800) * (1 - k / n) ** 2 * math.sin(2 * math.pi * f * k / RATE)
    with tempfile.TemporaryDirectory() as tmp:
        with wave.open(tmp + '/s.wav', 'wb') as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(RATE)
            w.writeframes(b''.join(struct.pack('<h', int(max(-1, min(1, v)) * 30000)) for v in buf))
        subprocess.run(['ffmpeg', '-loglevel', 'error', '-y', '-i', tmp + '/s.wav', '-c:a', 'libvorbis', f'{A}/sounds/boot_{tier}.ogg'], check=True)
    sounds[f'boot_{tier}'] = {'sounds': [f'maintech:boot_{tier}']}
dump(A + '/sounds.json', sounds)
