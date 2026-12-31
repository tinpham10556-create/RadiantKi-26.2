#!/usr/bin/env python3
"""Generate animated 2D VFX flipbook spritesheets, .mcmeta, item definitions,
models, lang files, and mod icon for Radiant Ki (Fabric 0.20.1 / MC 26.2).
"""
import json, math, random
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "src" / "main" / "resources" / "assets" / "radiantki"
TEX_ITEM = ASSETS / "textures" / "item"
ITEMS_DEF = ASSETS / "items"
MODELS_ITEM = ASSETS / "models" / "item"
LANG = ASSETS / "lang"

def ensure_dirs():
    for d in (TEX_ITEM, ITEMS_DEF, MODELS_ITEM, LANG):
        d.mkdir(parents=True, exist_ok=True)

def write_json(path: Path, data: dict):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")

def stack_frames(frames, out_path: Path, frametime: int = 2, interpolate: bool = True):
    w, h = frames[0].size
    sheet = Image.new("RGBA", (w, h * len(frames)), (0, 0, 0, 0))
    for i, f in enumerate(frames):
        sheet.paste(f, (0, i * h))
    sheet.save(out_path, "PNG")
    meta = {"animation": {"frametime": frametime, "interpolate": interpolate}}
    out_path.with_suffix(".png.mcmeta").write_text(json.dumps(meta, indent=2) + "\n", encoding="utf-8")

def glow_composite(base, layer, blur_r=4.0):
    return Image.alpha_composite(Image.alpha_composite(base, layer.filter(ImageFilter.GaussianBlur(blur_r))), layer)

def make_aura_flame(seed=42):
    size = 128; cx = size // 2; frames = []
    for f in range(8):
        rng = random.Random(seed + f * 37); phase = f / 8.0 * math.tau
        base = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        outer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        core = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        od, cd = ImageDraw.Draw(outer), ImageDraw.Draw(core)
        for i in range(9):
            bx = cx + ((i - 4) * 9.5 + math.sin(phase + i * 1.1) * 5) * 0.9
            ht = 72 + 28 * math.sin(phase * 2 + i * 1.7) + rng.uniform(-6, 8)
            wd = 16 + rng.uniform(-3, 5)
            pts = [(bx + math.sin(s/12*5 - phase + i)*(5+8*s/12) - wd*(1-s/12)**0.72, size-6-s/12*ht) for s in range(13)]
            pts += [(bx + math.sin(s/12*5 - phase + i)*(5+8*s/12) + wd*(1-s/12)**0.72, size-6-s/12*ht) for s in range(12,-1,-1)]
            od.polygon(pts, fill=(20, 140, 255, int(135 + 45 * math.sin(phase + i))))
        for i in range(7):
            bx = cx + ((i - 3) * 8.0 + math.cos(phase + i) * 4) * 0.75
            ht = 56 + 22 * math.cos(phase * 2 + i * 1.3) + rng.uniform(-4, 6)
            wd = 11 + rng.uniform(-2, 3)
            pts = [(bx + math.sin(s/10*6 - phase*1.5 + i)*(3+6*s/10) - wd*(1-s/10)**0.8, size-6-s/10*ht) for s in range(11)]
            pts += [(bx + math.sin(s/10*6 - phase*1.5 + i)*(3+6*s/10) + wd*(1-s/10)**0.8, size-6-s/10*ht) for s in range(10,-1,-1)]
            cd.polygon(pts, fill=(85, 235, 255, 200))
        core_h = 38 + 10 * math.sin(phase * 2)
        cd.ellipse([cx - 18, size - 6 - core_h, cx + 18, size - 4], fill=(235, 252, 255, 235))
        for i in range(10):
            sp_t = ((f / 8.0) + i * 0.13) % 1.0
            sx, sy = cx + math.sin(i * 2.3 + phase) * 34, size - 12 - sp_t * 105
            r = max(1.0, (1.0 - sp_t) * 3.0)
            cd.ellipse([sx - r, sy - r, sx + r, sy + r], fill=(200, 250, 255, int(230 * (1 - sp_t))))
        frames.append(glow_composite(glow_composite(base, outer, 7.0), core, 2.8))
    stack_frames(frames, TEX_ITEM / "vfx_aura_flame.png", 2, True)

