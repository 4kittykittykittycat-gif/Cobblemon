// node bundle.js <showdown dir> <out.js> [list of modules to keep]
const fs=require('fs'),path=require('path'),esbuild=require('esbuild');
const [,,root,out,keepFile]=process.argv;
const keep=keepFile?new Set(fs.readFileSync(keepFile,'utf8').split('\n').filter(Boolean)):null;
// Everything a battle says is ready when write() returns. Cobblemon's own index.js reads it a moment later, which a call from the game can't wait for.
const HOST=`
function drain(id, stream) {
	const out = stream.buf.splice(0).map(m => '=' + m);
	if (stream.errorBuf) { for (const e of stream.errorBuf) out.push('!' + (e && e.stack || e)); stream.errorBuf = null; }
	if (stream.atEOF) battleMap.delete(id);
	return JSON.stringify(out);
}
function start(id, messages) { const stream = new BS.BattleStream(); battleMap.set(id, stream); for (const m of JSON.parse(messages)) stream.write(m); return drain(id, stream); }
function send(id, messages) { const stream = battleMap.get(id); if (!stream) return '[]'; for (const m of JSON.parse(messages)) stream.write(m); return drain(id, stream); }
module.exports = { ready: () => '', species: list => { receiveSpeciesData(JSON.parse(list)); }, start, send, startBattle, sendBattleMessage, getCobbledMoves, getCobbledAbilityIds, getCobbledItemIds, receiveSpeciesData, afterCobbledSpeciesInit, receiveBagItemData };
`;
const mods={};
(function walk(d){for(const f of fs.readdirSync(d,{withFileTypes:true})){const p=path.join(d,f.name);
 if(f.isDirectory()){if(!/^(server|translations|tools|examples)$/.test(path.relative(root,p)))walk(p);}
 else if(/\.(js|json)$/.test(f.name)){const id='/'+path.relative(root,p);if(!keep||keep.has(id))mods[id]=fs.readFileSync(p,'utf8');}}})(root);
let s='(function(G){"use strict";\nvar defs={\n';
for(const [id,src] of Object.entries(mods)){
  const code=id.endsWith('.json')?'module.exports='+src:id==='/index.js'?src+HOST:src;
  const m=id.endsWith('.json')?code:esbuild.transformSync(code,{minifyWhitespace:true,minifySyntax:true,keepNames:false,target:'es2020'}).code;
  s+=JSON.stringify(id)+':function(module,exports,require,__dirname){'+m+'\n},\n';
}
s+=`};
var cache={},used=G.__showdownUsed=[];
function norm(p){var o=[];p.split('/').forEach(function(x){if(x==='..')o.pop();else if(x&&x!=='.')o.push(x)});return '/'+o.join('/')}
function load(id){var m=cache[id];if(m)return m.exports;m=cache[id]={exports:{}};used.push(id);
 var dir=id.slice(0,id.lastIndexOf('/'))||'/';
 try{defs[id].call(m.exports,m,m.exports,function(r){return req(dir,r)},dir)}catch(e){delete cache[id];throw e}return m.exports}
function req(dir,r){if(r==='path')return pathShim;
 if(r[0]!=='.'&&r[0]!=='/')throw new Error('Showdown asked for the module '+r);
 var p=norm(r[0]==='/'?r:dir+'/'+r),c=[p,p+'.js',p+'.json',p+'/index.js'];
 for(var i=0;i<4;i++)if(Object.prototype.hasOwnProperty.call(defs,c[i]))return load(c[i]);
 var e=new Error("Cannot find module '"+p+"'");e.code='MODULE_NOT_FOUND';(G.__showdownMissing=G.__showdownMissing||[]).push(p);throw e}
var pathShim={resolve:function(){return norm([].slice.call(arguments).join('/'))},join:function(){return norm([].slice.call(arguments).join('/'))}};
G.CobblemonShowdown=load('/index.js');
})(typeof self!=='undefined'?self:globalThis);
`;
fs.writeFileSync(out,s);console.log(out,Object.keys(mods).length,'modules',(s.length/1e6).toFixed(2)+' MB',(require('zlib').gzipSync(s).length/1e6).toFixed(2)+' MB gz');
