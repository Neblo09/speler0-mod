"""Huid van het monster (kleuren uit de thumbnail), gloed en bloedteksten. Gebruik: kunst.py <thumbnail> <assets-map>"""
import sys, os, json, numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter
bron, uit = sys.argv[1:3]
os.makedirs(uit+'/textures/entity', exist_ok=True); os.makedirs(uit+'/textures/block', exist_ok=True)
rng = np.random.default_rng(7)
a = np.array(Image.open(bron).convert('RGB')).astype(float)
def pal(x0, y0, x1, y1, n=60):
    p = a[y0:y1, x0:x1].reshape(-1, 3); p = p[rng.integers(0, len(p), 4000)]
    p = p[(p[:, 0] > p[:, 1]*1.25) & (p[:, 2] > p[:, 1]*.8)]  # alleen huid
    return p[rng.integers(0, len(p), n)]
huid = np.vstack([pal(1750, 1130, 1900, 1250), pal(1580, 950, 1700, 1020), pal(1150, 980, 1560, 1120)]); rood = pal(1950, 1260, 2150, 1400)
N = 256
# vlekken: grove ruis kiest donker/licht, fijne ruis de pixel
def ruis(s):
    r = rng.random((N//s+2, N//s+2)); return np.array(Image.fromarray((r*255).astype('uint8')).resize((N, N), Image.BICUBIC)).astype(float)/255
n = .5*ruis(12)+.3*ruis(5)+.35*rng.random((N, N)); n = (n-n.min())/(n.max()-n.min())
h = huid[np.argsort(huid.sum(1))]; im = h[np.clip((n*len(h)).astype(int), 0, len(h)-1)]*.92
# rode aderen
ad = np.abs(ruis(16)-.5)+np.abs(ruis(7)-.5)*.5; m = ad < .10
im[m] = rood[rng.integers(0, len(rood), m.sum())]
gloed = np.zeros((N, N, 4)); g = ad < .03; gloed[g] = [105, 4, 12, 255]
def vak(x, y, w, hh, kl, v=14):
    im[y:y+hh, x:x+w] = np.clip(np.array(kl)+rng.normal(0, v, (hh, w, 1)), 0, 255); gloed[y:y+hh, x:x+w] = 0
vak(192, 0, 64, 24, (164, 112, 130), 12)      # nagels
vak(192, 24, 64, 24, (226, 214, 180), 12)     # tanden
im[40:48, 192:256] = np.clip(np.array((150, 60, 50))+rng.normal(0, 20, (8, 64, 1)), 0, 255)
vak(192, 48, 64, 40, (54, 6, 14), 8)          # mond
vak(192, 88, 64, 24, (8, 2, 5), 2)            # oogkas
vak(192, 112, 32, 16, (250, 244, 225), 3); gloed[112:128, 192:224] = [255, 246, 220, 255]   # oog
vak(192, 128, 64, 40, (118, 80, 40), 10)      # planken
for y in range(128, 168, 4): im[y, 192:256] *= .6
vak(192, 168, 64, 40, (122, 122, 124), 16)    # steen
im = np.clip(im, 0, 255).astype('uint8')
Image.fromarray(im).save(uit+'/textures/entity/eter.png'); Image.fromarray(gloed.astype('uint8'), 'RGBA').save(uit+'/textures/entity/eter_gloed.png')
# bloed over de villager heen (64x64, zelfde indeling als de gewone villager)
b = np.zeros((64, 64, 4), 'uint8')
for _ in range(34):
    x, y, r = rng.integers(0, 64), rng.integers(0, 58), rng.integers(1, 4)
    for dx in range(-r, r+1):
        for dy in range(-r, r+3):
            if dx*dx+min(dy, 0)**2 <= r*r*rng.uniform(.4, 1.1) and 0 <= x+dx < 64 and 0 <= y+dy < 64: b[y+dy, x+dx] = [rng.integers(85, 130), 4, 8, 255]
b[14:16, 9:11] = b[14:16, 13:15] = [20, 6, 6, 255]  # dode ogen
Image.fromarray(b, 'RGBA').save(uit+'/textures/entity/bloed.png')

# met de vinger geschreven bloedteksten
F = '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'
def tekst(naam, regels, maat):
    W = 128; im = Image.new('L', (W, W), 0); y = (W-len(regels)*(maat+5))//2-4
    for r in regels:
        f = ImageFont.truetype(F, maat); br = sum(f.getlength(c)+1 for c in r); x = (W-br)/2
        for c in r:
            g = Image.new('L', (maat*2, maat*2), 0); ImageDraw.Draw(g).text((maat//2, maat//3), c, 255, font=f)
            g = g.rotate(rng.uniform(-11, 11), Image.BICUBIC); im.paste(255, (int(x)-maat//2, int(y+rng.uniform(-3, 3))-maat//3), g); x += f.getlength(c)+1
        y += maat+5
    z = np.array(im.filter(ImageFilter.GaussianBlur(.9))).astype(float)+rng.normal(0, 42, (W, W)); v = z > 105
    for x in range(W):  # druipers
        ys = np.where(v[:, x])[0]
        if len(ys) and rng.random() < .16:
            e = ys[rng.integers(0, len(ys))] if rng.random() < .5 else ys[-1]
            v[e:min(W, e+rng.integers(5, 26)), x] = True
    o = np.zeros((W, W, 4), 'uint8'); k = rng.integers(0, 45, (W, W)); o[..., 0] = 110+k; o[..., 1] = 2; o[..., 2] = 6; o[..., 3] = v*255
    Image.fromarray(o, 'RGBA').save(f'{uit}/textures/block/{naam}.png')
T = [('huizen', ['HIJ EET', 'DE', 'HUIZEN'], 25), ('stil', ['STIL'], 40), ('deuren', ['HIJ HOORT', 'DEUREN'], 18), ('hoort', ['HIJ HOORT', 'JOU'], 19),
     ('honger', ['HONGER'], 26), ('boven', ['KIJK NIET', 'OMHOOG'], 20), ('leave', ['LEAVE', 'NU HET', 'NOG KAN'], 21), ('terug', ['TE LAAT'], 26)]
for t in T: tekst(*t)
# hand van bloed
im = Image.new('L', (128, 128), 0); d = ImageDraw.Draw(im); d.ellipse((40, 62, 88, 112), fill=255)
for x0, y0, x1, y1 in [(48, 72, 34, 30), (58, 66, 53, 16), (70, 66, 74, 16), (80, 72, 94, 30), (46, 92, 18, 70)]: d.line((x0, y0, x1, y1), fill=255, width=12); d.ellipse((x1-6, y1-6, x1+6, y1+6), fill=255)
z = np.array(im).astype(float)*.75+rng.normal(0, 70, (128, 128)); z = np.array(Image.fromarray(np.clip(z, 0, 255).astype('uint8')).filter(ImageFilter.GaussianBlur(1))); o = np.zeros((128, 128, 4), 'uint8')
o[..., 0] = 105+rng.integers(0, 45, (128, 128)); o[..., 2] = 6; o[..., 3] = (z > 115)*255
for x in range(40, 90, 7): o[100:100+rng.integers(8, 27), x:x+2, 3] = 255
Image.fromarray(o, 'RGBA').save(uit+'/textures/block/hand.png')
namen = [t[0] for t in T]+['hand']
# letters als echte vlakjes in het model: werkt altijd, ook zonder doorzichtige laag
G = 96; os.makedirs(uit+'/models/block', exist_ok=True)
v = np.zeros((16, 16, 3), 'uint8'); k = rng.integers(0, 50, (16, 16)); v[..., 0] = 96+k; v[..., 1] = 2; v[..., 2] = 7
Image.fromarray(v).save(uit+'/textures/block/bloed.png')
for n_ in namen:
    pad = f'{uit}/textures/block/{n_}.png'; m = np.array(Image.open(pad).resize((G, G), Image.BOX))[..., 3] > 105; os.remove(pad)
    el = []; vrij = m.copy()
    for y in range(G):
        for x in range(G):
            if not vrij[y, x]: continue
            w = 1
            while x+w < G and vrij[y, x+w] and w < 16: w += 1
            h = 1
            while y+h < G and vrij[y+h, x:x+w].all() and h < 16: h += 1
            vrij[y:y+h, x:x+w] = False
            s_ = 48/G; x1 = 32-x*s_; x0 = x1-w*s_; y1 = 32-y*s_; y0 = y1-h*s_; u, q = (x % 8), (y % 8)
            el.append({'from': [x0, y0, 15.9], 'to': [x1, y1, 15.9], 'shade': False, 'faces': {'north': {'texture': '#t', 'uv': [u, q, min(16, u+w*s_), min(16, q+h*s_)]}}})
    json.dump({'ambientocclusion': False, 'textures': {'t': 'huizeneter:block/bloed', 'particle': 'huizeneter:block/bloed'}, 'elements': el}, open(f'{uit}/models/block/bloed_{n_}.json', 'w'), separators=(',', ':'))
    print(n_, len(el))
os.makedirs(uit+'/blockstates', exist_ok=True)
json.dump({'variants': {f'facing={f},tekst={i}': {'model': f'huizeneter:block/bloed_{n_}', 'y': r} for i, n_ in enumerate(namen) for f, r in [('north', 0), ('east', 90), ('south', 180), ('west', 270)]}},
          open(uit+'/blockstates/bloed.json', 'w'))
print(namen)
