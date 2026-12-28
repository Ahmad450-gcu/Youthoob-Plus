"""Learns how sponsors sound, and writes core/src/main/resources/youthoob/core/sponsors.bin for SponsorFinder.kt.

python learn.py <folder> <marks.json>            measures it on videos it did not learn from, then learns from all
<folder>      <video id>.<language>.vtt and <video id>.txt (the description), from ":prototype:run --args='said ...'"
<marks.json>  {"channel": [[["video id", "duration", "title"], [[from, to], ...]], ...]}, sponsor times from SponsorBlock

Needs numpy, scipy, and scikit-learn. SponsorFinder.kt must count words and signs exactly as this file does.
"""
import functools, glob, html, json, os, re, struct, sys, zlib
import numpy as np
from urllib.parse import urlparse
from scipy.sparse import csr_matrix, vstack
from sklearn.linear_model import LogisticRegression

BITS=15; N=1<<BITS; EXTRA=16; C=0.3; HW=2  # HW: Hindi videos count double, because there are fewer

def lines(p):
    t=open(p,encoding='utf-8').read(); out=[]; last=''; roll='<c>' in t
    for b in re.split(r'\n\n+',t):
        m=re.search(r'(\d+):(\d+):(\d+)\.(\d+) -->',b)
        if not m: continue
        s=int(m[1])*3600+int(m[2])*60+int(m[3])+int(m[4])/1000
        rows=[re.sub(r'\s+',' ',html.unescape(re.sub('<[^>]*>','',r)).replace('\u200e','').replace('\u200f','').replace('\xa0',' ')).strip() for r in b[m.end():].split('\n')[1:]]; rows=[r for r in rows if r]
        if roll and rows and rows[0]==last: rows=rows[1:]
        if rows: last=rows[-1]; out.append((s,' '.join(rows)))
    return out
def norm(t): return re.sub(r'\s+',' ',re.sub(r"[^\w%.\u0900-\u097F]+",' ',re.sub(r'\[[^\]]*\]',' ',t.lower().replace("’","'")).replace("'"," "))).strip()
START=re.compile('|'.join([r"\b(our|today s|todays|the|a|channel|video s|running|longtime|amazing|my|next) sponsors?\b(?! block)",r"\bfor sponsoring\b",r"\bsponsored by\b",r"\bsponsor of (this|today)",r"brought to you by",r"in partnership with",r"paid (promotion|partnership)",r"स्प[ॉोां]*न्?स[रड]",r"प्रायोजित"]))
CTA=re.compile('|'.join([r"links? .{0,25}(description|below|bio|pinned)",r"linked .{0,15}(below|description)",r"(using|use|click|clicking|visit|follow|through|with|at) (my|our|the|this|that) (link|code)",r"(promo|discount|coupon|offer|referral|checkout) code",r"\b(use|with|using) (the )?code\b",r"\d+ ?(%|percent) off",r"free trial",r"sign up (now|today|for|at|using)",r"\bdot com\b|\w\.(com|dev|gg|io|org|tv|co)\b",r"get started (today|for free|at|now)",r"book a demo",
 r"लिंक .{0,40}(डिस्क्रि|नीचे|कमेंट|बायो)",r"(डिस्क्रि|नीचे|कमेंट).{0,30}लिंक",r"(कोड|कूपन) .{0,25}(यूज|इस्तेमाल|लगा|अप्लाई|डाल)",r"डाउनलोड .{0,20}(कर|लिंक)",r"(परसेंट|%) .{0,12}(ऑफ|डिस्काउंट|बोनस)"]))
