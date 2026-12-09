'use strict';
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
// Exercise the actual production function, not a second implementation.
const source = fs.readFileSync(path.join(__dirname, '../app/src/main/assets/app.js'), 'utf8');
const start = source.indexOf('function shiftVoiceCues(cues,value){');
const end = source.indexOf('async function prepareVoiceCaptions(fmt){', start);
assert.ok(start >= 0 && end > start, 'Production cue correction function missing');
const shift = vm.runInNewContext(source.slice(start, end) + '\nshiftVoiceCues');
const plain = v => JSON.parse(JSON.stringify(v));
const cue = (start_ms, end_ms, text='Bonjour') => ({start_ms,end_ms,text});
const original = Object.freeze([Object.freeze(cue(100,1500)),Object.freeze(cue(1500,2000,'été'))]);
let checks = 0;
function test(name, fn) { fn(); checks++; console.log('PASS:',name); }
test('zero shift',()=>assert.deepEqual(plain(shift(original,'0')),original));
test('positive shift',()=>assert.deepEqual(plain(shift(original,'500')),[cue(600,2000),cue(2000,2500,'été')]));
test('negative shift to zero',()=>assert.deepEqual(plain(shift(original,'-100')),[cue(0,1400),cue(1400,1900,'été')]));
test('no mutation',()=>assert.deepEqual(original,[cue(100,1500),cue(1500,2000,'été')]));
test('negative overflow',()=>assert.throws(()=>shift(original,'-101'),/hors chronologie/));
test('upper bound',()=>assert.deepEqual(plain(shift([cue(0,1)],'86399998')),[cue(86399998,86399999)]));
test('upper overflow',()=>assert.throws(()=>shift([cue(0,1)],'86399999'),/hors chronologie/));
test('fractional or nonnumeric shifts',()=>{for(const v of ['0.1','1e3','NaN','',null,2])assert.throws(()=>shift(original,v));});
test('unsafe integer',()=>assert.throws(()=>shift(original,'9007199254740993')));
test('overlapping or reversed cues',()=>{assert.throws(()=>shift([cue(0,100),cue(99,200)],'0'));assert.throws(()=>shift([cue(1,1)],'0'));});
test('invalid cue',()=>{for(const v of [null,cue(-1,1),cue(0,1.5),cue(0,1,null)])assert.throws(()=>shift([v],'0'));});
test('cue count bound',()=>{assert.throws(()=>shift([],'0'));assert.throws(()=>shift(Array.from({length:201},(_,i)=>cue(i,i+1)),'0'));assert.equal(shift(Array.from({length:200},(_,i)=>cue(i,i+1)),'0').length,200);});
console.log(`Voice timing: ${checks}/12 tests PASS`);
