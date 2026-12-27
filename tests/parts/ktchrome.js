const fs=require('fs'),http=require('http'),{chromium}=require('playwright-core');const d='../wasm/'+process.argv[2]+'/';
const files={'/':['text/html','<!doctype html>'],'/r.js':['text/javascript',fs.readFileSync(d+'runtime.js')],'/c.wasm':['application/wasm',fs.readFileSync(d+'classes.wasm')],
'/w.js':['text/javascript',`importScripts('/r.js');onmessage=async()=>{try{const t=performance.now();const m=await TeaVM.wasmGC.load('/c.wasm');const t1=performance.now();m.exports.main([]);setTimeout(()=>postMessage({done:1,load:t1-t,run:performance.now()-t1}),1500)}catch(e){postMessage({done:1,fail:String(e&&e.stack||e)})}}`]};
const s=http.createServer((q,r)=>{const f=files[q.url];if(!f){r.writeHead(404);return r.end()}r.writeHead(200,{'content-type':f[0]});r.end(f[1])}).listen(0,'127.0.0.1',async()=>{
 const b=await chromium.launch({executablePath:'/usr/bin/google-chrome',args:['--no-sandbox']});const p=await b.newPage();p.on('console',m=>console.log(m.text()));p.on('pageerror',e=>console.log('PAGE',e.message));
 await p.goto('http://127.0.0.1:'+s.address().port+'/');
 console.log(await p.evaluate(()=>new Promise(ok=>{const w=new Worker('/w.js');w.onerror=e=>ok(e.message);w.onmessage=e=>ok(e.data);w.postMessage(1);setTimeout(()=>ok('no answer in 60 s'),60000)})));await b.close();s.close()});
