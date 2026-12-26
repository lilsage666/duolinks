from PIL import Image,ImageDraw,ImageFont,ImageFilter
import numpy as np, math, hashlib, json, zipfile
from pathlib import Path
P=Path(__file__).parent;W,H=1920,1080
rng=np.random.default_rng(97); X,Y=np.meshgrid(np.linspace(0,1,W,dtype=np.float32),np.linspace(0,1,H,dtype=np.float32))
def color(v): return np.array(v,np.float32)
def mix(a,b,t): return a+(b-a)*t[...,None]
def smooth(a,b,t):return np.clip((t-a)/(b-a),0,1)**2*(3-2*np.clip((t-a)/(b-a),0,1))
def noise(w,h,seed):
 r=np.random.default_rng(seed).random((h,w));return np.asarray(Image.fromarray(np.uint8(r*255)).resize((W,H),Image.Resampling.BICUBIC),np.float32)/255
def fractal(seed):
 return (.43*noise(8,5,seed)+.25*noise(18,12,seed+1)+.16*noise(45,25,seed+2)+.10*noise(100,60,seed+3)+.06*noise(240,130,seed+4))
def grade(img,grain=.55):
 img+=rng.normal(0,grain,(H,W,1)).astype(np.float32)
 return Image.fromarray(np.uint8(np.clip(img,0,255)),'RGB')
def gauss(cx,cy,sx,sy):return np.exp(-(((X-cx)/sx)**2+((Y-cy)/sy)**2)/2)
def ridgeline(seed,center,amp,peaks):
 r=np.random.default_rng(seed);x=np.linspace(0,1,W)
 v=np.zeros(W)
 for cx,height,width in peaks:v+=height*np.exp(-abs((x-cx)/width)**1.55)
 for n,a in [(12,.54),(27,.24),(54,.12),(110,.05),(220,.022)]:
  knots=np.linspace(0,1,n);v+=a*np.interp(x,knots,r.uniform(-1,1,n))
 return center-amp*v
def mountain(img,seed,center,amp,peaks,base,lit,tex,fade=1):
 ridge=ridgeline(seed,center,amp,peaks)
 d=Y-ridge[None,:]; mask=smooth(-.001,.002,d)*fade
 slope=np.gradient(ridge);shade=np.clip(.46-slope[None,:]*3250,.0,1)
 fog=np.exp(-np.maximum(d,0)*15)
 material=mix(color(base),color(lit),np.clip(fog*.5+shade*.2+(tex-.5)*.25,0,1))
 material+=((tex-.5)*7)[...,None]
 return mix(img,material,mask)
