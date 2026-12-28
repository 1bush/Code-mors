
from PIL import Image
import os
src = r"C:\\Users\\roven\\.freecode\\scratch\\2026-12-25-https-github-com-1bush-code-mors-ed1b92cd\\Code-mors\\artifacts\\code-mors-logo-light-clean.png"
res = r"C:\\Users\\roven\\.freecode\\scratch\\2026-12-25-https-github-com-1bush-code-mors-ed1b92cd\\Code-mors\\android-native\\app\\src\\main\\res"
img = Image.open(src).convert("RGBA")
print("source", img.size)
# legacy densities (square + round): resize full 1024 master
dens = {"mdpi":48, "hdpi":72, "xhdpi":96, "xxhdpi":144, "xxxhdpi":192}
saved=[]
for name, px in dens.items():
    t = img.resize((px,px), Image.LANCZOS)
    for kind in ["ic_launcher.png","ic_launcher_round.png"]:
        p = os.path.join(res, f"mipmap-{name}", kind)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        t.save(p)
        saved.append((p, os.path.getsize(p)))
# adaptive foreground: 108dp canvas -> 432px, art scaled to inner ~66% (safe zone)
fg = Image.new("RGBA",(432,432),(0,0,0,0))
inner = img.resize((288,288), Image.LANCZOS)  # ~66% centered
fg.alpha_composite(inner, ((432-288)//2,(432-288)//2))
fg_path = os.path.join(res,"drawable","ic_launcher_fg.png")
fg.save(fg_path)
saved.append((fg_path, os.path.getsize(fg_path)))
# adaptive background color: soft light bottom tint of gradient (matches logo bg)
bg_path = os.path.join(res,"drawable","ic_launcher_bg.xml")
with open(bg_path,"w",encoding="utf-8",newline="\n") as f:
    f.write('<?xml version="1.0" encoding="utf-8"?>\n')
    f.write('<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">\n')
    f.write('    <solid android:color="#EAF0FC"/>\n')
    f.write('</shape>\n')
saved.append((bg_path, os.path.getsize(bg_path)))
for p,s in saved: print(p, s)
