
from PIL import Image
import os, glob
res=r"C:\\Users\\roven\\.freecode\\scratch\\2026-12-25-https-github-com-1bush-code-mors-ed1b92cd\\Code-mors\\android-native\\app\\src\\main\\res"
for p in sorted(glob.glob(os.path.join(res,"mipmap-*","*.png"))+glob.glob(os.path.join(res,"drawable","ic_launcher_fg.png"))):
    im=Image.open(p); print(os.path.relpath(p,res), im.size, os.path.getsize(p))
