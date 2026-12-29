import json,re,collections,itertools,random,statistics as st,datetime
import importlib.util,sys
B='bench/results/yedek-model/'
def wilson(k,n,z=1.96):
    p=k/n;d=1+z*z/n;c=p+z*z/2/n;h=z*(p*(1-p)/n+z*z/4/n/n)**.5
    return round((c-h)/d*100,1),round((c+h)/d*100,1)
def perm(d):
    d=[x for x in d if x]; g=abs(sum(d))-1e-9
    if not d: return 1.0
    return sum(abs(sum(a*b for a,b in zip(d,s)))>=g for s in itertools.product((1,-1),repeat=len(d)))/2**len(d)
R={}
for k in('acik','kapali'):
    R[k]=[]
    for i in(1,2,3):
        rs=[json.loads(l) for l in open(f'{B}{k}-{i}/results.jsonl')]
        au=[json.loads(l) for l in open(f'{B}{k}-{i}/audit.jsonl')]
        for r in rs:
            t0=datetime.datetime.fromisoformat(re.sub(r'(\.\d{6})\d*',r'\1',r['started_at'])).timestamp()*1000
            r['calls']=[re.search(r'model=(\S+)',a['detail'])[1] for a in au if a['event']=='api.call' and t0<=a['ts_ms']<=t0+r['duration_s']*1000+1500 and 'model=' in (a['detail'] or '')]
            r['i']=i
        R[k]+=rs
    x=R[k];s=sum(r['success'] for r in x)
    print(k,s,len(x),wilson(s,len(x)),'FS',sum(r['false_success'] for r in x),'med',st.median(r['duration_s'] for r in x),'mean',st.mean(r['duration_s'] for r in x),'tok',st.mean(r['tokens'] for r in x),collections.Counter(r['agent_outcome'] for r in x))
    print('  calls',collections.Counter(m for r in x for m in r['calls']))
    for f,n in((0,'yalnız birincil'),(1,'en az bir yedek')):
        y=[r for r in x if any('gemma' in m for m in r['calls'])==bool(f)]
        print('  ',n,sum(r['success'] for r in y),len(y),'FS',sum(r['false_success'] for r in y))
    print('   tek turda biten FS',sum(r['false_success'] and r['turns']==1 for r in x))
ids=sorted({r['task_id'] for r in R['acik']});assert len(ids)==24 and ids==sorted({r['task_id'] for r in R['kapali']})
d=[];df=[]
for t in ids:
    a,b=[[r for r in R[k] if r['task_id']==t] for k in('acik','kapali')]; assert len(a)==len(b)==3
    d.append((sum(r['success'] for r in b)-sum(r['success'] for r in a))/3); df.append((sum(r['false_success'] for r in b)-sum(r['false_success'] for r in a))/3)
    print(t,sum(r['success'] for r in a),sum(r['success'] for r in b))
r=random.Random(2);bs=sorted(st.mean(r.choices(d,k=24)) for _ in range(10000))
print('fark',st.mean(d)*100,bs[250]*100,bs[9749]*100,'p',perm([round(x*3) for x in d]),'FS p',perm([round(x*3) for x in df]))
