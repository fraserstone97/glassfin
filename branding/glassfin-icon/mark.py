# Builds Glassfin's icon SVGs: the Jellyfin mark (CC BY-SA 4.0, Jellyfin contributors) as a glossy
# glass object on deep navy. Usage: python3 mark.py OUTDIR
import sys, os
out = sys.argv[1]
OUTER = ("M256,23.3c-61.6,0-259.8,359.4-229.6,420.1s429.3,60,459.2,0S317.6,23.3,256,23.3z"
         "M406.5,390.8c-19.6,39.3-281.1,39.8-300.9,0s110.1-275.3,150.4-275.3S426.1,351.4,406.5,390.8z")
INNER = "M256,201.6c-20.4,0-86.2,119.3-76.2,139.4s142.5,19.9,152.4,0S276.5,201.6,256,201.6z"
MARK = f'<path d="{OUTER}" fill-rule="evenodd"/><path d="{INNER}"/>'

def defs(uid):
    return f'''
  <linearGradient id="jf{uid}" gradientUnits="userSpaceOnUse" x1="110.25" y1="213.3" x2="496.14" y2="436.09">
    <stop offset="0" stop-color="#B05BD6"/><stop offset="0.5" stop-color="#7E6FE6"/><stop offset="1" stop-color="#05AEEB"/></linearGradient>
  <radialGradient id="light{uid}" gradientUnits="userSpaceOnUse" cx="200" cy="120" r="330">
    <stop offset="0" stop-color="#fff" stop-opacity="0.34"/>
    <stop offset="0.55" stop-color="#fff" stop-opacity="0.08"/>
    <stop offset="1" stop-color="#fff" stop-opacity="0"/></radialGradient>
  <linearGradient id="deep{uid}" gradientUnits="userSpaceOnUse" x1="0" y1="250" x2="0" y2="470">
    <stop offset="0" stop-color="#120830" stop-opacity="0"/><stop offset="1" stop-color="#120830" stop-opacity="0.30"/></linearGradient>
  <linearGradient id="rim{uid}" gradientUnits="userSpaceOnUse" x1="60" y1="40" x2="460" y2="470">
    <stop offset="0" stop-color="#fff" stop-opacity="0.95"/>
    <stop offset="0.40" stop-color="#fff" stop-opacity="0.18"/>
    <stop offset="0.62" stop-color="#fff" stop-opacity="0.10"/>
    <stop offset="1" stop-color="#fff" stop-opacity="0.60"/></linearGradient>
  <clipPath id="clip{uid}">{MARK}</clipPath>
  <filter id="glow{uid}" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="40"/></filter>
  <filter id="shadow{uid}" x="-50%" y="-50%" width="200%" height="200%"><feGaussianBlur stdDeviation="16"/></filter>
  <filter id="inner{uid}" x="-10%" y="-10%" width="120%" height="120%">
    <feComponentTransfer in="SourceAlpha"><feFuncA type="table" tableValues="1 0"/></feComponentTransfer>
    <feGaussianBlur stdDeviation="7"/><feOffset dx="0" dy="6" result="sh"/>
    <feFlood flood-color="#ffffff" flood-opacity="0.38"/><feComposite in2="sh" operator="in"/>
    <feComposite in2="SourceAlpha" operator="in"/></filter>
'''

def glass_mark(uid):
    # glow and shadow behind; the body; light from the top left and depth at the bottom; an inner
    # edge light, as thick glass catches it; the specular rim
    return f'''
  <g filter="url(#glow{uid})" opacity="0.50" fill="url(#jf{uid})">{MARK}</g>
  <g filter="url(#shadow{uid})" opacity="0.60" fill="#04020c" transform="translate(0,20)">{MARK}</g>
  <g fill="url(#jf{uid})">{MARK}</g>
  <g clip-path="url(#clip{uid})">
    <rect x="0" y="0" width="512" height="512" fill="url(#deep{uid})"/>
    <rect x="0" y="0" width="512" height="512" fill="url(#light{uid})"/>
  </g>
  <g filter="url(#inner{uid})" fill="#000">{MARK}</g>
  <g fill="none" stroke="url(#rim{uid})" stroke-width="5" clip-path="url(#clip{uid})">{MARK}</g>
'''

BG = '''
  <radialGradient id="bg{uid}" cx="0.5" cy="0.38" r="0.85">
    <stop offset="0" stop-color="#252a5e"/><stop offset="0.6" stop-color="#161a3c"/><stop offset="1" stop-color="#0b0d22"/></radialGradient>
  <radialGradient id="bloom{uid}" cx="0.5" cy="0.55" r="0.5">
    <stop offset="0" stop-color="#6a55e0" stop-opacity="0.22"/><stop offset="1" stop-color="#5b4fd6" stop-opacity="0"/></radialGradient>
'''

def svg(w, h, body, extra_defs=""):
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}"><defs>{extra_defs}</defs>{body}</svg>'

def mark_at(cx, cy, size, uid):
    s = size / 512
    return f'<g transform="translate({cx - size/2},{cy - size/2 - size*0.02}) scale({s})">{glass_mark(uid)}</g>'

os.makedirs(out, exist_ok=True)
# Adaptive icon layers, 432 px = 108 dp at xxxhdpi; the mark sits in the 72 dp safe zone
open(f"{out}/fg.svg","w").write(svg(432,432, mark_at(216,220,236,"f"), defs("f")))
open(f"{out}/bg.svg","w").write(svg(432,432, '<rect width="432" height="432" fill="url(#bgb)"/><rect width="432" height="432" fill="url(#bloomb)"/>', BG.format(uid="b")))
# Preview of the whole icon, as a launcher masks it
open(f"{out}/icon.svg","w").write(svg(432,432,
    '<rect width="432" height="432" fill="url(#bgb)"/><rect width="432" height="432" fill="url(#bloomb)"/>' + mark_at(216,220,236,"f"),
    BG.format(uid="b") + defs("f")))
# TV banner 320x180 dp, at xxxhdpi 640x360
open(f"{out}/banner.svg","w").write(svg(640,360,
    '<rect width="640" height="360" fill="url(#bgb)"/><rect width="640" height="360" fill="url(#bloomb)"/>' + mark_at(320,186,230,"f"),
    BG.format(uid="b") + defs("f")))
print("ok")
