import math,random,wave,struct
from pathlib import Path
SR=24000
random.seed(191)
out=Path(__file__).parent/'assets'
out.mkdir(parents=True,exist_ok=True)
def foley(name,length,parts):
 n=int(length*SR);buf=[0.]*n
 for delay,dur,a,freq,dec,buzz in parts:
  i0=int(delay*SR);m=int(dur*SR);phi=0;lp=0
  for i in range(min(m,n-i0)):
   t=i/SR;u=t/dur;phi+=2*math.pi*freq*(1-.32*u)/SR
   noise=random.uniform(-1,1);lp=.52*lp+.48*noise
   env=min(1,t/.004)*math.exp(-dec*u)*min(1,(1-u)*9)
   signal=(1-buzz)*(.74*math.sin(phi)+.26*math.sin(2.07*phi))+buzz*(noise*.45+lp*.55)
   buf[i+i0]+=a*env*signal
 peak=max(abs(x) for x in buf);scale=min(1,.48/max(.001,peak))
 with wave.open(str(out/(name+'.wav')),'wb') as w:
  w.setparams((1,2,SR,0,'NONE','not compressed'));w.writeframes(struct.pack('<'+'h'*n,*[round(32767*x*scale)for x in buf]))
def hit(f,a=.3,d=.065):
 return (0,d,a,f,5,.62)
for name,f,a,d in [('key_round',960,.22,.042),('key_square',410,.39,.085),('key_wide',310,.35,.095),('key_tall',530,.34,.072),('key_large',240,.4,.11),('rotary_tick',1450,.17,.038)]:
 foley(name,d+.035,[hit(f,a,d),(.018,d*.65,a*.45,f*.76,4,.7)])
foley('switch_on',.11,[hit(760,.28,.055),(.037,.068,.24,1180,4,.55)])
foley('switch_off',.12,[hit(1050,.25,.058),(.042,.07,.28,530,4,.55)])
# Soft hinged character foley, non-musical: noise/grain plus damped modal bodies
foley('lamp_nod',.24,[(0,.135,.25,330,3,.65),(.11,.12,.19,760,5,.73)])
foley('lamp_spring',.24,[(0,.21,.33,800,3,.42),(.027,.14,.13,440,3,.68)])
foley('lamp_land',.16,[hit(145,.44,.13),(.011,.075,.2,420,4,.78)])
foley('lamp_shy',.37,[(0,.31,.25,720,2,.64),(.13,.22,.19,360,3,.58)])
foley('lamp_release',.31,[(0,.27,.25,570,3,.62),(.10,.19,.20,890,4,.52)])
foley('lamp_curious',.28,[(0,.24,.25,530,3,.66),(.15,.12,.11,1000,3,.7)])
