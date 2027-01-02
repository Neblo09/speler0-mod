#!/bin/bash
# contactvellen van de foto's
cd /home/claude/speler0-mod; rm -rf /tmp/f; mkdir /tmp/f; git archive origin/bhf | tar x -C /tmp/f --wildcards '*.jpg'
python3 - <<'P'
import glob,os
from PIL import Image,ImageDraw
f=sorted(glob.glob('/tmp/f/*.jpg')); f=[x for x in f if '/00_' not in x]
for k in range(0,len(f),9):
  s=Image.new('RGB',(1920,1080))
  for i,n in enumerate(f[k:k+9]):
    im=Image.open(n).convert('RGB').resize((640,360)); ImageDraw.Draw(im).text((6,4),os.path.basename(n),fill=(255,255,0)); s.paste(im,(i%3*640,i//3*360))
  s.save(f'/tmp/f/vel{k//9}.png')
P
