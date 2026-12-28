
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import os
base_path = r"C:\\Users\\roven\\.freecode\\scratch\\2026-12-25-https-github-com-1bush-code-mors-ed1b92cd\\Code-mors\\artifacts\\code-mors-logo-military.png"
out_path = r"C:\\Users\\roven\\.freecode\\scratch\\2026-12-25-https-github-com-1bush-code-mors-ed1b92cd\\Code-mors\\artifacts\\code-mors-logo-military-text.png"
img = Image.open(base_path).convert("RGBA")
S = img.size[0]
d = ImageDraw.Draw(img)
# fonts: try bold system fonts
def load_font(size):
    for p in [r"C:\Windows\Fonts\arialbd.ttf", r"C:\Windows\Fonts\segoeuib.ttf", r"C:\Windows\Fonts\arial.ttf"]:
        try:
            return ImageFont.truetype(p, size)
        except Exception:
            pass
    return ImageFont.load_default()
tan = (216,201,163,255)
white = (255,255,255,255)
text = "CODE MORS"
# fit text width to ~820px
size = 118
while size > 40:
    f = load_font(size)
    bbox = d.textbbox((0,0), text, font=f)
    w = bbox[2]-bbox[0]
    if w <= 820:
        break
    size -= 6
f = load_font(size)
bbox = d.textbbox((0,0), text, font=f)
tw = bbox[2]-bbox[0]; th = bbox[3]-bbox[1]
x = (S - tw)//2 - bbox[0]
# plate behind text for legibility over camo
y_top = 812
pad_x, pad_y = 42, 26
d.rounded_rectangle([x-pad_x, y_top-pad_y, x+tw+pad_x, y_top+th+pad_y], radius=28, fill=(10,14,8,165), outline=tan, width=6)
d.text((x, y_top), text, font=f, fill=white)
# letter-spacing feel: small SOS dots divider above plate already in art; add tiny label under plate
small = load_font(max(28, size//3))
label = "· · ·  — — —  · · ·"
lb = d.textbbox((0,0), label, font=small)
lx = (S-(lb[2]-lb[0]))//2 - lb[0]
ly = y_top + th + pad_y + 18
if ly < S-70:
    d.text((lx, ly), label, font=small, fill=tan)
os.makedirs(os.path.dirname(out_path), exist_ok=True)
img.save(out_path)
print("saved", img.size, "fontsize", size, "textw", tw)
