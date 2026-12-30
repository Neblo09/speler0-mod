"""Tekent alle textures van de mod (eigen ontwerp)."""
import sys, numpy as np
from PIL import Image
OUT = sys.argv[1]; rng = np.random.default_rng(4)
def new(w, h): return np.zeros((h, w, 4), np.uint8)
def rect(a, x, y, w, h, c, noise=6):
    n = rng.integers(-noise, noise+1, (h, w, 1)) if noise else 0
    a[y:y+h, x:x+w, :3] = np.clip(np.array(c)+n, 0, 255); a[y:y+h, x:x+w, 3] = 255
def px(a, c, *pts):
    for x, y in pts: a[y, x] = (*c, 255)
def box(a, u, v, w, h, d, c, noise=6, shade=True):
    """kleurt een Minecraft-kubus in: boven, onder, rechts, voor, links, achter"""
    c = np.array(c); s = (lambda k: np.clip(c*k, 0, 255).astype(int)) if shade else (lambda k: c)
    rect(a, u+d, v, w, d, s(1.08), noise); rect(a, u+d+w, v, w, d, s(.6), noise)
    rect(a, u, v+d, d, h, s(.88), noise); rect(a, u+d, v+d, w, h, s(1), noise)
    rect(a, u+d+w, v+d, d, h, s(.88), noise); rect(a, u+2*d+w, v+d, w, h, s(.8), noise)
SKIN=(168,150,136); GREY=(74,76,88); BLOOD=(110,14,16); DARK=(18,12,14); TEAL=(38,92,96); GOLD=(196,158,62); PANTS=(44,42,50)
a = new(128, 128)
# hoofd 8x7x8 op (0,0), gezicht = x 8..15, y 8..14
box(a, 0, 0, 8, 7, 8, SKIN, 5)
rect(a, 16, 0, 8, 8, (60,10,14), 5)                      # gehemelte
for x in range(16, 24, 2): px(a, (214,206,178), (x, 0), (x, 7))
px(a, (120,104,96), *[(x, 10) for x in range(9, 15)])     # zware wenkbrauw
rect(a, 9, 11, 2, 2, DARK, 2); rect(a, 13, 11, 2, 2, DARK, 2)  # holle ogen
px(a, (98,82,84), (8,11),(11,11),(12,11),(15,11),(8,12),(15,12),(9,13),(14,13))
px(a, (128,110,108), (10,13),(13,13)); px(a, (70,20,22), (9,14),(14,14))   # doorgelopen tranen
# kaak 8x3x8 op (0,16): voorkant x 8..15, y 24..26
box(a, 0, 16, 8, 3, 8, (156,138,126), 5)
rect(a, 8, 16, 8, 8, (54,8,12), 5)                       # tong/keel
for x in range(8, 16, 2): px(a, (214,206,178), (x, 23), (x, 22))
px(a, (60,24,26), *[(x, 24) for x in range(7, 17)])       # mondlijn
for x in (8, 10, 12, 14): px(a, (28,22,24), (x, 24), (x, 25)); 
for x in (9, 11, 13, 15): px(a, (28,22,24), (x, 14))      # hechtingen
box(a, 24, 0, 2, 4, 2, (150,128,114), 4)                  # neus
# losse tanden (boven en onder)
for x in range(80, 88):
    px(a, (214,206,178), (x, 0), (x, 5));
    if x % 2: px(a, (190,180,150), (x, 1), (x, 4))
a[0:2, 88:96] = a[0:2, 80:88]; a[4:6, 88:96] = a[4:6, 80:88]
# feesthoed
def dots(u, v, w, h):
    for y in range(v, v+h):
        for x in range(u, u+w):
            if a[y, x, 3] and (x*3+y*5) % 11 == 0: a[y, x, :3] = [(196,158,62),(178,72,92),(206,200,188)][(x+y) % 3]
box(a, 32, 0, 6, 2, 6, TEAL); dots(32, 0, 24, 8)
box(a, 32, 8, 4, 3, 4, TEAL); dots(32, 8, 16, 7)
box(a, 48, 8, 2, 3, 2, TEAL); box(a, 56, 8, 2, 2, 2, GOLD)
# lijf en feestjasje
box(a, 0, 28, 8, 12, 6, (150,146,136)); box(a, 28, 28, 8, 12, 6, GREY)
for y in range(34, 46):                                   # wit overhemd in het midden
    w = 1 if y > 38 else 2
    for x in range(38-w, 38+w): px(a, (176,170,154), (x, y))
