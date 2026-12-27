import sys
from PIL import Image

src, max_width = sys.argv[1], int(sys.argv[2]) if len(sys.argv) > 2 else 540
im = Image.open(src).convert("RGB")
w, h = im.size
if w > max_width:
    im = im.resize((max_width, int(h * max_width / w)), Image.LANCZOS)
out = src.rsplit(".", 1)[0] + "-sm.jpg"
im.save(out, quality=85)
print(im.size, "->", out)
