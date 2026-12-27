const assert=require('node:assert/strict');
const fs=require('node:fs');
const {chromium}=require(process.env.PLAYWRIGHT_MODULE);
(async()=>{
const browser=await chromium.launch({executablePath:process.env.CHROME_PATH,headless:true,args:['--no-sandbox']});
try {
 const context=await browser.newContext({viewport:{width:390,height:844},serviceWorkers:'allow'});
 const page=await context.newPage();const external=[];const errors=[];
 context.on('request',req=>{if(!req.url().startsWith('http://127.0.0.1:8765/')&&!req.url().startsWith('blob:'))external.push(req.url());});
 page.on('pageerror',err=>errors.push(String(err)));
 await page.goto('http://127.0.0.1:8765/');
 const manifest=await (await page.request.get('http://127.0.0.1:8765/manifest.webmanifest')).json();
 assert.equal(manifest.display,'standalone');assert.equal(manifest.icons.length,2);
 const wait=(selector,state)=>page.waitForFunction(([s,t])=>document.querySelector(s).dataset.state===t,[selector,state],{timeout:120000});
 await wait('#offline','ready');await wait('#modelStatus','empty');
 await page.locator('#model').setInputFiles({name:'invalid.onnx',mimeType:'application/octet-stream',buffer:Buffer.from('bad')});
 await wait('#modelStatus','error');assert.equal(await page.locator('#run').isDisabled(),true);
 await page.locator('#model').setInputFiles(process.env.MODEL_PATH);await wait('#modelStatus','ready');
 async function qualify(){await page.locator('#run').click();await page.waitForFunction(()=>['pass','error'].includes(document.querySelector('#result').dataset.state),undefined,{timeout:120000});assert.equal(await page.locator('#result').textContent(),'3/3 tests réussis.');return await page.locator('#details li').allTextContents();}
 const online=await qualify();
 await page.locator('#model').setInputFiles({name:'bad.onnx',mimeType:'application/octet-stream',buffer:Buffer.from('bad')});await wait('#modelStatus','error');assert.equal(await page.locator('#run').isDisabled(),false);
 await context.setOffline(true);await page.reload();await wait('#modelStatus','ready');await wait('#offline','ready');const offline=await qualify();
 await page.screenshot({path:'proof-pwa/screen.png',fullPage:true});await page.locator('#remove').click();await wait('#modelStatus','empty');await page.reload();await wait('#modelStatus','empty');assert.equal(await page.locator('#run').isDisabled(),true);
 assert.deepEqual(external,[]);assert.deepEqual(errors,[]);
 const proof={manifest:true,serviceWorker:true,invalidRejected:true,online,offline,persistence:true,removal:true,externalRequests:external,pageErrors:errors,modelIncludedInPwa:false};
 fs.writeFileSync('proof-pwa/results.json',JSON.stringify(proof,null,2));console.log(JSON.stringify(proof,null,2));
}finally{await browser.close();}
})().catch(err=>{console.error(err);process.exit(1);});
