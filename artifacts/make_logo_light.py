
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import math, os
S=1024
# light open background: soft ivory to very light blue gradient (drawn vertically)
top=(250,251,253)
bottom=(232,239,252)
img=Image.new("RGBA",(S,S),top)
d0=ImageDraw.Draw(img)
for y in range(S):
    t=y/S
    col=tuple(int(top[i]+(bottom[i]-top[i])*t) for i in range(3))+(255,)
    d0.line([(0,y),(S,y)], fill=col)
# soft decorative circles (very light blue, non-military)
for (cx,cy,r) in [(880,120,210),(90,900,260),(960,860,150)]:
    d0.ellipse([cx-r,cy-r,cx+r,cy+r], fill=(58,103,255,18))
d=ImageDraw.Draw(img)
navy=(22,32,58,255)
blue=(58,103,255,255)
sky=(120,170,255,255)
grey=(95,105,125,255)
def font(sz):
    for p in [r"C:\Windows\Fonts\segoeuib.ttf", r"C:\Windows\Fonts\arialbd.ttf", r"C:\Windows\Fonts\arial.ttf"]:
        try: return ImageFont.truetype(p,sz)
        except Exception: pass
    return ImageFont.load_default()
cx,cy=512,380
R=238
# soft open ring
d.ellipse([cx-R,cy-R,cx+R,cy+R], outline=(58,103,255,90), width=6)
# signal arcs above center (blue dashes)
for rr,w,col in [(95,22,sky),(155,18,blue)]:
    bbox=[cx-rr,cy-rr,cx+rr,cy+rr]
    for a0 in range(-165,-15,24):
        d.arc(bbox, start=a0, end=a0+12, fill=col, width=w)
# center: blue dot + navy dash (Morse essence, friendly)
d.ellipse([cx-27,cy-27,cx+27,cy+27], fill=blue)
d.rounded_rectangle([cx-80,cy+52,cx+80,cy+73], radius=10, fill=navy)
# CODE MORS text (no box/contour)
def fit(text, maxw, start):
    sz=start
    while sz>30:
        f=font(sz); bb=d.textbbox((0,0),text,font=f)
        if bb[2]-bb[0]<=maxw: return f,bb
        sz-=4
    return font(sz), d.textbbox((0,0),text,font=font(sz))
f,bb=fit("CODE MORS",820,128)
tw=bb[2]-bb[0]
d.text(((S-tw)//2-bb[0],648), "CODE MORS", font=f, fill=navy)
# divider with center dot
y=812
d.line([(200,y),(468,y)], fill=blue, width=5)
d.line([(556,y),(824,y)], fill=blue, width=5)
d.ellipse([497,y-12,527,y+12], fill=blue)
# Morse translation
morse="-.-. --- -.. .   -- --- .-. ..."
fm,bbm=fit(morse,720,46)
twm=bbm[2]-bbm[0]
d.text(((S-twm)//2-bbm[0],844), morse, font=fm, fill=grey)
# rounded square corners soft outline
mask=Image.new("L",(S,S),0)
ImageDraw.Draw(mask).rounded_rectangle([0,0,S-1,S-1], radius=200, fill=255)
r=Image.new("RGBA",(S,S),(0,0,0,0)); r.paste(img,(0,0),mask)
# thin soft border
bd=ImageDraw.Draw(r)
bd.rounded_rectangle([6,6,S-7,S-7], radius=196, outline=(58,103,255,70), width=4)
os.makedirs(os.path.dirname(r"C:\\Users\\roven\\.freecode\\scratch\\2026-12-25-https-github-com-1bush-code-mors-ed1b92cd\\Code-mors\\artifacts\\code-mors-logo-light.png"), exist_ok=True)
r.save(r"C:\\Users\\roven\\.freecode\\scratch\\2026-12-25-https-github-com-1bush-code-mors-ed1b92cd\\Code-mors\\artifacts\\code-mors-logo-light.png")
print("saved", r.size)
