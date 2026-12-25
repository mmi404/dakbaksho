"""Shrinks tools/fonts-src/*.ttf into app/src/main/assets/. Needs: pip install fonttools

Each font keeps only its own script (a Latin and a Bangla font are paired at
runtime), loses hinting, and is rescaled so that every hand looks the same size
at the same text size. Copyright and licence records stay inside each file.
"""
import os
from fontTools import subset
from fontTools.pens.boundsPen import BoundsPen
from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont

HERE = os.path.dirname(os.path.abspath(__file__))
SRC = os.path.join(HERE, "fonts-src")
OUT = os.path.join(HERE, "..", "app", "src", "main", "assets")
LATIN = [*range(0x20, 0x7F), *range(0xA0, 0x100), 0x2013, 0x2014, 0x2018, 0x2019,
         0x201C, 0x201D, 0x2022, 0x2026]
BANGLA = [*range(0x980, 0xA00), 0x964, 0x965, 0x200C, 0x200D, 0x25CC]

# file -> (output, script, reference glyph, its target height in em)
FONTS = {
    "Caveat": ("en0", LATIN, "x", 0.36),
    "HomemadeApple": ("en1", LATIN, "x", 0.34),
    "LaBelleAurore": ("en2", LATIN, "x", 0.34),
    "ReenieBeanie": ("en3", LATIN, "x", 0.36),
    "Sharifa": ("bn2", BANGLA, "\u0995", 0.46),
    "Puja": ("bn1", BANGLA, "\u0995", 0.46),
    "BenSenHandwriting": ("bn0", BANGLA, "\u0995", 0.46),
    "Galada": ("bn3", BANGLA, "\u0995", 0.46),
}

for name, (out, chars, ref, target) in FONTS.items():
    font = TTFont(os.path.join(SRC, name + ".ttf"))
    if "fvar" in font:
        font = instantiateVariableFont(font, {"wght": 500})
    opt = subset.Options()
    opt.hinting = False
    opt.layout_features = ["*"]
    opt.name_IDs = [0, 1, 2, 4, 6, 13, 14]
    opt.name_languages = [0x409]
    opt.legacy_kern = True
    opt.drop_tables += ["DSIG", "LTSH", "VDMX", "hdmx", "gasp", "FFTM", "PfEd", "TeX ", "BDF ", "VTT ", "TSIV", "TSIP", "TSID", "TSIJ", "TSIS"]
    s = subset.Subsetter(opt)
    s.populate(unicodes=chars)
    s.subset(font)

    glyphs = font.getGlyphSet()
    pen = BoundsPen(glyphs)
    glyphs[font.getBestCmap()[ord(ref)]].draw(pen)
    height = pen.bounds[3] - max(0, pen.bounds[1])
    upm = max(16, min(16384, round(height / target)))
    font["head"].unitsPerEm = upm
    up, down = round(upm * 0.95), round(upm * 0.40)
    h, o = font["hhea"], font["OS/2"]
    h.ascent, h.descent, h.lineGap = up, -down, 0
    o.sTypoAscender, o.sTypoDescender, o.sTypoLineGap = up, -down, 0
    o.usWinAscent, o.usWinDescent = up, down
    for r in font["name"].names:      # modified copies must not use the original name
        if r.nameID in (1, 4, 6):
            r.string = "Dakbaksho-" + out
    path = os.path.join(OUT, out + ".ttf")
    font.save(path)
    print(f"{name:18} {out} upm={upm:5} glyphs={len(font.getGlyphOrder()):4} {os.path.getsize(path)//1024} KB")
