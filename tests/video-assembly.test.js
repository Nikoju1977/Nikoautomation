'use strict';
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const vm=require('node:vm');
const source=fs.readFileSync(path.join(__dirname,'../app/src/main/assets/app.js'),'utf8');
const start=source.indexOf('function assemblyArgs(){');
const end=source.indexOf('function assemblyButtons(){');
assert.ok(start>=0&&end>start,'assembly argument validator missing');
const a='a'.repeat(32),b='b'.repeat(32),c='c'.repeat(32);
const values={assemblyCodec:'avc',assemblyProfile:'720',assemblyQuality:'2',assemblyLook:'warm'};
const ctx=vm.createContext({inboxDocs:[{id:a},{id:b}],assemblyClips:[],$:id=>({value:values[id]})});
vm.runInContext(source.slice(start,end),ctx,{timeout:1000});
const full=id=>({id,start:'',end:''});
function args(clips){ctx.assemblyClips=clips;return JSON.parse(JSON.stringify(ctx.assemblyArgs()));}
assert.deepEqual(args([{id:b,start:'1100',end:'1900'},{id:a,start:'0',end:'800'}]),{clips:[{id:b,startMs:1100,endMs:1900},{id:a,startMs:0,endMs:800}],codec:'avc',profile:720,quality:2,look:'warm'});
assert.deepEqual(args([full(a),full(b)]).clips,[{id:a},{id:b}]);
assert.equal(args([full(a),full(a),full(a),full(a)]).clips.length,4);
const invalid=[[],[full(a)],Array(5).fill(full(a)),[full(a),full(c)],[full(a),full('../outside')],...[
    ['0',''],['','1000'],['0','499'],['800','0'],['-1','800'],['1.5','800'],['0','120001'],['0','9007199254740992'],['1e3','2000']
].map(([start,end])=>[full(a),{id:b,start,end}])];
for(const clips of invalid)assert.throws(()=>args(clips));
console.log('PASS: assembly argument validation (3 valid plans, 14 invalid plans rejected).');
