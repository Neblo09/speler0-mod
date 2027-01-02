"""Alle geluiden zelf gemaakt. Gebruik: geluid.py <map>"""
import numpy as np, subprocess, sys, os, json
from scipy.signal import butter, sosfilt
SR = 44100; OUT = sys.argv[1]; os.makedirs(OUT, exist_ok=True); rng = np.random.default_rng(5)
t = lambda s: np.arange(int(SR*s))/SR
def filt(x, lo=None, hi=None):
    if lo: x = sosfilt(butter(2, lo, 'high', fs=SR, output='sos'), x)
    if hi: x = sosfilt(butter(2, hi, 'low', fs=SR, output='sos'), x)
    return x
def galm(x, s=2., mix=.4):
    n = int(SR*s); ir = filt(rng.normal(size=n)*np.exp(-np.linspace(0, 7, n)), 60, 2800); ir /= np.sqrt((ir**2).sum()); m = len(x)+n
    w = np.fft.irfft(np.fft.rfft(x, m)*np.fft.rfft(ir, m), m); return np.concatenate([x, np.zeros(n)])*(1-mix)+w*mix
def bewaar(naam, x, piek=.92, staart=True):
    x = x/np.abs(x).max()*piek
    if staart: f = min(2000, len(x)//8); x[-f:] *= np.linspace(1, 0, f)
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-f', 'f32le', '-ar', str(SR), '-ac', '1', '-i', '-', '-c:a', 'libvorbis', '-q:a', '4', '-map_metadata', '-1', f'{OUT}/{naam}.ogg'], input=x.astype('<f4').tobytes(), check=True); print(naam, round(len(x)/SR, 1))
ruis = lambda s: rng.normal(size=int(SR*s))
zwaai = lambda f: np.sin(2*np.pi*np.cumsum(f)/SR)
def stap():
    x = t(1.6); b = zwaai(95*np.exp(-x*9)+34)*np.exp(-x*3.4)*1.6; k = filt(ruis(1.6), 60, 900)*np.exp(-x*9)*1.1; puin = filt(ruis(1.6), 900, 5000)*np.exp(-x*5)*(rng.random(len(x)) > .985)*3
    return np.tanh(1.8*(b+k+filt(puin, None, 4000)))
bewaar('stap', galm(stap(), 2.2, .35))
def splinters(s, n, lo=300, hi=3800):
    y = np.zeros(int(SR*(s+.4)))
    for _ in range(n):
        d = rng.uniform(.02, .13); q = filt(ruis(d), lo*rng.uniform(.6, 1.6), hi*rng.uniform(.5, 1))*np.exp(-t(d)*rng.uniform(25, 90)); a = int(rng.uniform(0, s)*SR); y[a:a+len(q)] += q*rng.uniform(.3, 1.4)
    return y
def kreun(s, f0, f1):
    x = t(s); f = np.linspace(f0, f1, len(x))*(1+.05*np.sin(2*np.pi*5*x)+.04*filt(ruis(s), None, 12)*20); return filt(np.sign(zwaai(f))*(.5+.5*np.sin(2*np.pi*f0/3*x)), 120, 1500)
x = splinters(2.6, 190); k = kreun(2.6, 70, 130); x[:len(k)] += k*.5; r = filt(ruis(3.0), 30, 200); x[:len(r)] += r[:len(x)]*1.2*np.linspace(1, .2, len(r))[:len(x)]; bewaar('losrukken', galm(np.tanh(1.4*x), 1.6, .25))
y = stap(); z = splinters(1.8, 260); n = max(len(y), len(z)); q = np.zeros(n); q[:len(y)] += y*1.5; q[:len(z)] += z; bewaar('inslag', galm(np.tanh(1.5*q), 2.6, .35))
# kauwen: krak ... krak-krak ... slik
x = np.zeros(int(SR*3.2))
for at, g in [(.05, 1), (.75, .8), (1.3, 1), (1.75, .7), (2.3, .9)]:
    s = splinters(.16, 26)*g; a = int(at*SR); x[a:a+len(s)] += s[:len(x)-a]; m = filt(ruis(.3), 80, 600)*np.sin(np.pi*t(.3)/.3)*.5; a += int(.18*SR); x[a:a+len(m)] += m
bewaar('kauwen', galm(x, 1.2, .25))
def stem(s, f, vorm, ruw):
    x = t(s); ph = np.cumsum(f)/SR; src = sum(np.sin(2*np.pi*ph*k+.6*np.sin(2*np.pi*ph*.5))/k**.8 for k in range(1, 22)); src *= 1+ruw*np.sin(2*np.pi*ph*.5)+ruw*.6*filt(ruis(s), None, 60)*12
    return sum(filt(src, c*.75, c*1.3)*g for c, g in vorm)
s = 3.4; x = t(s); f = 62+55*np.sin(np.pi*np.minimum(1, x/1.1))**2*np.exp(-x*.5)+6*np.sin(2*np.pi*6*x); y = stem(s, f, [(260, 1), (620, .8), (1400, .5), (2700, .3)], .7)+filt(ruis(s), 400, 5000)*.22
bewaar('brul', galm(np.tanh(2.2*y/np.abs(y).max()*1.5)*np.minimum(1, x*9)*np.exp(-np.maximum(0, x-2.1)*2.6), 3, .35), .97)
s = 3.6; x = t(s); e = np.sin(np.pi*np.minimum(1, x/1.5))**1.5*(x < 1.5)*.7+np.sin(np.pi*np.clip((x-1.8)/1.7, 0, 1))**1.2; bewaar('adem', galm((filt(ruis(s), 90, 900)+.5*stem(s, 38+3*np.sin(x*9), [(180, 1), (420, .5)], .8)*.25)*e, 2.2, .4), .8)
# nek: snelle droge kraak
x = np.zeros(int(SR*.9))
for i in range(13): a = int((.02+.021*i+rng.uniform(0, .006))*SR); q = filt(ruis(.05), 700, 6000)*np.exp(-t(.05)*90)*(1.3-.05*i); x[a:a+len(q)] += q
b = zwaai(180*np.exp(-t(.9)*12)+40)*np.exp(-t(.9)*7); bewaar('nek', galm(np.tanh(2*x)+.5*b, 1.8, .3))
x = t(3.0); e = np.sin(np.pi*x/3)**2; bewaar('suis', (filt(ruis(3.0), 60, 1000)*e+.7*zwaai(34+22*e)*e), .9)
# spanning: lage drone
s = 14; x = t(s+2); d = sum(a*np.sin(2*np.pi*f*x+2.2*np.sin(2*np.pi*r*x)) for f, a, r in [(36, 1, .06), (38.4, .9, .09), (54.6, .5, .13), (77, .28, .07)])+filt(ruis(s+2), 120, 520)*(.5+.5*np.sin(2*np.pi*x/7))*1.1
d *= np.minimum(1, x/3)*np.minimum(1, (s+2-x)/3); bewaar('dreun', d, .7)
# doffe gil in de verte
s = 1.5; x = t(s); f = 300+170*np.exp(-x*2)+18*np.sin(2*np.pi*9*x); y = stem(s, f, [(520, 1), (1150, .8), (2400, .35)], .25)*np.minimum(1, x*12)*np.exp(-np.maximum(0, x-.7)*4); bewaar('gil_ver', galm(filt(y, 200, 1700), 3.2, .8), .7)
x = t(1.1); h = zwaai(70*np.exp(-x*16)+42)*np.exp(-x*11); q = np.zeros(len(x)); q += h; a = int(.27*SR); q[a:] += h[:-a]*.7; bewaar('hart', q, .9)
N = ['stap', 'losrukken', 'inslag', 'kauwen', 'brul', 'adem', 'nek', 'suis', 'dreun', 'gil_ver', 'hart']
json.dump({n: {'sounds': [{'name': f'huizeneter:{n}', 'attenuation_distance': 160 if n in ('stap', 'brul', 'inslag', 'losrukken', 'suis') else 32}], 'subtitle': f'sub.huizeneter.{n}'} for n in N}, open(OUT+'/../sounds.json', 'w'), indent=1)
