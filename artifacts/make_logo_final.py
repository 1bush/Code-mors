
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import math, random, os
S=1024
random.seed(7)
# --- soft premium camo background ---
base=Image.new("RGB",(S,S),(24,32,20))
d0=ImageDraw.Draw(base)
pal=[(34,44,26),(48,60,36),(64,78,48),(26,34,20),(82,72,46),(40,52,30)]
for _ in range(340):
    cx,cy=random.randint(-140,S+140),random.randint(-140,S+140)
    rx,ry=random.randint(50,260),random.randint(30,160)
    col=random.choice(pal)
    pts=[]
    for a in range(0,360,20):
        rr=random.uniform(0.6,1.2)
        pts.append((cx+math.cos(math.radians(a))*rx*rr, cy+math.sin(math.radians(a))*ry*rr))
    d0.polygon(pts, fill=col)
base=base.filter(ImageFilter.GaussianBlur(14))
# darken edges (vignette)
vig=Image.new("L",(S,S),0)
vd=ImageDraw.Draw(vig)
vd.ellipse([-220,-220,S+220,S+220], fill=255)
vig=vig.filter(ImageFilter.GaussianBlur(180))
dark=Image.new("RGB",(S,S),(8,12,6))
base=Image.composite(base, dark, vig)
img=base.convert("RGBA")
# rounded square
mask=Image.new("L",(S,S),0)
ImageDraw.Draw(mask).rounded_rectangle([0,0,S-1,S-1], radius=210, fill=255)
r=Image.new("RGBA",(S,S),(0,0,0,0))
r.paste(img,(0,0),mask)
img=r
d=ImageDraw.Draw(img)
white=(246,248,242,255)
tan=(216,201,163,255)
sage=(170,210,150,255)
dim=(190,200,180,255)

def font(sz):
    for p in [r"C:\Windows\Fonts\segoeuib.ttf", r"C:\Windows\Fonts\arialbd.ttf", r"C:\Windows\Fonts\arial.ttf"]:
        try: return ImageFont.truetype(p,sz)
        except Exception: pass
    return ImageFont.load_default()

# --- subtle broken reticle circle (tactical, elegant) ---
cx,cy=512,400
R=245
d.ellipse([cx-R,cy-R,cx+R,cy+R], outline=(230,235,225,120), width=5)
# gaps: redraw background-colored segments approximation by arcs in bg tone at 4 points
for ang in [(80,100),(260,280),(170,190),(350,370)]:
    d.arc([cx-R,cy-R,cx+R,cy+R], start=ang[0], end=ang[1], fill=(24,32,20,255), width=14)
# ticks at cardinal points
for ang,ln in [(90,36),(270,36),(0,36),(180,36)]:
    a=math.radians(ang)
    x1,y1=cx+math.cos(a)*(R-22), cy+math.sin(a)*(R-22)
    x2,y2=cx+math.cos(a)*(R+22), cy+math.sin(a)*(R+22)
    d.line([(x1,y1),(x2,y2)], fill=white, width=7)
# crosshair thin center lines
d.line([(cx-70,cy),(cx-28,cy)], fill=(230,235,225,180), width=5)
d.line([(cx+28,cy),(cx+70,cy)], fill=(230,235,225,180), width=5)
d.line([(cx,cy-70),(cx,cy-28)], fill=(230,235,225,180), width=5)
d.line([(cx,cy+28),(cx,cy+70)], fill=(230,235,225,180), width=5)
# signal arcs above center (signal idea, refined dashes)
for rr,w,col in [(92,20,sage),(150,16,sage)]:
    bbox=[cx-rr,cy-rr,cx+rr,cy+rr]
    for a0 in range(-165,-15,24):
        d.arc(bbox, start=a0, end=a0+12, fill=col, width=w)
# center: dot with dash through it = Morse essence
d.ellipse([cx-26,cy-26,cx+26,cy+26], fill=tan)
d.rounded_rectangle([cx-78,cy+52,cx+78,cy+72], radius=10, fill=white)

# --- CODE MORS text (no box/contour) ---
def fit(text, maxw, start):
    sz=start
    while sz>30:
        f=font(sz)
        bb=d.textbbox((0,0),text,font=f)
        if bb[2]-bb[0]<=maxw: return f,bb,sz
        sz-=4
    return font(sz), d.textbbox((0,0),text,font=font(sz)), sz

f,bb,sz=fit("CODE MORS", 800, 128)
tw=bb[2]-bb[0]
x=(S-tw)//2-bb[0]
d.text((x,668), "CODE MORS", font=f, fill=white)

# thin divider line with center dot
y=830
d.line([(190,y),(470,y)], fill=tan, width=5)
d.line([(554,y),(834,y)], fill=tan, width=5)
d.ellipse([496,y-13,528,y+13], fill=tan)

# Morse translation of CODE MORS (the logic/idea)
morse = "-.-. --- -.. .   -- --- .-. ..."
fm,bbm,_=fit(morse, 700, 44)
twm=bbm[2]-bbm[0]
xm=(S-twm)//2-bbm[0]
d.text((xm,862), morse, font=fm, fill=sage)

# small stars/ticks corners minimal
for (bx,by,sx,sy) in [(84,84,1,1),(S-84,84,-1,1),(84,S-84,1,-1),(S-84,S-84,-1,-1)]:
    d.line([(bx,by),(bx+sx*86,by)], fill=(235,238,230,200), width=8)
    d.line([(bx,by),(bx,by+sy*86)], fill=(235,238,230,200), width=8)

os.makedirs(os.path.dirname(r"C:\\Users\\roven\\.freecode\\scratch\\2026-12-25-https-github-com-1bush-code-mors-ed1b92cd\\Code-mors\\artifacts\\code-mors-logo-final-concept.png"), exist_ok=True)
img.save(r"C:\\Users\\roven\\.freecode\\scratch\\2026-12-25-https-github-com-1bush-code-mors-ed1b92cd\\Code-mors\\artifacts\\code-mors-logo-final-concept.png")
print("saved", img.size)
