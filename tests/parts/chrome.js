const fs=require('fs'),http=require('http'),{chromium}=require('playwright-core');
const [,,bundle,count,out]=process.argv;
const files={'/':['text/html','<!doctype html><title>t</title>'],'/w.js':['text/javascript',`importScripts('/sd.js','/battles.js');onmessage=async e=>{try{const d=await(await fetch('/data.json')).json();const t=performance.now();postMessage(await runBattles(CobblemonShowdown,d,e.data))}catch(x){postMessage({fail:String(x&&x.stack||x)})}}`],'/sd.js':['text/javascript',fs.readFileSync(bundle)],'/battles.js':['text/javascript',fs.readFileSync('battles.js')],'/data.json':['application/json',fs.readFileSync('data.json')]};
const s=http.createServer((q,r)=>{const f=files[q.url];if(!f){r.writeHead(404);return r.end()}r.writeHead(200,{'content-type':f[0]+';charset=utf-8'});r.end(f[1])}).listen(0,'127.0.0.1',async()=>{
 const b=await chromium.launch({executablePath:'/usr/bin/google-chrome',args:['--no-sandbox']});const p=await b.newPage();
 await p.goto('http://127.0.0.1:'+s.address().port+'/');
 const t=Date.now();const r=await p.evaluate(n=>new Promise(ok=>{const t=performance.now(),w=new Worker('/w.js');w.onerror=e=>ok({fail:e.message+' '+e.lineno});w.onmessage=e=>ok({...e.data,total:performance.now()-t});w.postMessage(n)}),+count);
 fs.writeFileSync(out,r.out||'');delete r.out;delete r.errors;r.used=r.used&&r.used.length;delete r.missing;console.log(b.version(),r);await b.close();s.close()});
