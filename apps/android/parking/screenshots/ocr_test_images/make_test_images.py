import random, sys
from PIL import Image, ImageDraw, ImageFont, ImageFilter
out=sys.argv[1]
random.seed(7)
F='/System/Library/Fonts/AppleSDGothicNeo.ttc'
def font(sz, idx=6):
    try: return ImageFont.truetype(F, sz, index=idx)
    except Exception: return ImageFont.truetype(F, sz)
def concrete(w,h,base=(150,148,142)):
    im=Image.new('RGB',(w,h),base)
    px=im.load()
    for y in range(0,h,2):
        for x in range(0,w,2):
            n=random.randint(-14,14)
            c=tuple(max(0,min(255,v+n)) for v in base)
            px[x,y]=c
    im=im.filter(ImageFilter.GaussianBlur(1.2))
    d=ImageDraw.Draw(im)
    # 바닥
    d.polygon([(0,h*0.78),(w,h*0.74),(w,h),(0,h)],fill=(92,96,98))
    for i in range(5):
        d.line([(i*w/4, h), (w*0.5+(i-2)*60, h*0.76)], fill=(220,205,90), width=6)
    return im
def center(d, box, text, f, fill):
    l,t,r,b=d.textbbox((0,0),text,font=f)
    x=(box[0]+box[2]-(r-l))/2-l; y=(box[1]+box[3]-(b-t))/2-t
    d.text((x,y),text,font=f,fill=fill)

W,H=1200,1600
# 1. 기둥: B2 / C-17
im=concrete(W,H)
d=ImageDraw.Draw(im)
d.rectangle([330,0,870,int(H*0.77)],fill=(176,174,168))   # 기둥
d.rectangle([330,330,870,760],fill=(255,196,31))           # 노란 띠
center(d,(330,330,870,760),'B2',font(330),(20,20,22))
d.rectangle([380,800,820,1010],fill=(245,245,240))
center(d,(380,800,820,1010),'C-17',font(170),(20,20,22))
d.rectangle([60,120,300,220],fill=(20,140,70)); center(d,(60,120,300,220),'EXIT →',font(64),(255,255,255))
im=im.rotate(3,resample=Image.BICUBIC,fillcolor=(120,120,118)).filter(ImageFilter.GaussianBlur(1.4))
im.save(f'{out}/pillar_b2_c17.jpg',quality=88)

# 2. 벽 안내판: 지하2층 C구역 17
im=concrete(W,H,(160,158,150))
d=ImageDraw.Draw(im)
d.rounded_rectangle([90,360,1110,900],radius=30,fill=(18,92,62))
center(d,(90,380,1110,640),'지하2층',font(190),(255,255,255))
center(d,(90,640,1110,880),'C구역 17',font(170),(255,214,60))
d.rectangle([140,1000,620,1090],fill=(240,240,236)); center(d,(140,1000,620,1090),'엘리베이터 ←',font(60),(30,30,30))
im=im.rotate(-2,resample=Image.BICUBIC,fillcolor=(120,120,118)).filter(ImageFilter.GaussianBlur(1.0))
im.save(f'{out}/wall_jiha2_c17.jpg',quality=88)

# 3. 글자 없음
im=concrete(W,H)
d=ImageDraw.Draw(im)
d.rounded_rectangle([200,700,1000,1180],radius=80,fill=(60,70,90))
d.ellipse([260,1080,440,1260],fill=(25,25,25)); d.ellipse([760,1080,940,1260],fill=(25,25,25))
im.filter(ImageFilter.GaussianBlur(1.5)).save(f'{out}/no_text.jpg',quality=88)
