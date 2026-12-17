"""Generate the 320x180-density-independent Android TV launcher banner."""

from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "composeApp/src/androidMain/res/drawable-nodpi/tv_banner.png"
FONT = ROOT / "shared/ui/src/commonMain/composeResources/font/manrope_extrabold.ttf"
SCALE = 2
WIDTH, HEIGHT = 320 * SCALE, 180 * SCALE

image = Image.new("RGB", (WIDTH, HEIGHT))
pixels = image.load()
for y in range(HEIGHT):
    for x in range(WIDTH):
        ratio = (x / WIDTH + y / HEIGHT) / 2
        pixels[x, y] = (
            round(16 + 28 * ratio),
            round(13 + 17 * ratio),
            round(29 + 49 * ratio),
        )

draw = ImageDraw.Draw(image, "RGBA")
draw.ellipse((470, -120, 760, 170), fill=(131, 109, 240, 38))
draw.ellipse((-100, 250, 260, 500), fill=(131, 109, 240, 26))
for x, y, radius in ((276, 48, 3), (560, 64, 4), (500, 278, 3), (248, 288, 2)):
    draw.ellipse((x - radius, y - radius, x + radius, y + radius), fill=(255, 255, 255, 150))

draw.rounded_rectangle((64, 90, 244, 270), radius=42, fill=(131, 109, 240, 255))
draw.polygon(((139, 137), (139, 223), (205, 180)), fill=(255, 255, 255, 255))
font = ImageFont.truetype(str(FONT), 76)
draw.text((282, 137), "Aniko", font=font, fill=(255, 255, 255, 255), anchor="lm")

OUTPUT.parent.mkdir(parents=True, exist_ok=True)
image.save(OUTPUT, optimize=True)
print(f"Saved {OUTPUT} ({WIDTH}x{HEIGHT})")