def landscape(night):
 seed=100 if night else 200;tex=fractal(seed); horizon=.605
 if night:
  sky=mix(color((16,28,49)),color((73,99,119)),smooth(0,.72,Y));cx=.72;cy=.215;rad=.048
  sky+=gauss(cx,cy,.16,.22)[...,None]*color([29,39,49])
  cloud=(noise(16,10,seed+12)*.58+noise(36,16,seed+13)*.42); mist=smooth(.49,.73,cloud)*gauss(.55,.43,.7,.27)
  sky=mix(sky,color([115,133,146]),mist*.14)
  rr=np.sqrt(((X-cx)*W/H)**2+(Y-cy)**2); disc=1-smooth(rad-.002,rad+.001,rr)
  moon_surface=3*np.sin(X*920)*np.sin(Y*650)+6*(tex-.5)
  sky=mix(sky,color([222,225,218])+moon_surface[...,None],disc)
  for i in range(65):
   px,py=rng.uniform(.03,.98),rng.uniform(.02,.36)
   if abs(px-cx)<.07 and abs(py-cy)<.08:continue
   gx=gauss(px,py,rng.uniform(.00025,.0006),rng.uniform(.0004,.0008))*rng.uniform(4,15)
   sky+=gx[...,None]
  img=sky.copy()
  specs=[
  (1,.552,.084,[(.19,1.7,.23),(.58,1.24,.22),(.91,1.2,.23)],(54,72,93),(89,111,129),.85),
  (2,.584,.115,[(.04,1.6,.17),(.35,.82,.23),(.86,1.1,.17)],(35,53,73),(66,86,104),.96),
  (3,.602,.146,[(.07,1.75,.18),(.98,1.5,.14),(.42,.28,.29)],(22,38,57),(49,70,88),1),
  (4,.606,.12,[(.0,2,.10),(.99,1.55,.13)],(18,30,47),(35,53,70),1)]
 else:
  sky=mix(color((63,48,79)),color((219,133,93)),smooth(0,.65,Y));sky=mix(sky,color((240,177,108)),gauss(.65,.53,.28,.24)*.58)
  cx=.64;cy=.493;rad=.045;rr=np.sqrt(((X-cx)*W/H)**2+(Y-cy)**2);disc=1-smooth(rad-.0015,rad+.001,rr)
  sky+=gauss(cx,cy,.19,.18)[...,None]*color([28,17,8]);sky=mix(sky,color([255,222,153]),disc)
  # layered thin cloud cells stretched by perspective
  for off,alpha,c in [(.20,.28,[72,59,87]),(.34,.24,[121,78,94]),(.46,.30,[173,101,97])]:
   cloud=.6*noise(14,8,seed+int(off*100))+.28*noise(32,20,seed+int(off*100)+1)+.12*noise(72,30,seed+int(off*100)+2)
   streak=smooth(.47,.66,cloud)*gauss(.42,off,.78,.063)
   sky=mix(sky,color(c),streak*alpha)
  img=sky.copy()
  specs=[
   (8,.602,.052,[(.12,.8,.23),(.98,1.4,.16)],(103,80,100),(154,115,121),.94),
   (9,.607,.061,[(.06,1.25,.16),(.95,1.2,.18)],(73,64,83),(112,85,91),1),
   (10,.608,.074,[(.0,1.4,.12),(.97,1.2,.10)],(55,50,66),(88,72,81),1)]
 for k,center,amp,peaks,base,lit,fade in specs:img=mountain(img,seed+k,center,amp,peaks,base,lit,tex,fade)
 # reflection from the scene above the horizon, distorted by water
 yy=np.clip((2*horizon-Y)*H,0,H-1).astype(int)
 ripple=(np.sin(Y*1250+X*8+tex*15)*(.001+np.maximum(Y-horizon,0)*.011)+np.sin(Y*415+X*34)*.002)
 xx=np.clip((X+ripple)*W,0,W-1).astype(int)
 ref=img[yy,xx].copy();ref=mix(ref,color((25,43,62) if night else (69,55,77)),smooth(horizon,1,Y)*.66)
 ref+=((noise(160,280,seed+4)-.5)*3)[...,None]
 depth=np.clip((Y-horizon)/(1-horizon),0,1)
 # glimmer path from moon/sunset, increasingly broken by waves
 spread=.012+depth*.12
 glimmer=np.exp(-((X-cx)/(spread+.001))**2)*smooth(.60,.66,noise(190,180,seed+7))*(.5+.5*np.cos(Y*1950+tex*20))
 glimmer*=np.exp(-depth*1.1)
 ref+=glimmer[...,None]*color([76,87,90] if night else [114,63,20])
 ref=mix(ref,color((17,32,48) if night else (49,45,63)),smooth(.91,1,Y)*.22)
 water=smooth(horizon-.001,horizon+.002,Y)
 img=mix(img,ref,water)
 # thin horizon haze gives distance, not a hard border
 haze=np.exp(-((Y-horizon)/.012)**2)*noise(24,8,seed+5)*(.60+.4*np.cos(X*10))
 img=mix(img,color([103,126,145] if night else [203,151,119]),haze*.32)
 # fine distant lens glow; lower corners remain rich
 vign=((X-.5)/.85)**2+((Y-.44)/.9)**2;img*=np.clip(1-vign*.21,.68,1)[...,None]
 return grade(img,.7)
