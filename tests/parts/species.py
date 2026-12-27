import json,glob,os,sys
B='/home/claude/spike/src/cobblemon/common/src/main/resources/data/cobblemon/'
S={'hp':'hp','attack':'atk','defence':'def','special_attack':'spa','special_defence':'spd','speed':'spe'}
out=[];names=[];sets={}
for f in sorted(glob.glob(B+'species/**/*.json',recursive=True)):
    d=json.load(open(f));n=d['name'];forms=d.get('forms') or []
    for fm in [None]+forms:
        g=lambda k,df=None:(fm.get(k) if fm and k in fm else d.get(k,df))
        mr=g('maleRatio',0.5);bs=g('baseStats') or {}
        nm=n+'-'+fm['name'] if fm else n
        of=[n+'-'+x['name'] for x in forms] if fm is None else []
        t=[x.capitalize() for x in (g('primaryType','normal'),g('secondaryType')) if x]
        s=dict(num=d['nationalPokedexNumber'],name=nm,baseSpecies=n,otherFormes=of,formeOrder=[nm]+of if of else [],abilities={'0':'No Ability','1':'No Ability','H':'No Ability','S':'No Ability'},types=t,evos=[''] if g('evolutions') else [],nfe=bool(g('evolutions')),eggGroups=[],baseStats={v:bs.get(k,1) for k,v in S.items()},heightm=g('height',1)/10,weightkg=g('weight',1)/10,cannotDynamax=bool(g('cannotDynamax',False)))
        if fm:s['forme']=fm['name']
        if mr==0:s['gender']='F'
        elif mr==1:s['gender']='M'
        elif mr in(-1,1.125):s['gender']='N'
        else:s['genderRatio']={'maleRatio':mr,'femaleRation':1-mr}
        if n=='Shedinja':s['maxHP']=1
        out.append(json.dumps(s))
        mv=[m.split(':',1)[1] for m in g('moves') or []]
        ab=[a.replace('h:','') for a in g('abilities') or []]
        if d.get('implemented') and mv and ab: names.append([nm,sorted(set(mv)),ab,s.get('gender')])
bag={os.path.basename(f)[:-3]:open(f).read() for f in glob.glob(B+'bag_items/*.js')}
json.dump(dict(species=out,mons=names,bag=bag),open(sys.argv[1],'w'));print(len(out),'species and forms',len(names),'usable')
