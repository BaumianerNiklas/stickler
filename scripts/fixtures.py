"""Regenerate small image fixtures with uv run --with pillow --with pillow-heif scripts/fixtures.py."""
from pathlib import Path
from PIL import Image, ImageDraw
import pillow_heif

pillow_heif.register_heif_opener()
out = Path(__file__).resolve().parents[1] / 'app/src/androidTest/assets'
frames = []
for x in [30, 210, 390, 570]:
    image = Image.new("RGBA", (800, 360))
    draw = ImageDraw.Draw(image)
    draw.ellipse((x, 30, x+180, 210), fill="#da1360")
    draw.text((40, 260), "Stickler / small text 0123456789", fill="black", font_size=20)
    frames.append(image)
for name in ['motion.gif', 'motion.webp', 'motion.png']:
    frames[0].save(out/name, save_all=True, append_images=frames[1:], duration=200, loop=0)
for ext in ['png','avif','heic','bmp','jpg']:
    image = frames[0] if ext == 'png' else frames[0].convert('RGB')
    image.save(out/('still.'+ext))
Image.new('RGBA',(4096,48),'red').save(out/'wide.png')
# The BMP exists to exercise its decoder, so keep the uncompressed input small.
frames[0].convert('RGB').resize((160,72)).save(out/'still.bmp')
large = [image.resize((2048, 922)) for image in frames]
large[0].save(out/'large.gif', save_all=True, append_images=large[1:], duration=200, loop=0)
