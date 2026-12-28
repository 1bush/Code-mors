
from PIL import Image, ImageDraw, ImageFont
import os
base_path = r"C:\\Users\\roven\\.freecode\\scratch\\2026-12-25-https-github-com-1bush-code-mors-ed1b92cd\\Code-mors\\artifacts\\code-mors-logo-military.png"
out_path = r"C:\\Users\\roven\\.freecode\\scratch\\2026-12-25-https-github-com-1bush-code-mors-ed1b92cd\\Code-mors\\artifacts\\code-mors-logo-military-textonly.png"
img = Image.open(base_path).convert("RGBA")
S = img.size[0]
d = ImageDraw.Draw(img)
def load_font(size):
    for p in [r"C:\Windows\Fonts\arialbd.ttf", r"C:\Windows\Fonts\segoeuib.ttf", r"C:\Windows\Fonts\arial.ttf"]:
        try:
            return ImageFont.truetype(p, size)
        except Exception:
            pass
    return ImageFont.load_default()
text = "CODE MORS"
size = 122
while size > 40:
    f = load_font(size)
    bbox = d.textbbox((0,0), text, font=f)
    if bbox[2]-bbox[0] <= 860:
        break
    size -= 6
f = load_font(size)
bbox = d.textbbox((0,0), text, font=f)
tw = bbox[2]-bbox[0]; th = bbox[3]-bbox[1]
x = (S - tw)//2 - bbox[0]
y = 828
white = (255,255,255,255)
# subtle military-style outline (NOT a box) so letters pop on camo
for dx,dy in [(-3,0),(3,0),(0,-3),(0,3),(-2,-2),(2,2),(-2,2),(2,-2)]:
    d.text((x+dx, y+dy), text, font=f, fill=(10,14,8,255))
d.text((x, y), text, font=f, fill=white)
os.makedirs(os.path.dirname(out_path), exist_ok=True)
img.save(out_path)
print("saved", img.size, "fontsize", size, "textw", tw)
