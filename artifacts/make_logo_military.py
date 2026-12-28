
from PIL import Image, ImageDraw
import random, os
S=1024
random.seed(42)
# dark olive base
base=Image.new("RGB",(S,S),(28,36,22))
d0=ImageDraw.Draw(base)
# woodland camo blobs
palettes=[(58,72,38),(74,93,58),(44,54,30),(90,80,52),(20,28,16),(66,58,38)]
for _ in range(260):
    cx,cy=random.randint(-120,S+120), random.randint(-120,S+120)
    rx,ry=random.randint(40,240), random.randint(25,150)
    col=random.choice(palettes)
    pts=[]
    for a in range(0,360,24):
        import math
        rr=random.uniform(0.55,1.25)
        pts.append((cx+math.cos(math.radians(a))*rx*rr, cy+math.sin(math.radians(a))*ry*rr))
    d0.polygon(pts, fill=col)
# blur camo slightly
base=base.filter(ImageFilter_gauss:=__import__('PIL.ImageFilter', fromlist=['GaussianBlur']).GaussianBlur(6))
img=base.convert("RGBA")
# rounded mask + dark scrim for legibility
mask=Image.new("L",(S,S),0)
ImageDraw.Draw(mask).rounded_rectangle([0,0,S-1,S-1], radius=220, fill=255)
scrim=Image.new("RGBA",(S,S),(10,14,8,110))
img.paste(scrim,(0,0),scrim)
# cut to rounded
rounded=Image.new("RGBA",(S,S),(0,0,0,0))
rounded.paste(img,(0,0),mask)
img=rounded
d=ImageDraw.Draw(img)
white=(255,255,255,255)
tan=(216,201,163,255)
sage=(159,216,180,255)
olive_light=(180,205,130,255)
cx,cy=512,470
# corner brackets (tactical frame)
br=70; L=120
for (bx,by,sx,sy) in [(90,90,1,1),(S-90,90,-1,1),(90,S-90,1,-1),(S-90,S-90,-1,-1)]:
    d.line([(bx,by),(bx+sx*L,by)], fill=white, width=14)
    d.line([(bx,by),(bx,by+sy*L)], fill=white, width=14)
# radiating dashed signal arcs
for r,color,w in [(150,sage,34),(235,sage,30),(320,olive_light,26)]:
    bbox=[cx-r,cy-r,cx+r,cy+r]
    for a0 in range(-180+(90-52), -(90-52), 18):
        d.arc(bbox, start=a0, end=a0+9, fill=color, width=w)
    for a0 in range(35,146,18):
        d.arc(bbox, start=a0, end=a0+9, fill=color, width=w)
# center dot
d.ellipse([cx-72,cy-72,cx+72,cy+72], fill=white)
d.ellipse([cx-28,cy-28,cx+28,cy+28], fill=(28,36,22,255))
# Morse SOS ... --- ...
y=735; x=190; dot_r=34
for kind in ['.','.','.','-','-','-','.','.','.']:
    if kind=='.':
        d.ellipse([x-dot_r,y-dot_r,x+dot_r,y+dot_r], fill=tan)
        x+=104
    else:
        d.rounded_rectangle([x-58,y-30,x+58,y+30], radius=30, fill=tan)
        x+=132
# stencil ticks top/bottom
for xx in [180,850]:
    d.line([(xx,64),(xx,104)], fill=tan, width=10)
    d.line([(xx,S-104),(xx,S-64)], fill=tan, width=10)
os.makedirs(os.path.dirname(r"C:\\Users\\roven\\.freecode\\scratch\\2026-12-25-https-github-com-1bush-code-mors-ed1b92cd\\Code-mors\\artifacts\\code-mors-logo-military.png"), exist_ok=True)
img.save(r"C:\\Users\\roven\\.freecode\\scratch\\2026-12-25-https-github-com-1bush-code-mors-ed1b92cd\\Code-mors\\artifacts\\code-mors-logo-military.png")
print("saved", img.size)
