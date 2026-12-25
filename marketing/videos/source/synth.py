# Music + sound design, generated from scratch. python3 synth.py film cues.json out.wav
import sys,json,numpy as np
from scipy.signal import butter,sosfilt,fftconvolve
SR=48000;rg=np.random.default_rng(7)
film,cf,out=sys.argv[1:4];info=json.load(open(cf));D=info['dur'];N=int((D+.0)*SR)
bus={k:np.zeros((N+SR*4,2)) for k in('drum','bass','mus','fx','verb')}
def filt(x,f,t='low',o=2):return sosfilt(butter(o,np.array(f)/(SR/2),t,output='sos'),x)
def T(d):return np.arange(int(d*SR))/SR
def add(b,t,x,g=1,pan=0,v=0):
    i=max(0,int(t*SR));x=np.asarray(x)*g;n=min(len(x),len(bus[b])-i)
    if n<=0:return
    st=np.stack([x*np.cos((pan+1)*np.pi/4),x*np.sin((pan+1)*np.pi/4)],1)[:n]*1.25
    bus[b][i:i+n]+=st
    if v:bus['verb'][i:i+n]+=st*v
def fade(x,a=.002,r=.01):
    n=len(x);A=int(a*SR);R=int(r*SR);x=x.copy();x[:A]*=np.linspace(0,1,A);x[-R:]*=np.linspace(1,0,R);return x
m2f=lambda m:440*2**((m-69)/12)
def kick(d=.38,f0=150,f1=47):
    t=T(d);f=f1+(f0-f1)*np.exp(-t*32);x=np.sin(2*np.pi*np.cumsum(f)/SR)*np.exp(-t*9);x[:200]+=rg.normal(size=200)*.25*np.linspace(1,0,200);return fade(np.tanh(x*1.7))
def clap():
    t=T(.28);n=filt(rg.normal(size=len(t)),[900,6500],'band');e=sum(np.where(t>=o,np.exp(-(t-o)*k),0)*a for o,k,a in((0,190,.6),(.011,190,.6),(.023,24,1)));return fade(n*e)
def hat(d=.05,k=75):
    t=T(d);return fade(filt(rg.normal(size=len(t)),7500,'high')*np.exp(-t*k))
def saw(f,d,det=(0,)):
    t=T(d);x=0
    for c in det:
        p=(t*f*2**(c/1200)+rg.random())%1;dt=f/SR;y=2*p-1
        a=p<dt;b=p>1-dt;q=p/dt;y=y-np.where(a,2*q-q*q-1,0);q2=(p-1)/dt;y=y-np.where(b,q2*q2+2*q2+1,0);x=x+y
    return x/len(det)
def bass(m,d,cut=520,drive=1.6):
    t=T(d);f=m2f(m);x=filt(saw(f,d,(-5,5)),cut,o=4)*.8+np.sin(2*np.pi*f*t)*.8;return fade(np.tanh(x*drive)*np.exp(-t*2.2),.004,.03)
def pluck(m,d=.5,br=3.0,k=9):
    t=T(d);f=m2f(m);return fade(np.sin(2*np.pi*f*t+br*np.exp(-t*22)*np.sin(2*np.pi*2*f*t))*np.exp(-t*k)+.25*np.sin(2*np.pi*3*f*t)*np.exp(-t*24),.002,.03)
def keys(m,d=2.2):
    t=T(d);f=m2f(m);return fade(sum(np.sin(2*np.pi*f*h*t*(1+.0004*h*h))*a*np.exp(-t*(1.6+h*.9)) for h,a in((1,1),(2,.45),(3,.22),(4,.12),(5,.06))),.003,.1)
def pad(ms,d,cut=1100,a=.3,r=.5):
    x=sum(filt(saw(m2f(m),d,(-9,-3,4,10)),cut,o=2) for m in ms)/len(ms);t=T(d);e=np.minimum(1,t/a)*np.minimum(1,(d-t)/r);return x*e