OWN=set('youtube youtu instagram facebook fb twitter x tiktok discord twitch kick reddit threads snapchat linkedin whatsapp telegram patreon spotify apple soundcloud bandcamp google goo maps gmail wikipedia linktr linktree paypal floatplane steamcommunity epidemicsound artlist premiumbeat pexels github amazon amzn bit tinyurl lmg geni howl shop store merch playlist app apps adjust onelink www com net org co in uk gg ly to the get try use join visit download check free here this video link go'.split())
def brands(desc,channel):
    out=set(); own=re.sub(r'\W','',channel.lower())
    for l in desc.split('\n')[:25]:
        for u in re.finditer(r'https?://\S+|\b[\w-]+\.(?:com|dev|io|gg|co|app|net|org)(?:/\S*)?',l):
            h=urlparse(u[0] if '//' in u[0] else 'http://'+u[0]).netloc.lower().split(':')[0]; parts=[x for x in h.split('.') if x not in OWN]
            before=l[:u.start()]
            for x in parts:
                x=re.sub(r'\W','',x)
                if len(x)>=3 and x not in own and own[:5] not in x and x not in('ltt','lttstore','linustechtips'): out.add(x)
            m=re.search(r"(?:get|try|download|install|join|thanks to|with|of|at|from|for)\s+(?:the\s+)?([A-Z][\w]{3,})",before,re.I)
            for m in re.finditer(r"\b(?:get|try|download|install|thanks to|to|trial of|with|visit)\s+([A-Z][\w.]{2,})",before,re.I):
                w=re.sub(r'\W','',m[1])
                if w[0].isupper() and w.lower() not in OWN and w.lower() not in own: out.add(w.lower())
    for m in re.finditer(r"(?:thanks to|shout ?out to|sponsored by)\s+([A-Z]\w+)",desc[:1500],re.I):
        if m[1][0].isupper(): out.add(m[1].lower())
    return {b for b in out if len(b)>=3}
DEV=dict(zip('कखगघङचछजझञटठडढणतथदधनपफबभमयरलवशषसहंँ',['k','k','g','g','n','c','c','j','j','n','t','t','d','d','n','t','t','d','d','n','p','f','b','b','m','y','r','l','v','s','s','s','h','n','n']))
def bones(w):
    if re.search('[\u0900-\u097F]',w): s=''.join(DEV.get(c,'') for c in w)
    else:
        s=w.replace('ph','f').replace('sh','s').replace('th','t').replace('ch','c').replace('ck','k').replace('x','ks'); s=re.sub('c(?=[aoulrkt])','k',s) ; s=re.sub('w(?![aeiou])','',s); s=s.translate(str.maketrans('qzw','kjv')); s=re.sub('[aeiou0-9_.]','',s)
    return re.sub(r'(.)\1',r'\1',s)
@functools.lru_cache(None)
def sd(x): return bones(x)
HC=re.compile('डिस्क्रिप्शन|डिस्काउंट|कूपन|कोड|डाउनलोड|साइन अप|लिंक|ऑफ है|% ऑ|description|discount|coupon|promo|sign up|download')
def pieces(L,step=5.0):
    # Equal steps of time, because lines differ in length.
    end=L[-1][0]+4; n=int(end/step)+1; out=[[] for _ in range(n)]
    for k,(a,t) in enumerate(L):
        b=min(L[k+1][0] if k+1<len(L) else a+3,a+8); w=norm(t).split()
        for j,x in enumerate(w): out[min(n-1,int((a+(b-a)*j/max(1,len(w)))/step))].append(x)
    return out
