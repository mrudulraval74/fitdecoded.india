# Draws the flat FitDecoded mark (white F, lime D, lime barbell on charcoal). Run from the repo root: python tools/brand/make_icon.py <out-folder>
import sys
from PIL import Image, ImageDraw, ImageFont
LIME=(184,243,107); WHITE=(255,255,255); CH=(16,23,25); CH2=(27,38,41)

def mark(S, tile=True, radius_ratio=0.225):
    """Flat FitDecoded mark: bold white F + lime D over a lime barbell, on a charcoal tile. No glow."""
    im=Image.new('RGBA',(S,S),(0,0,0,0)); d=ImageDraw.Draw(im)
    if tile:
        bg=Image.new('RGBA',(S,S)); bd=ImageDraw.Draw(bg)
        for y in range(S):
            t=y/S; bd.line([(0,y),(S,y)],fill=tuple(int(CH2[i]*(1-t)+CH[i]*t) for i in range(3))+(255,))
        m=Image.new('L',(S,S),0); ImageDraw.Draw(m).rounded_rectangle((0,0,S-1,S-1),radius=int(S*radius_ratio),fill=255)
        im.paste(bg,(0,0),m)
    u=S/1024
    f=ImageFont.truetype('app/src/main/res/font/space_grotesk.ttf',int(500*u)); f.set_variation_by_axes([700])
    fw=d.textlength('F',font=f); dw=d.textlength('D',font=f); gap=int(-14*u)
    x=(S-(fw+gap+dw))/2
    top=f.getbbox('F')[1]; y=int(250*u)-top
    d.text((x,y),'F',font=f,fill=WHITE)
    d.text((x+fw+gap,y),'D',font=f,fill=LIME)
    by=int(790*u); x0=int(285*u); x1=S-int(285*u); r=lambda v:int(v*u)
    d.rounded_rectangle((x0,by-r(14),x1,by+r(14)),radius=r(14),fill=LIME)                  # bar
    for s,px in ((-1,x0),(1,x1)):
        d.rounded_rectangle(sorted([px+s*r(10),px+s*r(44)])[0:1]+[by-r(70)]+sorted([px+s*r(10),px+s*r(44)])[1:2]+[by+r(70)],radius=r(12),fill=LIME)   # big plate
        d.rounded_rectangle(sorted([px+s*r(58),px+s*r(84)])[0:1]+[by-r(44)]+sorted([px+s*r(58),px+s*r(84)])[1:2]+[by+r(44)],radius=r(10),fill=LIME)   # small plate
    return im

if __name__=='__main__':
    sc=sys.argv[1]
    im=mark(1024); im.save(sc+'/icon-flat.png')
    old=Image.open('owner-web/public/brand/logo.png').convert('RGBA').resize((360,360),Image.LANCZOS)
    new=im.resize((360,360),Image.LANCZOS); small=im.resize((72,72),Image.LANCZOS); tiny=im.resize((32,32),Image.LANCZOS)
    cmp=Image.new('RGBA',(960,420),(12,18,20,255)); cmp.paste(old,(30,30),old); cmp.paste(new,(430,30),new)
    cmp.paste(small,(830,60),small); cmp.paste(tiny,(850,170),tiny)
    cmp.save(sc+'/icon-compare.png')