def prism():
 tex=fractal(300);img=mix(color([19,23,40]),color([39,39,68]),gauss(.61,.39,.45,.43))
 img+=gauss(.24,.13,.31,.28)[...,None]*color([12,24,46])
 img+=gauss(.86,.82,.23,.26)[...,None]*color([18,10,38])
 # Three optical-glass ribbons modeled as curved depth surfaces with bevel, rim,
 # refracted background and anisotropic reflection using signed-distance fields.
 px=(X-.5)*W/H;py=Y-.52
 def ribbon(cx,cy,ax,ay,angle,thick,tint,phase):
  nonlocal img
  x=px-cx;y=py-cy;c=np.cos(angle);s=np.sin(angle);u=c*x+s*y;v=-s*x+c*y
  theta=np.arctan2(v/ay,u/ax);q=np.sqrt((u/ax)**2+(v/ay)**2)
  # sculpted organic toroidal belt with irregular flow
  center=1+.11*np.sin(theta*2+phase)+.045*np.cos(theta*5+phase)
  d=(q-center)*min(ax,ay)
  thickloc=thick*(.86+.14*np.cos(theta*3+phase))
  m=1-smooth(thickloc*.985,thickloc+0.003,np.abs(d))
  z=np.sqrt(np.maximum(0,1-(d/np.maximum(thickloc,1e-5))**2));normal=np.clip(d/np.maximum(thickloc,.001),-1,1)
  # local refraction shifts underlying image to mimic caustic glass
  xo=np.clip((X+np.cos(theta)*normal*.018)*W,0,W-1).astype(int)
  yo=np.clip((Y+np.sin(theta)*normal*.025)*H,0,H-1).astype(int)
  refr=img[yo,xo].copy()
  face=mix(refr,color(tint),(.19+.28*z))
  reflection=(.5+.5*np.cos(theta*2.0+phase+normal*.95))**6
  spec=(1-z)**1.4
  hot=np.exp(-((normal+.82)/.095)**2)*(.25+.75*(.5+.5*np.sin(theta+phase))**3)
  highlight=np.exp(-((normal-.68)/.11)**2)*reflection
  face+=hot[...,None]*color([86,100,139]);face+=highlight[...,None]*color([72,65,111]);face+=((z*.18)*reflection)[...,None]*color([55,65,80])
  # deep bevel near the side opposite strongest highlight
  face-=((1-z)*(.3+.6*(.5+.5*np.cos(theta+phase))))[...,None]*color([9,10,13])
  img=mix(img,face,m*.94)
 ribbon(-.37,-.02,.67,.33,-.43,.083,[50,67,103],.25)
 ribbon(.36,.13,.62,.30,.63,.083,[73,58,115],1.55)
 ribbon(.06,-.11,.46,.28,-.23,.057,[63,76,113],2.3)
 # sparse luminous caustic glints, kept restrained
 for cx,cy,sx,sy,gain in [(.22,.28,.16,.035,13),(.72,.65,.16,.052,11),(.57,.15,.1,.06,8)]:
  img+=gauss(cx,cy,sx,sy)[...,None]*color([gain*.65,gain*.8,gain])
 img*=np.clip(1-(((X-.51)/.91)**2+((Y-.48)/.85)**2)*.22,.72,1)[...,None]
 return grade(img,.52)
items=[('ambient-moonline.jpg','Moonline',landscape(True)),('ambient-prism.jpg','Prism',prism()),('ambient-dusk.jpg','Dusk',landscape(False))]
rows=[]
for file,name,im in items:
 path=P/file
 im.save(path,'JPEG',quality=92,optimize=True,subsampling=0)
 while path.stat().st_size>1000000:
  im.save(path,'JPEG',quality=87,optimize=True,subsampling=1)
  break
 check=Image.open(path);assert check.size==(1920,1080)
 thumb=im.resize((480,270),Image.Resampling.LANCZOS);thumb.save(P/file.replace('.jpg','-thumb.jpg'),'JPEG',quality=88,optimize=True)
 rows.append(dict(name=name,file=file,width=1920,height=1080,bytes=path.stat().st_size,sha256=hashlib.sha256(path.read_bytes()).hexdigest()))
# art-only previews, label outside not baked into wallpaper
board=Image.new('RGB',(1560,410),'#efefef');d=ImageDraw.Draw(board)
font='/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc'
for i,(file,name,im) in enumerate(items):
 x=22+i*512;board.paste(im.resize((490,276),Image.Resampling.LANCZOS),(x,55))
 d.text((x,343),['月光山水 / Moonline','深夜光学玻璃 / Prism','暖暮海面 / Dusk'][i],font=ImageFont.truetype(font,20),fill='#25282a')
d.text((22,16),'duolinks · 离席氛围屏背景',font=ImageFont.truetype(font,20),fill='#25282a');board.save(P/'ambient-preview.jpg',quality=91,optimize=True)
(P/'manifest.json').write_text(json.dumps(rows,indent=2),encoding='utf8')
(P/'README.md').write_text('Three original procedural art backgrounds for the duolinks ambient overlay. Full resolution 1920x1080 JPEG. No watermarks, logos, text, music or third-party image assets. They are opaque source files; the application may blend the chosen background with the current desktop at user-selected overlay opacity. No actual user desktop was captured. Images were generated by the included reproducible NumPy/Pillow procedural art code. Use images only for enabled ambient overlay; not OS wallpaper.',encoding='utf8')
with zipfile.ZipFile(P/'duolinks-v12-ambient-backgrounds.zip','w',zipfile.ZIP_DEFLATED) as z:
 for f,_,_ in items:
  z.write(P/f,f);z.write(P/f.replace('.jpg','-thumb.jpg'),f.replace('.jpg','-thumb.jpg'))
 for f in ['manifest.json','README.md','ambient-preview.jpg','create_ambient.py']:z.write(P/f,f)
assert zipfile.ZipFile(P/'duolinks-v12-ambient-backgrounds.zip').testzip() is None
print(json.dumps(rows,indent=2))