STOP=set('this that with from your video link links http https have will more about here they their what when then than also offer terms conditions visit check download code first full list view'.split())
def h(s): return zlib.crc32(s.encode('utf-8'))&(N-1)
def feats(v,step=5.0,near=2):
    P=pieces(v['L'],step); B=brands(v['desc'],v['ch']); sk={b for b in map(bones,B) if len(b)>=4}
    isb=lambda w: bool(w in B or (re.search('[\u0900-\u097F]',w) and bones(w) in sk))
    br=[sum(map(isb,p)) for p in P]; tot=sum(br); rows=[]; n=len(P)
    text=[' '.join(p) for p in P]
    st=[1 if START.search(t) else 0 for t in text]; ct=[1 if CTA.search(t) else 0 for t in text]
    bf=np.array(br); hc=[len(HC.findall(t)) for t in text]
    ad=[l for l in v['desc'].split('\n') if l.strip()][:4]; dw={bones(w) for l in ad for w in re.findall('[a-z]{4,}',re.sub(r'https?://\S+',' ',l.lower())) if w not in STOP}; dw={b for b in dw if len(b)>=3}
    dm=np.array([len({bones(w) for w in p}&dw) for p in P]); cd=np.array([sum(bool(re.search('[a-z]',w) and re.search('[0-9]',w)) for w in p) for p in P]); lat=np.array([sum(bool(re.search('[a-z]',w)) for w in p) for p in P])
    for i in range(n):
        f={}
        for d in range(-near,near+1):
            if 0<=i+d<n:
                w=P[i+d]; g=1.0 if d==0 else 0.6 if abs(d)==1 else 0.35
                for k,x in enumerate(w):
                    x='#' if x.isdigit() else x
                    f[h(x)]=max(f.get(h(x),0),g)
                    if len(sd(x))>=3: q=h('='+sd(x)); f[q]=max(f.get(q,0),g)
                    if k+1<len(w) and len(sd(x))>=2 and len(sd(w[k+1]))>=2: q=h('='+sd(x)+' '+sd(w[k+1])); f[q]=max(f.get(q,0),g)
                    if k+1<len(w): q=h(x+' '+w[k+1]); f[q]=max(f.get(q,0),g)
        nrm=np.sqrt(sum(a*a for a in f.values())) or 1; f={k:a/nrm*3 for k,a in f.items()}
        lo,hi=max(0,i-9),min(n,i+10); share=bf[lo:hi].sum()/tot if tot else 0
        e=[min(3,bf[max(0,i-2):i+3].sum())/3, min(1,bf[lo:hi].sum()/4)*share, 1.0*(tot>0), max(ct[max(0,i-2):i+3]), max(ct[lo:hi]), max(st[max(0,i-1):i+2]), max(st[max(0,i-9):i+1]), 1.0*(i*step<20), min(4,dm[max(0,i-2):i+3].sum())/4, min(6,dm[lo:hi].sum())/6, dm[lo:hi].sum()/max(1,dm.sum()), max(cd[lo:hi]) and 1.0, (i+.5)/n, 1.0*(i*step>=(n*step-90)), min(3,sum(hc[max(0,i-2):i+3]))/3, min(5,sum(hc[i:i+12]))/5]
        for k,a in enumerate(e): 
            if a: f[N+k]=a*1.5
        rows.append(f)
    return rows
def label(v,n,step=5.0): return np.array([1 if any(a<=(i+.5)*step<b for a,b in v['seg']) else 0 for i in range(n)])
def mat(rows):
    ip=[0];ix=[];da=[]
    for r in rows: ix+=r.keys();da+=r.values();ip.append(len(ix))
    return csr_matrix((da,ix,ip),shape=(len(rows),N+EXTRA))
def spans(lo,step=5.0,cost=6.0,bias=0.0,least=2.5):
    # The best way to divide the video into ordinary parts and advertisements.
    e=lo+bias; n=len(e); a=0.0;b=-cost; back=np.zeros((n,2),int)
    for i in range(n):
        na,fa=(a,0) if a>=b-cost else (b-cost,1); nb,fb=(b,1) if b>=a-cost else (a-cost,0)
        back[i]=(fa,fb); a,b=na,nb+e[i]
    s=0 if a>=b-cost else 1; path=np.zeros(n,int)
    for i in range(n-1,-1,-1): path[i]=s; s=back[i][s]
    out=[];i=0
    while i<n:
        if path[i]:
            j=i
            while j<n and path[j]: j+=1
            out.append((i*step,j*step,float(e[i:j].mean()))); i=j
        else: i+=1
    return [x for x in out if x[1]-x[0]>=10 and x[1]-x[0]<=420]
