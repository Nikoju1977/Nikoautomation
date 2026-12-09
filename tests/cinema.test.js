'use strict';
function runTests(api){
 const input={subject:"Panthère noire",camera:"Full-Frame Cine Digital",lens:"Classic Anamorphic",focal:"35",aperture:"f/4",ratio:"9:16",light:"lowkey",move:"dolly"};
 let count=0;function check(ok){if(!ok)throw Error("Assertion "+(count+1));count++}function rejects(fn){let rejected=false;try{fn()}catch(e){rejected=true}check(rejected)}
 const p=api.compile(input);check(p.startsWith("Panthère noire, shot on a full-frame"));check(p.includes("35mm"));check(p.includes("balanced depth of field"));check(p.includes("9:16"));check(p.includes("slow dolly"));
 const s=api.shotSheet(input,[{description:"Plan large",seconds:5},{description:"Gros plan",seconds:7}]);check(s.includes("0s–5s"));check(s.includes("5s–12s"));check(s.endsWith("12 s"));
 rejects(()=>api.compile({...input,subject:" "}));rejects(()=>api.compile({...input,camera:"__proto__"}));rejects(()=>api.compile({...input,ratio:"3:2"}));rejects(()=>api.compile({...input,apiKey:"secret"}));rejects(()=>api.shotSheet(input,[]));rejects(()=>api.shotSheet(input,[{description:"X",seconds:0}]));rejects(()=>api.shotSheet(input,[{description:"X\nY",seconds:3}]));rejects(()=>api.shotSheet(input,[{description:"X",seconds:1.5}]));rejects(()=>api.shotSheet(input,Array(13).fill({description:"X",seconds:1})));rejects(()=>api.compile({...input,subject:"a".repeat(1001)}));
 return count;
}
console.log(runTests(require('../app/src/main/assets/cinema.js'))+' cinema assertions PASS');
