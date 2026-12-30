"""Draws a synthetic scene, then a copy with a second parked car pasted in. Needs Pillow."""
from PIL import Image, ImageDraw
im = Image.new("RGB", (800, 500), (170, 200, 225)); d = ImageDraw.Draw(im)
d.rectangle((0, 300, 800, 500), fill=(90, 90, 95)); d.rectangle((60, 120, 300, 300), fill=(180, 140, 110))
d.rectangle((120, 330, 320, 390), fill=(160, 30, 30)); d.ellipse((140, 370, 180, 410), fill=(20, 20, 20)); d.ellipse((260, 370, 300, 410), fill=(20, 20, 20))
d.text((10, 10), "SYNTHETIC SAMPLE - NOT REAL EVIDENCE", fill=(0, 0, 0))
im.save("car-park.jpg", quality=80)
edited = Image.open("car-park.jpg").convert("RGB")
edited.paste(edited.crop((110, 320, 330, 415)), (480, 320))
edited.save("car-park-edited.jpg", quality=95)
