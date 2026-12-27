// Reference: the untouched files under Node's own require
const fs=require('fs'),vm=require('vm'),Module=require('module');
const f=process.argv[2]+'/index.js',m=new Module(f);m.filename=f;m.paths=[];
m._compile(fs.readFileSync(f,'utf8')+'\nmodule.exports={startBattle,sendBattleMessage,getCobbledMoves,getCobbledAbilityIds,getCobbledItemIds,receiveSpeciesData,afterCobbledSpeciesInit,receiveBagItemData};',f);
require('./battles.js')(m.exports,JSON.parse(fs.readFileSync(__dirname+'/data.json')),+process.argv[3]).then(r=>{fs.writeFileSync(process.argv[4],r.out);delete r.out;delete r.used;console.log(r)});