def judge(V,F,show=False):
    r=dict(n=0,hit=0,sp=0,right=0,wrongsec=0,adsec=0,cov=0); st=[];en=[]; per={}
    for i,v in V.items():
        f=F[i]; tr=v['seg']; ov=lambda x,t:max(0,min(t[1],x[1])-max(t[0],x[0]))
        ok=[any(ov(x,t)>0.5*(t[1]-t[0]) for x in f) for t in tr]; r['n']+=len(tr); r['hit']+=sum(ok); q=per.setdefault(v['lang'],[0,0,0,0]); q[0]+=len(tr); q[1]+=sum(ok)
        for x in f:
            o=min(x[1]-x[0],sum(ov(x,t) for t in v['allseg'])); r['sp']+=1; g=o>0.5*(x[1]-x[0]); r['right']+=g; r['wrongsec']+=x[1]-x[0]-o; q[2]+=1; q[3]+=g
            for t in tr:
                if ov(x,t)>0.5*(t[1]-t[0]): st.append(x[0]-t[0]); en.append(x[1]-t[1])
        r['adsec']+=sum(b-a for a,b in tr); r['cov']+=sum(min(t[1]-t[0],sum(ov(x,t) for x in f)) for t in tr)
        if show and (not all(ok) or any(sum(ov(x,t) for t in v['allseg'])<=.5*(x[1]-x[0]) for x in f)): print(i,v['ch'],v['lang'],'TRUE',[[round(z) for z in t] for t in tr],'FOUND',[(round(x[0]),round(x[1]),round(x[2],1)) for x in f])
    print('found %d of %d (%.0f%%), %d of %d picks right (%.0f%%), ad time skipped %.0f%%, real video skipped %.0fs per video'%(r['hit'],r['n'],100*r['hit']/max(1,r['n']),r['right'],r['sp'],100*r['right']/max(1,r['sp']),100*r['cov']/max(1,r['adsec']),r['wrongsec']/len(V)), '| start off by',np.round(np.percentile(st,[10,50,90]),0) if st else '','end',np.round(np.percentile(en,[10,50,90]),0) if en else '')
def fit(tr,X=None):
    X=globals()['X'] if X is None else X
    r=np.random.RandomState(1); A=[];B=[];W=[]
    for i in tr:
        k=(Y[i]==1)|(r.rand(len(Y[i]))<.3); A.append(X[i][k]);B.append(Y[i][k]);W.append(np.where(Y[i][k]==1,1,1/.3)*(HW if M[i]['lang']=='hi' else 1))
    return LogisticRegression(C=C,max_iter=60,tol=1e-3,solver='lbfgs').fit(vstack(A).tocsr(),np.concatenate(B),sample_weight=np.concatenate(W))
def near(s):
    n=len(s); p=np.pad(s,4,constant_values=-4); f=[p[4+d:4+d+n] for d in range(-4,5)]; A=np.clip(np.stack(f,1),-8,8)/3; return np.concatenate([A,np.maximum(A,0)**2],1)
def ctx(s,z):
    # What the scores look like before and after each moment, near and far.
    n=len(s); c=np.concatenate([[0],np.cumsum(s)]); I=np.arange(n)
    def avg(a,b): lo=np.clip(I+a,0,n); hi=np.clip(I+b,0,n); return np.where(hi>lo,(c[hi]-c[lo])/np.maximum(1,hi-lo),-4)
    f=[s,avg(-1,2),avg(-3,0),avg(1,4),avg(-8,-2),avg(3,9),avg(-20,-8),avg(9,21)]
    pk=lambda a,b:np.array([s[max(0,i+a):max(1,i+b)].max() if i+a<n and max(1,i+b)>max(0,i+a) else -4 for i in I]); q=[pk(-12,0),pk(1,13)]
    f+=q+[np.minimum(q[0],q[1]),np.maximum(q[0],q[1]),np.full(n,s.max()),np.full(n,np.sort(s)[-min(n,6):].mean())]
    A=np.clip(np.stack(f,1),-8,8)/3; return np.concatenate([A,np.maximum(A,0)**2,near(z)],1)
