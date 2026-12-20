"""Builds app/assets/launcher-icon.icns, the macOS app icon, from the launcher's tree logo.

macOS icons sit on an 824 px rounded square inside a 1024 px canvas, so the logo is
placed on the launcher's night-sky colours instead of being used free-standing.
Run from launcher/: python tools/make-mac-icon.py
"""
from PIL import Image, ImageDraw, ImageFilter

SIZE, BODY, RADIUS = 1024, 824, 185
TOP, BOTTOM = (36, 50, 96), (14, 20, 40)  # --raised and --bg from style.css, deepened

canvas = Image.new('RGBA', (SIZE, SIZE), (0, 0, 0, 0))
inset = (SIZE - BODY) // 2
box = (inset, inset, inset + BODY, inset + BODY)

# Soft shadow under the body, as in Apple's icon template.
shadow = Image.new('L', (SIZE, SIZE), 0)
ImageDraw.Draw(shadow).rounded_rectangle((box[0], box[1] + 12, box[2], box[3] + 12), RADIUS, fill=110)
canvas.paste((0, 0, 0, 255), (0, 0), shadow.filter(ImageFilter.GaussianBlur(14)))

gradient = Image.new('RGBA', (SIZE, SIZE))
draw = ImageDraw.Draw(gradient)
for y in range(SIZE):
    t = min(max((y - box[1]) / BODY, 0), 1)
    draw.line((0, y, SIZE, y), fill=tuple(round(a + (b - a) * t) for a, b in zip(TOP, BOTTOM)) + (255,))
mask = Image.new('L', (SIZE, SIZE), 0)
ImageDraw.Draw(mask).rounded_rectangle(box, RADIUS, fill=255)
canvas.paste(gradient, (0, 0), mask)

# Snow specks, like the launcher's falling snow.
specks = ImageDraw.Draw(canvas)
for x, y, s in [(190, 210, 10), (300, 150, 6), (770, 190, 10), (840, 330, 6), (170, 420, 6), (860, 560, 8), (230, 640, 8), (700, 130, 6)]:
    specks.rectangle((x, y, x + s, y + s), fill=(238, 242, 251, 150))

logo = Image.open('tools/christmas_logo.png').convert('RGBA')
logo = logo.crop(logo.getchannel('A').point(lambda v: 255 if v > 24 else 0).getbbox())
height = 700
logo = logo.resize((round(logo.width * height / logo.height), height), Image.LANCZOS)
layer = Image.new('RGBA', (SIZE, SIZE), (0, 0, 0, 0))
layer.paste(logo, ((SIZE - logo.width) // 2, (SIZE - height) // 2 + 8), logo)
# Keep the logo's glow inside the rounded body.
layer.putalpha(Image.composite(layer.getchannel('A'), Image.new('L', (SIZE, SIZE), 0), mask))
canvas.alpha_composite(layer)

canvas.save('app/assets/launcher-icon.icns', sizes=[(16, 16), (32, 32), (64, 64), (128, 128), (256, 256), (512, 512), (1024, 1024)])
canvas.save('artifacts/mac-icon-preview.png')
print('Wrote app/assets/launcher-icon.icns')
