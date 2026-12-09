'use strict';
// Camera/lens/perspective/aperture vocabularies adapted from Open Generative AI (MIT).
// See licenses/open-generative-ai.txt and docs/CINEMA_RC36.md.
(function(root){
const cameras={"Full-Frame Cine Digital":"full-frame digital cinema camera","Grand Format 70mm Film":"grand format 70mm film camera","Studio Digital S35":"Super 35 studio digital camera","Classic 16mm Film":"classic 16mm film camera","Modular 8K Digital":"modular 8K digital cinema camera"};
const lenses={"Classic Anamorphic":"classic anamorphic lens","70s Cinema Prime":"1970s cinema prime lens","Premium Modern Prime":"premium modern prime lens","Vintage Prime":"vintage prime lens","Extreme Macro":"extreme macro lens","Creative Tilt Lens":"creative tilt lens effect"};
const focal={"8":"ultra-wide perspective","14":"wide-angle perspective","24":"wide-angle dynamic perspective","35":"natural cinematic perspective","50":"standard perspective","85":"classic portrait perspective"};
const aperture={"f/1.4":"shallow depth of field, creamy bokeh","f/4":"balanced depth of field","f/11":"deep focus clarity, sharp foreground to background"};
const ratios=["16:9","21:9","9:16","1:1","4:5"];
const lights={"soft":"soft diffused light","golden":"golden hour light","lowkey":"low-key dramatic lighting","neon":"neon lighting","natural":"natural available light"};
const moves={"static":"locked-off static shot","dolly":"slow dolly movement","pan":"controlled pan","handheld":"restrained handheld camera"};
function compile(input){
  if(!input||typeof input!=="object"||Array.isArray(input)||Object.keys(input).sort().join(",")!=="aperture,camera,focal,lens,light,move,ratio,subject")throw Error("Paramètres incomplets ou inconnus");
  const {subject,camera,lens,focal:fl,aperture:ap,ratio,light,move}=input;
  if(typeof subject!=="string"||!subject.trim()||subject.length>1000||/[\u0000-\u0008\u000b\u000c\u000e-\u001f]/.test(subject))throw Error("Sujet requis : 1 à 1000 caractères");
  for(const [map,key] of [[cameras,camera],[lenses,lens],[focal,fl],[aperture,ap],[lights,light],[moves,move]])if(typeof key!=="string"||!Object.prototype.hasOwnProperty.call(map,key))throw Error("Réglage inconnu");
  if(!ratios.includes(ratio))throw Error("Ratio inconnu");
  return [subject.trim(),"shot on a "+cameras[camera],"using a "+lenses[lens]+" at "+fl+"mm ("+focal[fl]+")","aperture "+ap,aperture[ap],lights[light],moves[move],"composition "+ratio].join(", ");
}
function shotSheet(input,shots){
  const prompt=compile(input);
  if(!Array.isArray(shots)||shots.length<1||shots.length>12)throw Error("1 à 12 plans");
  let time=0;
  const lines=shots.map((s,i)=>{
    if(!s||typeof s!=="object"||Object.keys(s).sort().join(",")!=="description,seconds"||typeof s.description!=="string"||!s.description.trim()||s.description.length>200||/[\r\n\u0000-\u001f]/.test(s.description)||!Number.isInteger(s.seconds)||s.seconds<1||s.seconds>120)throw Error("Plan invalide : durée entière 1 à 120 s et description 200 caractères");
    const start=time;time+=s.seconds;
    return `${String(i+1).padStart(2,"0")} | ${start}s–${time}s | ${s.description.trim()}`;
  });
  return "STUDIO NIKO — PLAN DE TOURNAGE\nDirection visuelle : "+prompt+"\n\n"+lines.join("\n")+"\n\nDurée totale : "+time+" s";
}
const api=Object.freeze({compile,shotSheet});
if(typeof module==="object"&&module.exports)module.exports=api;else root.NikoCinema=api;
})(typeof globalThis!=="undefined"?globalThis:this);
