"""Maakt alle geluiden van de mod zelf (geen samples van anderen)."""
import numpy as np, subprocess, os, sys
from scipy.signal import butter, sosfilt
SR = 44100
OUT = sys.argv[1]
rng = np.random.default_rng(13)
def t(s): return np.arange(int(SR*s))/SR
def filt(x, lo=None, hi=None):
    if lo: x = sosfilt(butter(2, lo, 'high', fs=SR, output='sos'), x)
    if hi: x = sosfilt(butter(2, hi, 'low', fs=SR, output='sos'), x)
    return x
def reverb(x, secs=1.8, mix=.4):
    n = int(SR*secs); ir = rng.normal(size=n)*np.exp(-np.linspace(0, 7, n)); ir = filt(ir, 200, 3500)
    ir /= np.sqrt((ir**2).sum()); y = np.convolve if False else None
    m = len(x)+n; w = np.fft.irfft(np.fft.rfft(x, m)*np.fft.rfft(ir, m), m)
    d = np.concatenate([x, np.zeros(n)]); return d*(1-mix)+w*mix
def save(name, x, peak=.85):
    x = x/np.abs(x).max()*peak
    f = min(400, len(x)//10); x[-f:] *= np.linspace(1, 0, f)
    p = subprocess.run(['ffmpeg','-y','-loglevel','error','-f','f32le','-ar',str(SR),'-ac','1','-i','-','-c:a','libvorbis','-q:a','4','-map_metadata','-1',f'{OUT}/{name}.ogg'], input=x.astype('<f4').tobytes())
    assert p.returncode == 0; print(name, round(len(x)/SR, 1), 's')
def sweep(f): return np.sin(2*np.pi*np.cumsum(f)/SR)

# knal van een ballon
x = t(.35); pop = rng.normal(size=len(x))*np.exp(-x*45) + 1.4*np.sin(2*np.pi*150*x)*np.exp(-x*40)
rub = filt(rng.normal(size=len(x)), 2500)*np.exp(-((x-.09)/.03)**2)*.25
save('knal', np.tanh(3*(pop+rub)))

# speeldoosje: melodie "lang zal ze leven"-verjaardagswijs (rechtenvrij), traag en steeds valser
MEL = [(67,.75),(67,.25),(69,1),(67,1),(72,1),(71,2),(67,.75),(67,.25),(69,1),(67,1),(74,1),(72,2),
       (67,.75),(67,.25),(79,1),(76,1),(72,1),(71,1),(69,2),(77,.75),(77,.25),(76,1),(72,1),(74,1),(72,3)]
def tine(f, s=2.2):
    x = t(s); return (np.sin(2*np.pi*f*x)*np.exp(-x*2.6)+.35*np.sin(2*np.pi*f*2.76*x)*np.exp(-x*6)+.15*np.sin(2*np.pi*f*5.4*x)*np.exp(-x*12)
                      + .05*rng.normal(size=len(x))*np.exp(-x*200))
def melody(notes, beat, detune, slow, low=False):
    total = sum(d for _, d in notes)*beat*(1+slow)+4; buf = np.zeros(int(SR*total)); at = .1; n = len(notes)
    for i, (m, d) in enumerate(notes):
        k = i/n; cents = detune*k*k*rng.uniform(-1, .3); f = 440*2**((m+12-69+cents)/12)
        s = tine(f)*rng.uniform(.7, 1); a = int(at*SR); e = min(len(buf), a+len(s)); buf[a:e] += s[:e-a]
        if low and i > n//2:
            s = tine(f/4*(1+.01*rng.normal()), 3)*.8*k; e = min(len(buf), a+len(s)); buf[a:e] += s[:e-a]
        at += d*beat*(1+slow*k*k*2)
    return buf, at
buf, at = melody(MEL, .56, 1.6, .28, True); print('liedje eindigt op', at)
save('liedje', reverb(buf, 1.6, .3))
b2, _ = melody(MEL[:6], .62, 1.2, .3); save('liedje_ver', reverb(filt(b2, 300, 2200), 3, .75), .6)

# gang-drone (naadloos te herhalen)
S = 16; x = t(S+2); d = sum(a*np.sin(2*np.pi*f*x+2*np.sin(2*np.pi*r*x)) for f, a, r in [(41,1,.07),(43.3,.9,.05),(61.5,.5,.11),(82.6,.35,.09),(123,.12,.2)])
air = filt(rng.normal(size=len(x)), 150, 700)*(.6+.4*np.sin(2*np.pi*x/8))*1.6
d = d+air; f = int(SR*2); body = d[:int(SR*S)].copy(); r = np.linspace(0, 1, f); body[:f] = body[:f]*r+d[int(SR*S):int(SR*S)+f]*(1-r)
x_ = body/np.abs(body).max()*.7
subprocess.run(['ffmpeg','-y','-loglevel','error','-f','f32le','-ar',str(SR),'-ac','1','-i','-','-c:a','libvorbis','-q:a','4','-map_metadata','-1',f'{OUT}/gang.ogg'], input=x_.astype('<f4').tobytes(), check=True)

# schreeuw (schrikmoment)
x = t(1.9); base = 520+260*np.exp(-x*3)+60*np.sin(2*np.pi*27*x)+90*np.sin(2*np.pi*6.3*x)-140*(x/1.9)**2
s = sum(np.sign(sweep(base*k))*a for k, a in [(1,.6),(1.49,.45),(2.03,.4),(3.1,.25)])
n = filt(rng.normal(size=len(x)), 900, 7000)*1.3; env = np.minimum(1, x*60)*np.exp(-np.maximum(0, x-1.1)*5)
s = np.tanh(2.2*filt(s+n, 350, 6500))*env + .8*np.sin(2*np.pi*(70-20*x)*x)*np.exp(-x*3)
save('schreeuw', reverb(s, 1.2, .25), .95)

# zacht gesnik
def sob(dur, f0):
    x = t(dur); f = f0*(1+.18*np.sin(np.pi*x/dur))*(1+.035*np.sin(2*np.pi*7.5*x)); src = sum(np.sin(2*np.pi*np.cumsum(f*k)/SR)/k**1.4 for k in range(1, 9))
    v = sum(filt(src, fc*.8, fc*1.25)*g for fc, g in [(480, 1), (1050, .6), (2500, .2)])
    return (v+filt(rng.normal(size=len(x)), 1200, 5000)*.10)*np.sin(np.pi*x/dur)**.7
def breath(dur): x = t(dur); return filt(rng.normal(size=len(x)), 900, 4200)*np.sin(np.pi*x/dur)*.18
seq = [sob(.55,250), t(.15)*0, sob(.22,270), t(.08)*0, sob(.2,262), t(.1)*0, breath(.45), t(.15)*0, sob(.9,235), t(.2)*0, breath(.35), t(.1)*0, sob(.25,245), sob(1.2,215)]
save('snik', reverb(np.concatenate(seq), 1.6, .35), .7)

# giechel in de verte
g = []
for i in range(9): g += [sob(.11, 430-14*i+rng.uniform(-20, 20))*(1-.05*i), np.zeros(int(SR*(.05+.008*i)))]
save('giechel', reverb(np.concatenate(g), 2.2, .55), .7)

# de grond scheurt open
x = t(6); r = np.cumsum(rng.normal(size=len(x))); r = filt(r-r.mean(), 25, 160); r /= np.abs(r).max()
cr = np.zeros(len(x))
for _ in range(70):
    a = int(rng.uniform(0, 5.4)*SR); L = int(SR*rng.uniform(.03, .16)); cr[a:a+L] += filt(rng.normal(size=L), 300, 4000)*np.exp(-np.linspace(0, 7, L))*rng.uniform(.2, 1)
save('scheur', np.tanh((r*1.6+cr*.35)*np.minimum(1, x*3)*np.minimum(1, (6-x)*1)*1.5), .95)

# iets dat hij doet als hij verdwijnt: omgekeerde zucht
x = t(1.6); w = filt(rng.normal(size=len(x)), 300, 3000)*(x/1.6)**3+sweep(180+500*(x/1.6)**4)*(x/1.6)**3*.5
save('weg', np.concatenate([w, pop*0.0+np.sin(2*np.pi*45*t(.35))*np.exp(-t(.35)*12)*.9]), .8)