def make_ground_crater(seed=99):
    size = 256; cx = cy = size // 2; frames = []
    for f in range(8):
        phase = f / 8.0 * math.tau; pulse = 0.94 + 0.08 * math.sin(phase)
        base = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        gl = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        cr = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        gd, cd = ImageDraw.Draw(gl), ImageDraw.Draw(cr)
        for r, w, col in [(108*pulse,12,(20,145,255,110)),(92*pulse,7,(70,220,255,185)),(64*(2-pulse),5,(150,245,255,175)),(36*pulse,6,(235,252,255,210))]:
            gd.ellipse([cx-r,cy-r,cx+r,cy+r], outline=col, width=w)
            cd.ellipse([cx-r,cy-r,cx+r,cy+r], outline=(col[0],col[1],col[2],min(255,col[3]+50)), width=max(1,w//2))
        rot = phase * 0.5
        for i in range(16):
            a = rot + i * (math.tau / 16.0); r0 = 76 * pulse; r1 = (98 if i % 2 == 0 else 86) * pulse
            gd.line([(cx+math.cos(a)*r0,cy+math.sin(a)*r0),(cx+math.cos(a)*r1,cy+math.sin(a)*r1)], fill=(120,240,255,210), width=4)
        rng = random.Random(seed)
        for i in range(12):
            a = i*(math.tau/12.0)+rng.uniform(-0.14,0.14); pts=[(cx+math.cos(a)*18,cy+math.sin(a)*18)]
            for step in range(6):
                dist=18+(step+1)*15*pulse; j=rng.uniform(-0.16,0.16); pts.append((cx+math.cos(a+j)*dist,cy+math.sin(a+j)*dist))
            al=int(175+75*math.sin(phase*2+i)); gd.line(pts,fill=(40,200,255,al),width=5); cd.line(pts,fill=(225,252,255,al),width=2)
        cr_r=22*pulse
        gd.ellipse([cx-cr_r*1.4,cy-cr_r*1.4,cx+cr_r*1.4,cy+cr_r*1.4],fill=(40,210,255,160))
        cd.ellipse([cx-cr_r*0.7,cy-cr_r*0.7,cx+cr_r*0.7,cy+cr_r*0.7],fill=(245,255,255,235))
        frames.append(glow_composite(glow_composite(base, gl, 8.0), cr, 1.5))
    stack_frames(frames, TEX_ITEM / "vfx_ground_crater.png", 2, True)

def make_pillar_beam(seed=1337):
    w, h = 128, 256; cx = w // 2; frames = []
    for f in range(8):
        phase = f / 8.0 * math.tau; pulse = 1.0 + 0.1 * math.sin(phase * 2)
        base = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        gl = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        co = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        gd, cd = ImageDraw.Draw(gl), ImageDraw.Draw(co)
        for bw, col in [(46*pulse,(15,130,255,95)),(32*pulse,(55,215,255,155)),(18*pulse,(185,248,255,215)),(9*pulse,(255,255,255,245))]:
            gd.rectangle([cx-bw,0,cx+bw,h],fill=col)
        rng = random.Random(seed)
        for i in range(10):
            xo=rng.uniform(-34,34); bl=rng.uniform(35,75); yp=(h-((f/8.0+i*0.19)%1.0)*(h+bl))
            cd.rectangle([cx+xo-2,yp,cx+xo+2,yp+bl],fill=(220,252,255,215))
        for strand in (0, math.pi):
            pts=[(cx+math.sin((y/h)*math.tau*2.0+phase+strand)*28, y) for y in range(0, h+1, 8)]
            cd.line(pts, fill=(130,242,255,210), width=4)
        frames.append(glow_composite(glow_composite(base, gl, 7.5), co, 2.2))
    stack_frames(frames, TEX_ITEM / "vfx_pillar_beam.png", 2, True)

def make_shockwave_ring():
    size = 128; cx = cy = size // 2; frames = []
    for f in range(6):
        t = f / 5.0
        base = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        gl = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        cr = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        gd, cd = ImageDraw.Draw(gl), ImageDraw.Draw(cr)
        r=16+t*44; al=int(245*(1.0-0.55*t)); wd=max(2,int(10*(1.0-0.5*t)))
        gd.ellipse([cx-r,cy-r,cx+r,cy+r],outline=(35,195,255,al),width=wd+4)
        cd.ellipse([cx-r,cy-r,cx+r,cy+r],outline=(235,253,255,al),width=max(2,wd//2))
        if r>28:
            r2=r-12; gd.ellipse([cx-r2,cy-r2,cx+r2,cy+r2],outline=(90,230,255,int(al*0.65)),width=2)
        frames.append(glow_composite(glow_composite(base, gl, 4.5), cr, 1.0))
    stack_frames(frames, TEX_ITEM / "vfx_shockwave_ring.png", 2, True)

def make_spirit_orb(seed=777):
    size = 128; cx = cy = size // 2; frames = []
    for f in range(8):
        phase = f/8.0*math.tau; pulse = 0.92 + 0.1 * math.sin(phase*2)
        base = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        gl = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        co = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        gd, cd = ImageDraw.Draw(gl), ImageDraw.Draw(co)
        for r, col in [(54*pulse,(15,125,255,90)),(44*pulse,(45,200,255,165)),(32*pulse,(150,244,255,220)),(22*pulse,(255,255,255,255))]:
            gd.ellipse([cx-r,cy-r,cx+r,cy+r],fill=col)
        for i in range(4):
            sd=(f*45+i*90)%360; r=42+(i%2)*8; cd.arc([cx-r,cy-r,cx+r,cy+r],start=sd,end=sd+75,fill=(190,248,255,230),width=3)
        rng = random.Random(seed + f * 13)
        for i in range(6):
            a=phase+i*(math.tau/6.0); fl=48+rng.uniform(-6,10)
            cd.line([(cx,cy),(cx+math.cos(a)*fl,cy+math.sin(a)*fl)],fill=(230,253,255,175),width=2)
        cd.ellipse([cx-20*pulse,cy-20*pulse,cx+20*pulse,cy+20*pulse],fill=(255,255,255,255))
        frames.append(glow_composite(glow_composite(base, gl, 8.0), co, 2.0))
    stack_frames(frames, TEX_ITEM / "vfx_spirit_orb.png", 2, True)

def make_lightning_arc(seed=2026):
    size = 128; frames = []
    for f in range(6):
        rng = random.Random(seed + f * 97)
        base = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        gl = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        cr = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        gd, cd = ImageDraw.Draw(gl), ImageDraw.Draw(cr)
        def bolt(p0, p1, w):
            pts=[p0]
            for i in range(1,7):
                t=i/7; x=max(6,min(size-6,p0[0]+(p1[0]-p0[0])*t+rng.uniform(-16,16))); y=max(6,min(size-6,p0[1]+(p1[1]-p0[1])*t+rng.uniform(-8,8)))
                pts.append((x,y))
            pts.append(p1); gd.line(pts,fill=(45,200,255,225),width=w+5); cd.line(pts,fill=(240,253,255,255),width=max(1,w))
            mid=pts[3]; end=(max(8,min(size-8,mid[0]+rng.uniform(-34,34))),max(8,min(size-8,mid[1]+rng.uniform(14,36))))
            gd.line([mid,end],fill=(60,220,255,190),width=4); cd.line([mid,end],fill=(230,252,255,235),width=1)
        bolt((64+rng.uniform(-16,16),4),(64+rng.uniform(-16,16),size-4),3)
        bolt((16+rng.uniform(-8,12),18),(size-16+rng.uniform(-12,8),size-18),2)
        frames.append(glow_composite(glow_composite(base, gl, 5.5), cr, 1.0))
    stack_frames(frames, TEX_ITEM / "vfx_lightning_arc.png", 1, False)

def make_god_wand():
    size = 32; frames = []
    for f in range(4):
        phase = f / 4.0 * math.tau
        img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        d.line([(5,27),(22,10)],fill=(35,45,70,255),width=4); d.line([(6,26),(22,10)],fill=(235,195,85,255),width=2)
        d.ellipse([3,24,9,30],fill=(120,235,255,255))
        gl = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        r = 6 + math.sin(phase) * 1.2
        ImageDraw.Draw(gl).ellipse([23-r,8-r,23+r,8+r],fill=(40,205,255,210))
        img = Image.alpha_composite(img, gl.filter(ImageFilter.GaussianBlur(2.2)))
        d = ImageDraw.Draw(img)
        d.ellipse([19,4,27,12],fill=(120,240,255,255)); d.ellipse([21,6,25,10],fill=(255,255,255,255))
        sx, sy = 23 + math.cos(phase)*6.5, 8 + math.sin(phase)*6.5
        d.ellipse([sx-1.5,sy-1.5,sx+1.5,sy+1.5],fill=(230,253,255,255))
        frames.append(img)
    stack_frames(frames, TEX_ITEM / "god_wand.png", 3, True)
    frames[0].resize((128,128), Image.Resampling.NEAREST).save(ASSETS / "icon.png", "PNG")

def make_skill_icon(name: str, style: str):
    size = 32; frames = []
    for f in range(4):
        phase = f/4.0*math.tau; img=Image.new("RGBA",(size,size),(0,0,0,0)); gl=Image.new("RGBA",(size,size),(0,0,0,0))
        d, gd = ImageDraw.Draw(img), ImageDraw.Draw(gl)
        if style=="awakening":
            pw=5+math.sin(phase)*1.5; gd.rectangle([16-pw,2,16+pw,30],fill=(40,200,255,210))
            d.rectangle([14,2,18,30],fill=(210,250,255,255)); d.ellipse([6,21,26,29],outline=(100,235,255,255),width=2)
        elif style=="kiblast":
            r=7+math.sin(phase)*1.2; gd.rectangle([14,16-r/2,30,16+r/2],fill=(40,200,255,200)); gd.ellipse([10-r,16-r,10+r,16+r],fill=(45,210,255,230))
            d.rectangle([12,13,29,19],fill=(210,250,255,255)); d.ellipse([5,11,15,21],fill=(255,255,255,255))
        elif style=="flight":
            dx=int(math.sin(phase)*2); gd.polygon([(4+dx,24),(24+dx,6),(20+dx,18),(28+dx,20)],fill=(40,205,255,210))
            d.polygon([(6+dx,22),(24+dx,7),(18+dx,17),(26+dx,19)],fill=(220,252,255,255))
        elif style=="spiritbomb":
            r=10+math.sin(phase)*1.3; gd.ellipse([16-r-2,16-r-2,16+r+2,16+r+2],fill=(35,185,255,210))
            d.ellipse([16-r,16-r,16+r,16+r],fill=(120,240,255,255)); d.ellipse([10,10,22,22],fill=(255,255,255,255))
        frames.append(Image.alpha_composite(gl.filter(ImageFilter.GaussianBlur(2.0)), img))
    stack_frames(frames, TEX_ITEM / f"{name}.png", 3, True)

def make_defs():
    for name in ["god_wand","skill_awakening","skill_kiblast","skill_flight","skill_spiritbomb"]:
        write_json(ITEMS_DEF / f"{name}.json", {"model":{"type":"minecraft:model","model":f"radiantki:item/{name}"}})
        parent = "minecraft:item/handheld" if name=="god_wand" else "minecraft:item/generated"
        write_json(MODELS_ITEM / f"{name}.json", {"parent":parent,"textures":{"layer0":f"radiantki:item/{name}"}})
    for name in ["vfx_aura_flame","vfx_pillar_beam","vfx_spirit_orb","vfx_lightning_arc"]:
        write_json(ITEMS_DEF / f"{name}.json", {"model":{"type":"minecraft:model","model":f"radiantki:item/{name}"}})
        yt, yb = (24, -8) if name=="vfx_pillar_beam" else (16, 0)
        write_json(MODELS_ITEM / f"{name}.json", {"textures":{"tex":f"radiantki:item/{name}"},"elements":[{"from":[0,yb,8],"to":[16,yt,8],"faces":{"north":{"uv":[0,0,16,16],"texture":"#tex"},"south":{"uv":[0,0,16,16],"texture":"#tex"}}}]})
    for name in ["vfx_ground_crater","vfx_shockwave_ring"]:
        write_json(ITEMS_DEF / f"{name}.json", {"model":{"type":"minecraft:model","model":f"radiantki:item/{name}"}})
        write_json(MODELS_ITEM / f"{name}.json", {"textures":{"tex":f"radiantki:item/{name}"},"elements":[{"from":[0,8,0],"to":[16,8,16],"faces":{"up":{"uv":[0,0,16,16],"texture":"#tex"},"down":{"uv":[0,0,16,16],"texture":"#tex"}}}]})
    write_json(LANG / "en_us.json", {"item.radiantki.god_wand":"§bGod Wand (Radiant Ki)","item.radiantki.skill_awakening":"§bGod Ki Awakening","item.radiantki.skill_kiblast":"§bKi Wave (Kamehameha)","item.radiantki.skill_flight":"§bBurst Flight","item.radiantki.skill_spiritbomb":"§bSpirit Bomb (Nova)"})
    write_json(LANG / "vi_vn.json", {"item.radiantki.god_wand":"§bGậy Thần (Radiant Ki)","item.radiantki.skill_awakening":"§bThức Tỉnh God Ki","item.radiantki.skill_kiblast":"§bSóng Ki (Kamehameha)","item.radiantki.skill_flight":"§bLướt Bay Ki Siêu Tốc","item.radiantki.skill_spiritbomb":"§bQuả Cầu Kênh Khi"})

if __name__ == "__main__":
    ensure_dirs(); make_aura_flame(); make_ground_crater(); make_pillar_beam(); make_shockwave_ring()
    make_spirit_orb(); make_lightning_arc(); make_god_wand()
    for n, s in [("skill_awakening","awakening"),("skill_kiblast","kiblast"),("skill_flight","flight"),("skill_spiritbomb","spiritbomb")]:
        make_skill_icon(n, s)
    make_defs(); print("Assets generated.")
