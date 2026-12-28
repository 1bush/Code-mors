
from PIL import Image, ImageDraw, ImageFont
import math, os
S=1024
img=Image.new("RGBA",(S,S),(0,0,0,0))
bg=Image.new("RGBA",(S,S),(58,103,255,255))
# rounded square mask
mask=Image.new("L",(S,S),0)
md=ImageDraw.Draw(mask)
md.rounded_rectangle([0,0,S-1,S-1], radius=220, fill=255)
img.paste(bg,(0,0),mask)
d=ImageDraw.Draw(img)
white=(255,255,255,255)
soft=(190,215,255,255)
cyan=(120,230,255,255)
# radiating dashed signal arcs (Morse / transmission idea)
cx,cy=512,470
for r, color, w, start_span in [(150,soft,34,52),(235,soft,30,44),(320,cyan,26,36)]:
    bbox=[cx-r,cy-r,cx+r,cy+r]
    # top arc segments with gaps (dashes)
    for a0 in range(-180+ (90-start_span), - (90-start_span), 18):
        # convert ImageDraw arc angles: 0 east, clockwise
        d.arc(bbox, start=a0, end=a0+9, fill=color, width=w)
    # bottom small arc segments
    for a0 in range(35, 146, 18):
        d.arc(bbox, start=a0, end=a0+9, fill=color, width=w)
# central dot (transmitter)
d.ellipse([cx-72,cy-72,cx+72,cy+72], fill=white)
d.ellipse([cx-28,cy-28,cx+28,cy+28], fill=(58,103,255,255))
# Morse SOS strip: ... --- ... as thick rounded bars/dots
y=735
x=190
dot_r=34
for kind in ['.','.','.','-','-','-','.','.','.']:
    if kind=='.':
        d.ellipse([x-dot_r,y-dot_r,x+dot_r,y+dot_r], fill=white)
        x += 104
    else:
        d.rounded_rectangle([x-58,y-30,x+58,y+30], radius=30, fill=white)
        x += 132
# bottom small signal dots line
for i,xx in enumerate([392,472,552,632]):
    rr=16 if i%2==0 else 12
    d.ellipse([xx-rr,858-rr,xx+rr,858+rr], fill=(255,255,255,220))
os.makedirs(os.path.dirname(r"C:\\Users\\roven\\.freecode\\scratch\\2026-12-25-https-github-com-1bush-code-mors-ed1b92cd\\Code-mors\\artifacts\\code-mors-logo-preview.png"), exist_ok=True)
img.save(r"C:\\Users\\roven\\.freecode\\scratch\\2026-12-25-https-github-com-1bush-code-mors-ed1b92cd\\Code-mors\\artifacts\\code-mors-logo-preview.png")
print("saved", img.size)
