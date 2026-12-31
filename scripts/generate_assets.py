#!/usr/bin/env python3
"""Generate v1.3.0 volumetric 3D-plane VFX models & animated 2D flipbook textures
matching the reference God Wand video for Radiant Ki (Fabric 0.20.1 / MC 26.2).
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

def glow(base, layer, r=5.0):
    return Image.alpha_composite(Image.alpha_composite(base, layer.filter(ImageFilter.GaussianBlur(r))), layer)

def make_beam_tex(name: str, vertical: bool = True, seed: int = 77):
    w, h = (128, 256) if vertical else (256, 128); frames = []
    for f in range(8):
        phase = f / 8.0 * math.tau; pulse = 1.0 + 0.08 * math.sin(phase * 2)
        img = Image.new("RGBA", (w, h), (0, 0, 0, 0)); gl = Image.new("RGBA", (w, h), (0, 0, 0, 0)); co = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        gd, cd = ImageDraw.Draw(gl), ImageDraw.Draw(co)
        if vertical:
            cx = w // 2
            for bw, col in [(52*pulse,(10,120,255,85)),(40*pulse,(30,190,255,160)),(26*pulse,(125,240,255,225)),(16*pulse,(240,253,255,255)),(10*pulse,(255,255,255,255))]:
                gd.rectangle([cx-bw,0,cx+bw,h],fill=col)
            rng = random.Random(seed)
            for i in range(14):
                xo=rng.uniform(-38,38); bl=rng.uniform(45,100); yp=h-((f/8.0+i*0.17)%1.0)*(h+bl)
                cd.rectangle([cx+xo-2,yp,cx+xo+2,yp+bl],fill=(225,252,255,220))
            for st in (0, math.pi):
                cd.line([(cx+math.sin((y/h)*math.tau*2+phase+st)*32, y) for y in range(0, h+1, 8)], fill=(115,238,255,210), width=4)
        else:
            cy = h // 2
            for bh, col in [(52*pulse,(10,120,255,95)),(38*pulse,(35,195,255,175)),(25*pulse,(130,242,255,230)),(15*pulse,(245,254,255,255)),(9*pulse,(255,255,255,255))]:
                gd.rectangle([0,cy-bh,w,cy+bh],fill=col)
            rng = random.Random(seed)
            for i in range(14):
                yo=rng.uniform(-36,36); bl=rng.uniform(45,100); xp=((f/8.0+i*0.17)%1.0)*(w+bl)-bl
                cd.rectangle([xp,cy+yo-2,xp+bl,cy+yo+2],fill=(225,253,255,225))
            for st in (0, math.pi):
                cd.line([(x, cy+math.sin((x/w)*math.tau*2-phase+st)*30) for x in range(0, w+1, 8)], fill=(125,240,255,215), width=4)
        frames.append(glow(glow(img, gl, 7.0), co, 2.0))
    stack_frames(frames, TEX_ITEM / f"{name}.png", 1, True)

def make_aura_flame(seed=42):
    size = 128; cx = size // 2; frames = []
    for f in range(8):
        rng = random.Random(seed + f * 37); phase = f / 8.0 * math.tau
        base = Image.new("RGBA",(size,size),(0,0,0,0)); outer = Image.new("RGBA",(size,size),(0,0,0,0)); core = Image.new("RGBA",(size,size),(0,0,0,0))
        od, cd = ImageDraw.Draw(outer), ImageDraw.Draw(core)
        for i in range(11):
            bx = cx + ((i-5)*8.5+math.sin(phase+i)*4)*0.85; ht = 82+26*math.sin(phase*2+i*1.6)+rng.uniform(-5,6); wd = 15+rng.uniform(-2,4)
            pts=[(bx+math.sin(s/12*5-phase+i)*(4+7*s/12)-wd*(1-s/12)**0.72, size-2-s/12*ht) for s in range(13)]
            pts+=[(bx+math.sin(s/12*5-phase+i)*(4+7*s/12)+wd*(1-s/12)**0.72, size-2-s/12*ht) for s in range(12,-1,-1)]
            od.polygon(pts, fill=(18,130,255,int(150+45*math.sin(phase+i))))
        for i in range(8):
            bx = cx + ((i-3.5)*7.5+math.cos(phase+i)*3.5)*0.72; ht = 66+22*math.cos(phase*2+i*1.3)+rng.uniform(-3,5); wd = 10+rng.uniform(-2,3)
            pts=[(bx+math.sin(s/10*6-phase*1.5+i)*(3+5*s/10)-wd*(1-s/10)**0.78, size-2-s/10*ht) for s in range(11)]
            pts+=[(bx+math.sin(s/10*6-phase*1.5+i)*(3+5*s/10)+wd*(1-s/10)**0.78, size-2-s/10*ht) for s in range(10,-1,-1)]
            cd.polygon(pts, fill=(95,238,255,215))
        cd.ellipse([cx-20,size-48,cx+20,size], fill=(235,253,255,230))
        frames.append(glow(glow(base, outer, 6.5), core, 2.5))
    stack_frames(frames, TEX_ITEM / "vfx_aura_flame.png", 2, True)

def make_ground_crater(seed=99):
    size = 256; cx = cy = size // 2; frames = []
    for f in range(8):
        phase = f/8.0*math.tau; pulse = 0.95+0.06*math.sin(phase)
        base=Image.new("RGBA",(size,size),(0,0,0,0)); gl=Image.new("RGBA",(size,size),(0,0,0,0)); cr=Image.new("RGBA",(size,size),(0,0,0,0))
        gd, cd = ImageDraw.Draw(gl), ImageDraw.Draw(cr)
        gd.ellipse([cx-120*pulse,cy-120*pulse,cx+120*pulse,cy+120*pulse],fill=(20,145,255,75))
        for r, w, col in [(110*pulse,16,(30,185,255,165)),(98*pulse,8,(185,248,255,235)),(68*(2-pulse),6,(90,228,255,195)),(40*pulse,10,(245,255,255,245))]:
            gd.ellipse([cx-r,cy-r,cx+r,cy+r],outline=col,width=w)
            cd.ellipse([cx-r,cy-r,cx+r,cy+r],outline=(245,254,255,min(255,col[3]+20)),width=max(2,w//2))
        rng = random.Random(seed)
        for i in range(14):
            a=i*(math.tau/14.0)+rng.uniform(-0.12,0.12); pts=[(cx+math.cos(a)*20,cy+math.sin(a)*20)]
            for s in range(6):
                d=20+(s+1)*16*pulse; pts.append((cx+math.cos(a+rng.uniform(-0.16,0.16))*d,cy+math.sin(a+rng.uniform(-0.16,0.16))*d))
            gd.line(pts,fill=(45,205,255,210),width=5); cd.line(pts,fill=(235,253,255,235),width=2)
        frames.append(glow(glow(base, gl, 8.0), cr, 1.5))
    stack_frames(frames, TEX_ITEM / "vfx_ground_crater.png", 2, True)

def make_shockwave_ring():
    size = 128; cx = cy = size // 2; frames = []
    for f in range(6):
        t = f / 5.0
        base=Image.new("RGBA",(size,size),(0,0,0,0)); gl=Image.new("RGBA",(size,size),(0,0,0,0)); cr=Image.new("RGBA",(size,size),(0,0,0,0))
        gd, cd = ImageDraw.Draw(gl), ImageDraw.Draw(cr)
        r = 46+t*10; al = int(245*(1.0-0.25*t))
        gd.ellipse([cx-r,cy-r,cx+r,cy+r],outline=(30,195,255,al),width=11); cd.ellipse([cx-r,cy-r,cx+r,cy+r],outline=(245,254,255,al),width=4)
        frames.append(glow(glow(base, gl, 4.5), cr, 1.0))
    stack_frames(frames, TEX_ITEM / "vfx_shockwave_ring.png", 2, True)

def make_spirit_orb(seed=777):
    size = 128; cx = cy = size // 2; frames = []
    for f in range(8):
        phase = f/8.0*math.tau; pulse = 0.94+0.08*math.sin(phase*2)
        base=Image.new("RGBA",(size,size),(0,0,0,0)); gl=Image.new("RGBA",(size,size),(0,0,0,0)); co=Image.new("RGBA",(size,size),(0,0,0,0))
        gd, cd = ImageDraw.Draw(gl), ImageDraw.Draw(co)
        for r, col in [(58*pulse,(15,130,255,110)),(48*pulse,(45,208,255,195)),(38*pulse,(165,246,255,235)),(28*pulse,(255,255,255,255))]:
            gd.ellipse([cx-r,cy-r,cx+r,cy+r],fill=col)
        for i in range(4):
            sd=(f*45+i*90)%360; r=46+(i%2)*7; cd.arc([cx-r,cy-r,cx+r,cy+r],start=sd,end=sd+85,fill=(215,252,255,240),width=3)
        cd.ellipse([cx-25*pulse,cy-25*pulse,cx+25*pulse,cy+25*pulse],fill=(255,255,255,255))
        frames.append(glow(glow(base, gl, 7.5), co, 1.8))
    stack_frames(frames, TEX_ITEM / "vfx_spirit_orb.png", 2, True)

def make_lightning_arc(seed=2026):
    size = 128; frames = []
    for f in range(6):
        rng = random.Random(seed + f * 97)
        base=Image.new("RGBA",(size,size),(0,0,0,0)); gl=Image.new("RGBA",(size,size),(0,0,0,0)); cr=Image.new("RGBA",(size,size),(0,0,0,0))
        gd, cd = ImageDraw.Draw(gl), ImageDraw.Draw(cr)
        def bolt(p0, p1, w):
            pts=[p0]
            for i in range(1,7):
                t=i/7; pts.append((max(6,min(size-6,p0[0]+(p1[0]-p0[0])*t+rng.uniform(-16,16))),max(6,min(size-6,p0[1]+(p1[1]-p0[1])*t+rng.uniform(-8,8)))))
            pts.append(p1); gd.line(pts,fill=(45,205,255,235),width=w+6); cd.line(pts,fill=(245,254,255,255),width=max(2,w))
            m=pts[3]; e=(max(8,min(size-8,m[0]+rng.uniform(-34,34))),max(8,min(size-8,m[1]+rng.uniform(12,34))))
            gd.line([m,e],fill=(60,225,255,195),width=4); cd.line([m,e],fill=(235,253,255,240),width=1)
        bolt((64+rng.uniform(-14,14),4),(64+rng.uniform(-14,14),size-4),3)
        bolt((18+rng.uniform(-8,12),20),(size-18+rng.uniform(-12,8),size-20),2)
        frames.append(glow(glow(base, gl, 5.0), cr, 1.0))
    stack_frames(frames, TEX_ITEM / "vfx_lightning_arc.png", 1, False)

def make_icons():
    size = 32; frames = []
    for f in range(4):
        phase=f/4.0*math.tau; img=Image.new("RGBA",(size,size),(0,0,0,0)); d=ImageDraw.Draw(img)
        d.line([(5,27),(22,10)],fill=(35,45,70,255),width=4); d.line([(6,26),(22,10)],fill=(235,195,85,255),width=2); d.ellipse([3,24,9,30],fill=(120,235,255,255))
        gl=Image.new("RGBA",(size,size),(0,0,0,0)); r=6+math.sin(phase)*1.2; ImageDraw.Draw(gl).ellipse([23-r,8-r,23+r,8+r],fill=(40,205,255,210))
        img=Image.alpha_composite(img,gl.filter(ImageFilter.GaussianBlur(2.2))); d=ImageDraw.Draw(img)
        d.ellipse([19,4,27,12],fill=(120,240,255,255)); d.ellipse([21,6,25,10],fill=(255,255,255,255)); frames.append(img)
    stack_frames(frames, TEX_ITEM / "god_wand.png", 3, True); frames[0].resize((128,128),Image.Resampling.NEAREST).save(ASSETS/"icon.png","PNG")
    for name in ("skill_awakening","skill_kiblast","skill_flight","skill_spiritbomb"):
        fs=[]
        for f in range(4):
            ph=f/4.0*math.tau; im=Image.new("RGBA",(size,size),(0,0,0,0)); gl=Image.new("RGBA",(size,size),(0,0,0,0)); d,gd=ImageDraw.Draw(im),ImageDraw.Draw(gl)
            if name=="skill_awakening":
                pw=5+math.sin(ph)*1.5; gd.rectangle([16-pw,2,16+pw,30],fill=(40,200,255,215)); d.rectangle([14,2,18,30],fill=(220,252,255,255)); d.ellipse([6,21,26,29],outline=(100,235,255,255),width=2)
            elif name=="skill_kiblast":
                r=7+math.sin(ph)*1.1; gd.rectangle([12,16-r/2,30,16+r/2],fill=(40,205,255,215)); gd.ellipse([9-r,16-r,9+r,16+r],fill=(45,210,255,235)); d.rectangle([10,13,30,19],fill=(225,253,255,255)); d.ellipse([4,11,14,21],fill=(255,255,255,255))
            elif name=="skill_flight":
                dx=int(math.sin(ph)*2); gd.polygon([(4+dx,24),(24+dx,6),(20+dx,18),(28+dx,20)],fill=(40,205,255,215)); d.polygon([(6+dx,22),(24+dx,7),(18+dx,17),(26+dx,19)],fill=(220,252,255,255))
            else:
                r=10+math.sin(ph)*1.2; gd.ellipse([16-r-2,16-r-2,16+r+2,16+r+2],fill=(35,185,255,215)); d.ellipse([16-r,16-r,16+r,16+r],fill=(120,240,255,255)); d.ellipse([10,10,22,22],fill=(255,255,255,255))
            fs.append(Image.alpha_composite(gl.filter(ImageFilter.GaussianBlur(2.0)),im))
        stack_frames(fs, TEX_ITEM / f"{name}.png", 3, True)

def vertical_cross_elements(y0, y1, half_w, angles):
    els=[]
    for ang in angles:
        el={"from":[8-half_w,y0,8],"to":[8+half_w,y1,8],"faces":{"north":{"uv":[0,0,16,16],"texture":"#tex"},"south":{"uv":[0,0,16,16],"texture":"#tex"}}}
        if ang!=0: el["rotation"]={"origin":[8,8,8],"axis":"y","angle":ang}
        els.append(el)
    return els

def make_defs():
    for name in ("god_wand","skill_awakening","skill_kiblast","skill_flight","skill_spiritbomb"):
        write_json(ITEMS_DEF/f"{name}.json",{"model":{"type":"minecraft:model","model":f"radiantki:item/{name}"}})
        write_json(MODELS_ITEM/f"{name}.json",{"parent":"minecraft:item/handheld" if name=="god_wand" else "minecraft:item/generated","textures":{"layer0":f"radiantki:item/{name}"}})
    pillar_els = vertical_cross_elements(0,16,8,[-45,-22.5,0,22.5,45]) + [{"from":[8,0,0],"to":[8,16,16],"faces":{"east":{"uv":[0,0,16,16],"texture":"#tex"},"west":{"uv":[0,0,16,16],"texture":"#tex"}}}]
    write_json(ITEMS_DEF/"vfx_pillar_beam.json",{"model":{"type":"minecraft:model","model":"radiantki:item/vfx_pillar_beam"}})
    write_json(MODELS_ITEM/"vfx_pillar_beam.json",{"textures":{"tex":"radiantki:item/vfx_pillar_beam"},"elements":pillar_els})
    kame_els=[]
    for ang in (-45,0,45):
        el={"from":[0,8,8],"to":[16,8,24],"faces":{"up":{"uv":[0,0,16,16],"texture":"#tex"},"down":{"uv":[0,0,16,16],"texture":"#tex"}}}
        if ang!=0: el["rotation"]={"origin":[8,8,8],"axis":"z","angle":ang}
        kame_els.append(el)
    kame_els.append({"from":[8,0,8],"to":[8,16,24],"faces":{"east":{"uv":[0,0,16,16],"texture":"#tex"},"west":{"uv":[0,0,16,16],"texture":"#tex"}}})
    for name in ("vfx_kame_beam","vfx_flight_trail"):
        write_json(ITEMS_DEF/f"{name}.json",{"model":{"type":"minecraft:model","model":f"radiantki:item/{name}"}})
        write_json(MODELS_ITEM/f"{name}.json",{"textures":{"tex":"radiantki:item/vfx_kame_beam"},"elements":kame_els})
    orb_els=[
        {"from":[0,0,8],"to":[16,16,8],"faces":{"north":{"uv":[0,0,16,16],"texture":"#tex"},"south":{"uv":[0,0,16,16],"texture":"#tex"}}},
        {"from":[8,0,0],"to":[8,16,16],"faces":{"east":{"uv":[0,0,16,16],"texture":"#tex"},"west":{"uv":[0,0,16,16],"texture":"#tex"}}},
        {"from":[0,8,0],"to":[16,8,16],"faces":{"up":{"uv":[0,0,16,16],"texture":"#tex"},"down":{"uv":[0,0,16,16],"texture":"#tex"}}},
        {"from":[0,0,8],"to":[16,16,8],"rotation":{"origin":[8,8,8],"axis":"y","angle":45},"faces":{"north":{"uv":[0,0,16,16],"texture":"#tex"},"south":{"uv":[0,0,16,16],"texture":"#tex"}}},
        {"from":[0,0,8],"to":[16,16,8],"rotation":{"origin":[8,8,8],"axis":"y","angle":-45},"faces":{"north":{"uv":[0,0,16,16],"texture":"#tex"},"south":{"uv":[0,0,16,16],"texture":"#tex"}}},
    ]
    write_json(ITEMS_DEF/"vfx_spirit_orb.json",{"model":{"type":"minecraft:model","model":"radiantki:item/vfx_spirit_orb"}})
    write_json(MODELS_ITEM/"vfx_spirit_orb.json",{"textures":{"tex":"radiantki:item/vfx_spirit_orb"},"elements":orb_els})
    aura_els=vertical_cross_elements(0,16,8,[-45,0,45])+[{"from":[8,0,0],"to":[8,16,16],"faces":{"east":{"uv":[0,0,16,16],"texture":"#tex"},"west":{"uv":[0,0,16,16],"texture":"#tex"}}}]
    write_json(ITEMS_DEF/"vfx_aura_flame.json",{"model":{"type":"minecraft:model","model":"radiantki:item/vfx_aura_flame"}})
    write_json(MODELS_ITEM/"vfx_aura_flame.json",{"textures":{"tex":"radiantki:item/vfx_aura_flame"},"elements":aura_els})
    write_json(ITEMS_DEF/"vfx_lightning_arc.json",{"model":{"type":"minecraft:model","model":"radiantki:item/vfx_lightning_arc"}})
    write_json(MODELS_ITEM/"vfx_lightning_arc.json",{"textures":{"tex":"radiantki:item/vfx_lightning_arc"},"elements":vertical_cross_elements(0,16,8,[-45,45])})
    for name in ("vfx_ground_crater","vfx_shockwave_ring"):
        write_json(ITEMS_DEF/f"{name}.json",{"model":{"type":"minecraft:model","model":f"radiantki:item/{name}"}})
        write_json(MODELS_ITEM/f"{name}.json",{"textures":{"tex":f"radiantki:item/{name}"},"elements":[{"from":[0,8,0],"to":[16,8,16],"faces":{"up":{"uv":[0,0,16,16],"texture":"#tex"},"down":{"uv":[0,0,16,16],"texture":"#tex"}}}]})
    write_json(LANG/"en_us.json",{"item.radiantki.god_wand":"§bGod Wand (Radiant Ki)","item.radiantki.skill_awakening":"§bGod Ki Awakening","item.radiantki.skill_kiblast":"§bKi Wave (Kamehameha)","item.radiantki.skill_flight":"§bBurst Flight","item.radiantki.skill_spiritbomb":"§bSpirit Bomb (Nova)"})
    write_json(LANG/"vi_vn.json",{"item.radiantki.god_wand":"§bGậy Thần (Radiant Ki)","item.radiantki.skill_awakening":"§bThức Tỉnh God Ki","item.radiantki.skill_kiblast":"§bSóng Ki (Kamehameha)","item.radiantki.skill_flight":"§bLướt Bay Ki Siêu Tốc","item.radiantki.skill_spiritbomb":"§bQuả Cầu Kênh Khi"})

if __name__ == "__main__":
    ensure_dirs(); make_beam_tex("vfx_pillar_beam",True,1337); make_beam_tex("vfx_kame_beam",False,888)
    make_aura_flame(); make_ground_crater(); make_shockwave_ring(); make_spirit_orb(); make_lightning_arc()
    make_icons(); make_defs(); print("Generated v1.3.0 volumetric 3D VFX assets.")
