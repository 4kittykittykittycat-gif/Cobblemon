const fs=require('fs');(0,eval)(fs.readFileSync(process.argv[2],'utf8'));const log=console.error;console.log=log;
require('readline').createInterface({input:process.stdin}).on('line',l=>{const [n,a,b]=JSON.parse(l);let o;try{const r=CobblemonShowdown[n](a,b);o='+'+(r===undefined?'':r)}catch(e){o='-'+(e&&e.stack||e)}process.stdout.write(JSON.stringify(o)+'\n')});
