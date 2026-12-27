// The same battles everywhere: api = Cobblemon's index.js functions. Returns every line Showdown sends.
async function runBattles(api,data,count,onLog){
  let x=12345;const R=n=>{x=(Math.imul(x,1103515245)+12345)>>>0;return (x>>>8)%n},pick=a=>a[R(a.length)];
  const t0=Date.now();
  api.receiveSpeciesData(data.species);api.afterCobbledSpeciesInit();
  for(const k in data.bag)api.receiveBagItemData(k,data.bag[k].replace(/\n/g,' ').replace(/\/\*.*?\*\//,''));
  const moves=JSON.parse(api.getCobbledMoves()),ab=JSON.parse(api.getCobbledAbilityIds()),it=JSON.parse(api.getCobbledItemIds());
  const pp={};for(const m of moves)pp[m.id]=m.pp;
  const setup=Date.now()-t0;
  const uuid=()=>{let s='';for(let i=0;i<32;i++){s+='0123456789abcdef'[R(16)];if([7,11,15,19].includes(i))s+='-'}return s};
  const team=(n,ids)=>{const o=[];for(let i=0;i<n;i++){const m=pick(data.mons),mv=[];while(mv.length<Math.min(4,m[1].length)){const v=pick(m[1]);if(pp[v]&&!mv.includes(v))mv.push(v);else if(!m[1].some(q=>pp[q]&&!mv.includes(q)))break}
    const id=uuid();ids.push(id);
    o.push([m[0].toLowerCase().replace(/[^a-z0-9]/g,''),'',id,100,'',-1,R(3)?'':pick(it),pick(m[2]).replace(/_/g,''),mv.join(','),mv.map(v=>pp[v]+'/'+pp[v]).join(','),'hardy','0,0,0,0,0,0',m[3]||pick(['M','F']),'31,31,31,31,31,31','',50,'70,pokeball,,,10,normal,'].join('|'))}return o.join(']')};
  const ch=new MessageChannel();let go;ch.port1.onmessage=()=>go();const tick=()=>new Promise(r=>{go=r;ch.port2.postMessage(0)});
  const out=[];let turns=0,stuck=0,caught=0,bagged=0;const times=[];
  for(let b=0;b<count;b++){
    const id='battle-'+b,log=[],queue=[];let ended=false,t1=Date.now();
    const host={sendFromShowdown(i,m){log.push(m);queue.push(m)},log(m){log.push('ERR '+m)}};
    const dbl=b%5==4,n=dbl?3:1+R(3),i1=[],i2=[];
    const fmt=`{"mod":"cobblemon","gameType":"${dbl?'doubles':'singles'}","gen":9,"ruleset":[${dbl?'"Obtainable"':'"Obtainable", "+Past", "+Unobtainable"'}],"effectType":"Format"}`;
    api.startBattle(host,id,[`>start { "format": ${fmt}, "seed": [${b+1},${b+2},${b+3},${b+4}] }`,
      `>player p1 {"name":"${uuid()}","team":"${team(n,i1)}"}`,`>player p2 {"name":"${uuid()}","team":"${team(n,i2)}"}`,`>p1 team ${n}`,`>p2 team ${n}`]);
    for(let step=0;step<400&&!ended;step++){
      await tick();
      let act2=null;const send=[],T=(side,k)=>1+(step+k)%2;
      for(const m of queue.splice(0)){
        if(/\|(win|tie)\b/.test(m)||m.startsWith('end'))ended=true;
        turns+=(m.match(/\|turn\|/g)||[]).length;
        if(!m.startsWith('sideupdate'))continue;
        const [,side,body]=m.split('\n');if(!body.startsWith('|request|'))continue;const q=JSON.parse(body.slice(9));if(q.wait||!q.side)continue;
        if(side=='p2'&&q.active)act2=q.side.pokemon.find(p=>p.active);if(q.teamPreview){send.push(`>${side} default`);continue}
        const free=q.side.pokemon.filter(p=>!p.active&&!p.condition.endsWith('fnt')),idOf=p=>p.uuid||p.details.split(', ').find(v=>v.length==36);
        if(q.forceSwitch){send.push(`>${side} `+q.forceSwitch.map(f=>f&&free.length?'switch '+idOf(free.shift()):'pass').join(', '));continue}
        if(q.active&&!dbl&&q.active.length==1&&!q.active[0].trapped&&R(4)){const a=q.active[0].moves.map((v,i)=>v.disabled||v.pp===0?-1:i+1).filter(v=>v>0);
          if(free.length&&R(5)==0){send.push(`>${side} switch `+idOf(pick(free)));continue}
          if(side=='p1'&&b%4==1&&R(6)==0){send.push(`>p1 useitem ${idOf(q.side.pokemon[0])} potion potion 20`);bagged++;continue}
          send.push(a.length?`>${side} move ${pick(a)}`:`>${side} default`)}
        else if(q.active){let act=q.side.pokemon.filter(p=>p.active);send.push(`>${side} `+q.active.map((a,k)=>{if(act[k].condition.endsWith('fnt'))return'pass';const v=a.moves.findIndex(m=>!m.disabled&&m.pp!==0);return v<0?'default':'move '+(v+1)+(/^(normal|any|adjacentFoe)$/.test(a.moves[v].target)&&q.active.length>1&&a.moves.length>1?' '+T(side,k):'')}).join(', '));}
        else send.push(`>${side} default`);
      }
      if(ended)break;
      if(!send.length){stuck++;log.push('STUCK');api.sendBattleMessage(id,['>forcetie']);await tick();break}
      if(b%7==3&&step>=1&&act2&&!dbl&&!act2.gone&&!log.cap){caught++;log.cap=1;api.sendBattleMessage(id,['>capture p2a']);await tick();}
      api.sendBattleMessage(id,send);
    }
    times.push(Date.now()-t1);out.push(log);
  }
  const g=globalThis,flat=out.map(l=>l.join('\n')).join('\n').replace(/\|t:\|\d+/g,'|t:|');
  ch.port1.close();return {setup,moves:moves.length,abilities:ab.length,items:it.length,turns,stuck,caught,bagged,ms:times.reduce((a,b)=>a+b,0),slowest:Math.max(...times),errors:out.flat().filter(l=>/^ERR|\[Invalid|TypeError|ReferenceError/.test(l)).slice(0,5),chars:flat.length,out:flat,used:g.__showdownUsed,missing:g.__showdownMissing};
}
if(typeof module!=='undefined')module.exports=runBattles;