px(a, GOLD, (39,40),(39,43))
for (x, y) in [(29,38),(31,43),(35,45),(41,35),(43,44),(46,39),(50,36),(53,42),(34,36),(58,38)]:  # oude confetti
    if x < 56: px(a, [(178,72,92),(196,158,62),(94,150,140)][(x+y) % 3], (x, y))
px(a, BLOOD, (35,41),(36,42),(36,43),(41,41),(41,42)); 
box(a, 64, 0, 4, 2, 1, (140,34,48)); px(a, (92,18,30), (66,1),(67,2))    # strik
# armen 3x14x3 en benen 4x12x4
for u in (56, 70):
    box(a, u, 28, 3, 14, 3, GREY); rect(a, u, 42, 12, 3, SKIN, 5); rect(a, u, 41, 12, 1, (176,170,154), 3); rect(a, u+6, 28, 3, 3, SKIN, 5)
for u in (0, 16):
    box(a, u, 48, 4, 12, 4, PANTS); rect(a, u, 61, 16, 3, (24,20,22), 3); rect(a, u+8, 48, 4, 4, (24,20,22), 3)
def balloon(a, u, v, w, h, d):
    R = (196,18,22); box(a, u, v, w, h, d, R, 3)
    for fx in (u, u+d, u+d+w, u+2*d+w):
        ww = d if fx in (u, u+d+w) else w
        for y in range(h):
            k = 1.12-.45*(y/h); a[v+d+y, fx:fx+ww, :3] = np.clip(np.array(R)*k+rng.integers(-3, 4, (ww, 1)), 0, 255)
        rect(a, fx+ww-4, v+d+2, 2, 1, (250,180,176), 2); rect(a, fx+ww-3, v+d+3, 1, 2, (250,150,148), 2)
balloon(a, 64, 64, 10, 12, 10); box(a, 64, 88, 2, 2, 2, (140,12,16)); rect(a, 72, 88, 4, 23, (206,204,198), 5)
Image.fromarray(a).save(f'{OUT}/entity/ballon_villager.png')
e = new(128, 128); px(e, (255,250,235), (10,11), (13,11)); Image.fromarray(e).save(f'{OUT}/entity/ballon_villager_ogen.png')
b = new(64, 64); balloon(b, 0, 0, 10, 12, 10); box(b, 0, 24, 2, 2, 2, (140,12,16)); rect(b, 8, 24, 4, 23, (206,204,198), 5)
Image.fromarray(b).save(f'{OUT}/entity/ballon.png')
# laag over de gewone villager: ogen die net niet kloppen
s = new(64, 64); rect(s, 9, 12, 2, 2, (10,8,10), 0); rect(s, 13, 12, 2, 2, (10,8,10), 0); px(s, (235,235,235), (10,12), (13,12))
Image.fromarray(s).save(f'{OUT}/entity/stalker_ogen.png')
# blok
k = new(16, 16)
for y in range(16): k[y, :, :3] = np.clip(np.array((200,18,22))*(1.1-.4*y/16)+rng.integers(-3, 4, (16, 1)), 0, 255)
k[..., 3] = 255; rect(k, 10, 2, 3, 1, (250,180,176), 2); rect(k, 12, 3, 1, 3, (250,150,148), 2); Image.fromarray(k).save(f'{OUT}/block/rode_ballon.png')
rect(k, 0, 0, 16, 16, (206,204,198), 6); Image.fromarray(k).save(f'{OUT}/block/touwtje.png')
# icoon
i = new(16, 16)
for y in range(1, 11):
    w = [0,3,5,6,6,6,6,6,5,4,2][y]
    for x in range(8-w, 8+w): px(i, tuple(int(c*(1.1-.05*y)) for c in (200,20,24)), (x, y))
px(i, (252,190,186), (10,3),(11,4)); px(i, (140,12,16), (7,11),(8,11)); px(i, (206,204,198), (8,12),(7,13),(7,14),(8,15))
Image.fromarray(i).save(f'{OUT}/item/rode_ballon.png')
