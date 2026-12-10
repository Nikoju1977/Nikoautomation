'use strict';
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const vm=require('node:vm');
const source=fs.readFileSync(path.join(__dirname,'../app/src/main/assets/app.js'),'utf8');
const start=source.indexOf('function assemblyArgs(){');
const end=source.indexOf('function refreshAssemblyLuts(){');
assert.ok(start>=0&&end>start,'assembly argument validator missing');
const a='a'.repeat(32),b='b'.repeat(32),c='c'.repeat(32);
const values={assemblyCodec:'avc',assemblyProfile:'720',assemblyQuality:'2',assemblyLook:'warm',assemblyLut:'',assemblyLutStrength:'100'};
const ctx=vm.createContext({inboxDocs:[{id:a},{id:b},{id:c,name:'test.CUBE'}],assemblyClips:[],$:id=>({value:values[id]})});
vm.runInContext(source.slice(start,end),ctx,{timeout:1000});
const full=id=>({id,start:'',end:''});
function args(clips){ctx.assemblyClips=clips;return JSON.parse(JSON.stringify(ctx.assemblyArgs()));}
assert.deepEqual(args([{id:b,start:'1100',end:'1900'},{id:a,start:'0',end:'800'}]),{clips:[{id:b,startMs:1100,endMs:1900},{id:a,startMs:0,endMs:800}],codec:'avc',profile:720,quality:2,look:'warm'});
assert.deepEqual(args([full(a),full(b)]).clips,[{id:a},{id:b}]);
assert.equal(args([full(a),full(a),full(a),full(a)]).clips.length,4);
const invalid=[[],[full(a)],Array(5).fill(full(a)),[full(a),full('d'.repeat(32))],[full(a),full('../outside')],...[
    ['0',''],['','1000'],['0','499'],['800','0'],['-1','800'],['1.5','800'],['0','120001'],['0','9007199254740992'],['1e3','2000']
].map(([start,end])=>[full(a),{id:b,start,end}])];
for(const clips of invalid)assert.throws(()=>args(clips));
values.assemblyLut=c;assert.equal(args([full(a),full(b)]).lutId,c);assert.equal(args([full(a),full(b)]).lutStrength,100);
for(const v of ['0','50','100']){values.assemblyLutStrength=v;assert.equal(args([full(a),full(b)]).lutStrength,Number(v));}
for(const v of ['-1','101','0.5','','NaN']){values.assemblyLutStrength=v;assert.throws(()=>args([full(a),full(b)]));}
values.assemblyLutStrength='100';
assert.throws(()=>args([full(a),full(c)]));
values.assemblyLut='d'.repeat(32);assert.throws(()=>args([full(a),full(b)]));
values.assemblyLut=a;assert.throws(()=>args([full(a),full(b)]));
values.assemblyLut='../outside';assert.throws(()=>args([full(a),full(b)]));
values.assemblyLut='';assert.equal('lutId' in args([full(a),full(b)]),false);
console.log('PASS: assembly validation (4 valid plans, 18 invalid plans rejected, optional LUT omission and integer strength bounds).');