def noise_sweep(d,f0,f1,shape):
    n=rg.normal(size=int(d*SR));B=1024;o=np.zeros(len(n)+B);w=np.hanning(B)
    for i in range(0,len(n)-B,B//2):
        p=i/len(n);fc=f0*(f1/f0)**p;X=np.fft.rfft(n[i:i+B]*w);fr=np.fft.rfftfreq(B,1/SR);X*=np.exp(-.5*(np.log2((fr+1)/fc)/.7)**2);o[i:i+B]+=np.fft.irfft(X)*3
    t=np.arange(len(o))/len(o);return fade(o*shape(t))
whoosh=lambda d=.7:noise_sweep(d,300,3800,lambda t:np.sin(np.pi*t**1.5)**2)
def boom():
    t=T(1.6);f=38+70*np.exp(-t*14);x=np.sin(2*np.pi*np.cumsum(f)/SR)*np.exp(-t*3.2);n=filt(rg.normal(size=len(t)),1800)*np.exp(-t*13)*.7;return fade(np.tanh((x+n)*1.5))
def bellc(ms,d=1.2,gap=.07):
    L=int((d+gap*len(ms))*SR);x=np.zeros(L)
    for i,m in enumerate(ms):
        t=T(d);f=m2f(m);y=(np.sin(2*np.pi*f*t)+.35*np.sin(2*np.pi*2.76*f*t)*np.exp(-t*9)+.3*np.sin(2*np.pi*2*f*t)*np.exp(-t*4))*np.exp(-t*4.5);j=int(i*gap*SR);x[j:j+len(y)]+=fade(y)[:L-j]
    return x/1.4
def click(f=2200,d=.035,k=170):
    t=T(d);return fade((np.sin(2*np.pi*f*t)+.7*filt(rg.normal(size=len(t)),2500,'high'))*np.exp(-t*k),.0005,.004)
duck=[]
# ---------- music
def groove(t0,t1,beat,ch,style):
    n=int(round((t1-t0)/beat));
    for b in range(n):
        t=t0+b*beat;c=ch[(b//4)%len(ch)];root=c[0]
        if style=='house':
            add('drum',t,kick(),.85);duck.append(t);add('drum',t+beat/2,hat(.11,30),.24,.15)
            for s in(.25,.75):add('drum',t+beat*s,hat(),.12,-.2)
            if b%2:add('drum',t,clap(),.42,0,.12)
            for s,o in((.5,0),(.75,12 if b%4==3 else 0)):add('bass',t+beat*s,bass(root,beat*.34),.55)
            pat=[0,2,1,3,2,1,3,2];
            for s in range(4):add('mus',t+beat*s/4,pluck(c[1][pat[(b*4+s)%8]%len(c[1])]+12,.35,3,13),.15 if s%2 else .21,(-.45,.4,-.2,.5)[s],.45)
        if style=='funk':
            if b%4 in(0,2):add('drum',t,kick(),.85);duck.append(t)
            if b%4==1:add('drum',t+beat*.75,kick(.25),.5)
            if b%2:add('drum',t,clap(),.45,0,.12)
            for s in range(4):add('drum',t+beat*(s/4+(.035 if s%2 else 0)),hat(.09 if s==2 else .04,35 if s==2 else 90),.2 if s==2 else .1,.2)
            seq=[(0,0,.45),(.75,12,.2)] if b%2==0 else [(.25,7,.22),(.5,10,.22),(.75,12,.2)]
            for s,o,d in seq:add('bass',t+beat*s,bass(root+o,beat*d*1.2,700,2),.62)
            if b%2==0:
                for s in(.5,1.25):
                    for i,m in enumerate(c[1]):add('mus',t+beat*s,pluck(m,.28,2,14),.17,-.4+i*.27,.3)
        if style=='half':
            if b%4==0:add('drum',t,kick(.5,120,42),.9);duck.append(t)
            if b%4==2:add('drum',t,clap(),.45,0,.3)
            if b%4==3:add('drum',t+beat/2,kick(.4,120,42),.5)
            for s in range(3):add('drum',t+beat*s/3,hat(),.13 if s else .17,.2)
            if b%2==0:add('bass',t,bass(root,beat*1.7,380),.55)
            for s in range(2):add('mus',t+beat*s/2,keys(c[1][(b*2+s)%len(c[1])]+12,1.4),.15,(-.3,.35)[s],.5)
    for i in range(0,n,4):
        c=ch[(i//4)%len(ch)];d=min(4,n-i)*beat;add('mus',t0+i*beat,pad(c[1],d+.25,1500 if style!='half' else 900,.05 if style=='house' else .2,.3),.3,0,.25)
def ending(t,ms,root):
    for i,m in enumerate(ms):add('mus',t+i*.03,keys(m,3.6),.22,-.5+i*.25,.6)
    add('mus',t,pad(ms[:4],D-t,1300,.02,1.6),.38,0,.5);add('bass',t,fade(bass(root,2.6,300,1.3)),.6)
if film=='v1':
    A=[(33,[57,60,64,69]),(29,[57,60,65,69]),(36,[55,60,64,67]),(31,[55,59,62,67])]
    for b in range(11):
        add('drum',b*.5,kick(.3,110,50),.35+.03*b);add('bass',b*.5+.25,bass(33,.16,260+b*45),.34)
        for s in range(4 if b>5 else 2):add('drum',b*.5+s*(.125 if b>5 else .25),hat(.03,110),.05+.012*b,(-1)**s*.3)
    add('mus',0,pad([45,52,57],5.6,500,1,.1),.3);add('mus',4,pad([57,58],1.55,1600,1.4,.05),.2)
    groove(6,12,.5,A,'house');add('mus',12,pad([53,57,60,64],1.1,900,.05,.3),.4,0,.4);add('drum',12,kick(),.5);groove(13,16,.5,[A[1],A[3]],'house')
    ending(16,[57,60,64,69,72,76],33)
if film=='v2':
    Bt=.6;G=[(29,[56,60,63,67]),(34,[56,61,65,68]),(27,[55,61,63,67]),(32,[55,60,63,68])]
    for b in range(7):
        add('bass',b*Bt,bass(29,.2,500,2),.5);
        if b%2:add('drum',b*Bt,clap(),.25,0,.2)
        for s in range(2):add('drum',(b+s/2)*Bt,hat(),.12,.2)
    groove(4.2,10.2,Bt,G,'funk');add('mus',10.2,pad([53,56,60,63],1,1200,.3,.1),.35);groove(10.8,15.6,Bt,[G[1],G[3]],'funk');ending(15.6,[56,60,63,67,72,75],32)
if film=='v3':
    Bt=2/3
    add('mus',0,pad([38,45,50],3.5,320,.4,.05),.55,0,.3)
    for b in range(5):add('drum',b*Bt,kick(.45,85,40),.6);add('drum',b*Bt+.19,kick(.35,75,38),.35)
    for i,m in enumerate([74,73,69,68]):add('mus',.33+i*Bt*1,keys(m,2),.13,(-1)**i*.35,.7)
    add('mus',3.33,pad([38,44,50,56],2.7,1500,.01,.5),.5,0,.4)
    for b in(5,7):add('drum',b*Bt,kick(.5,120,42),.9);duck.append(b*Bt)
    groove(6,16,Bt,[(38,[57,62,65,69]),(34,[58,62,65,70]),(29,[57,60,65,69]),(36,[55,60,64,67])],'half');ending(16,[57,62,65,69,74,77],34+4)
# ---------- synced effects
for c in info['cues']:
    t,k=c[0],c[1];a=c[2] if len(c)>2 else 0
    if k=='pop':add('fx',t,click(500+a*900,.06,75),.3+.12*a,rg.uniform(-.6,.6),.08)
    elif k=='suck':add('fx',t,noise_sweep(.72,250,5200,lambda x:x**2.6),1.1);add('fx',t,fade(np.sin(2*np.pi*np.cumsum(np.geomspace(90,900,int(.7*SR)))/SR)*np.linspace(0,1,int(.7*SR))**2),.22)
    elif k=='boom':add('fx',t,boom(),.8,0,.3);duck.append(t)
    elif k=='thud':add('fx',t,boom()[:int(.7*SR)]*np.linspace(1,0,int(.7*SR)),.7,0,.2)
    elif k=='key':add('fx',t,click(1500+rg.uniform(-250,250),.03,200),.34,rg.uniform(-.2,.2))
    elif k=='tap':add('fx',t,click(850,.09,60),.6,0,.2);add('fx',t+.05,click(1300,.07,80),.3,0,.2)
    elif k=='blip':add('fx',t,pluck([69,72,76,79,81][a%5]+12,.16,1.5,28),.16,-.7+a/16,.3)
    elif k=='whoosh':add('fx',t,whoosh(),.75,0,.15)
    elif k=='swish':add('fx',t-.08,noise_sweep(.32,1200,6000,lambda x:np.sin(np.pi*x)**2),.3,.1,.1)
    elif k=='ding':add('fx',t,bellc([81,88],1.3),.32,0,.5)
    elif k=='notif':
        add('fx',t,bellc([84,88,91],1.3,.09),.42,0,.5);tt=T(.34);add('fx',t,fade(np.sign(np.sin(2*np.pi*155*tt))*.5*(np.sin(2*np.pi*9*tt)>-.3),.004,.03)*.5,.18)
    elif k=='lock':add('fx',t,click(420,.12,45),.6,0,.2);add('fx',t,click(2600,.03,200),.35)
    elif k=='roll':
        p=np.linspace(0,1,400);e=np.where(p<.5,4*p**3,1-(-2*p+2)**3/2);
        for q in np.arange(.04,1,.04):add('fx',t+a*np.interp(q,e,p),click(1900+500*q,.025,230),.24,rg.uniform(-.3,.3))
    elif k=='cash':add('fx',t,bellc([80,84,87,92],1.4,.055),.36,0,.5)
    elif k=='msg':add('fx',t,bellc([76],.4)*1,.3,-.2,.2);add('fx',t,click(700,.06,80),.35)
    elif k=='typing':
        for i in range(4):add('fx',t+i*.14,click(1000,.025,220),.14,.2)
    elif k=='alarm':
        add('fx',t,boom(),.8,0,.3);tt=T(.9);add('fx',t,fade(filt(saw(m2f(50),.9,(-12,0,12))+saw(m2f(56),.9,(-10,9)),1500)*np.exp(-tt*3.2)),.4,0,.4)
    elif k=='scan':add('fx',t-.1,noise_sweep(.5,900,4200,lambda x:np.sin(np.pi*x)**2),.28,0,.2)
    elif k=='check':add('fx',t,bellc([74+[0,3,5,7,12][a]],.6),.24,.1,.4);add('fx',t,click(1200,.05,110),.35)
    elif k=='count':
        for i in range(18):add('fx',t+1.2*(1-(1-i/18)**.5),click(1500+i*40,.02,240),.16)
# ---------- mix
t=T(1.9);ir=np.stack([filt(rg.normal(size=len(t)),[250,6500],'band')*np.exp(-t*3.6)*np.minimum(1,t/.012) for _ in(0,1)],1);ir/=np.sqrt((ir**2).sum(0))
wet=np.stack([fftconvolve(bus['verb'][:,i],ir[:,i])[:len(bus['verb'])] for i in(0,1)],1)
g=np.ones(len(wet))
for d in duck:
    i=int(d*SR);n=int(.26*SR);n=min(n,len(g)-i);g[i:i+n]=np.minimum(g[i:i+n],.42+.58*np.linspace(0,1,n)**1.4)
x=bus['drum']*.8+bus['bass']*g[:,None]*.6+bus['mus']*g[:,None]*1.6+bus['fx']*.8+wet*.55
x=np.stack([filt(x[:,i],28,'high') for i in(0,1)],1)[:N];x=np.tanh(x*.9)/.9
f=int(.35*SR);x[-f:]*=np.linspace(1,0,f)[:,None]**1.5
x*=.9/np.abs(x).max()
import wave
w=wave.open(out,'wb');w.setnchannels(2);w.setsampwidth(2);w.setframerate(SR);w.writeframes((x*32767).astype('<i2').tobytes());w.close()
for a in np.arange(0,D,2):s=x[int(a*SR):int((a+2)*SR)];print(f'{a:4.0f}s rms {20*np.log10(np.sqrt((s**2).mean())+1e-9):6.1f}',end=' |')
print()