def two(tr):
    ks=sorted({M[i]['ch'] for i in tr}); lo={}
    for k in range(4):
        out=set(ks[k::4]); g=[i for i in tr if M[i]['ch'] not in out]; m=fit(g); m2=fit(g,Q)
        for i in tr:
            if M[i]['ch'] in out: lo[i]=(X[i]@m.coef_[0]+m.intercept_[0],Q[i]@m2.coef_[0]+m2.intercept_[0])
    one=fit(tr); o2=fit(tr,Q); w=np.concatenate([np.full(len(Y[i]),2. if M[i]['lang']=='hi' else 1.) for i in tr])
    return one,o2,LogisticRegression(C=1,max_iter=300).fit(np.concatenate([ctx(*lo[i]) for i in tr]),np.concatenate([Y[i] for i in tr]),sample_weight=w)
def use(m,x,q): return ctx(x@m[0].coef_[0]+m[0].intercept_[0],q@m[1].coef_[0]+m[1].intercept_[0])@m[2].coef_[0]+m[2].intercept_[0]

def load(folder,marks):
    V={}
    seg={x[0]:(c.lower(),s) for c,r in json.load(open(marks)).items() for x,s in r}
    for p in glob.glob(folder+'/*.vtt'):
        i,lang=os.path.basename(p)[:-4].rsplit('.',1)
        if i not in seg or lang[:2] not in('en','hi'): continue
        L=lines(p); c,s=seg[i]
        if len(L)>=20 and any(b-a>=8 for a,b in s): V[i]=dict(ch=c,lang=lang[:2],L=L,seg=[t for t in s if t[1]-t[0]>=8],allseg=s,desc=open(p.rsplit('.',2)[0]+'.txt',encoding='utf-8').read())
    return V

def write(m,path):
    one,o2,st=m; fl=lambda a:struct.pack('>i',len(a))+np.asarray(a,'>f4').tobytes(); out=b''
    for m,n in((one,16),(o2,1)):
        c=m.coef_[0]; s=np.abs(c[:N]).max()/127; e=np.concatenate([c[N:N+n],np.zeros(16-n)])
        out+=np.round(c[:N]/s).astype(np.int8).tobytes()+struct.pack('>f',s)+fl(e)+struct.pack('>f',m.intercept_[0])
    open(path,'wb').write(out+fl(st.coef_[0])+struct.pack('>f',st.intercept_[0]))

if __name__=='__main__':
    M=load(sys.argv[1],sys.argv[2]); print(len(M),'videos')
    X={i:mat(feats(v)) for i,v in M.items()}; Q={i:mat(feats(v,near=0))[:,:N+1].tocsr() for i,v in M.items()}; Y={i:label(v,X[i].shape[0]) for i,v in M.items()}
    for name,key in(('new videos',lambda i:i),('new channels',lambda i:M[i]['ch'])):
        ks=sorted({key(i) for i in M}); lo={}
        for k in range(5):
            out=set(ks[k::5]); m=two([i for i in M if key(i) not in out])
            for i in M:
                if key(i) in out: lo[i]=use(m,X[i],Q[i])
        for l in('en','hi'):
            g={i:v for i,v in M.items() if v['lang']==l}; print(name,l,end=': '); judge(g,{i:spans(lo[i],cost=1.5,bias=-.5) for i in g})
    write(two(list(M)),os.path.join(os.path.dirname(os.path.abspath(__file__)),'../../core/src/main/resources/youthoob/core/sponsors.bin'))
