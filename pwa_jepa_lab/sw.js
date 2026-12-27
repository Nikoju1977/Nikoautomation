'use strict';
importScripts('./assets.js');
const PREFIX='niko-jepa-lab-';
const CACHE=PREFIX+self.NIKO_VERSION;
const base=new URL('./',self.location);
const assetUrls=new Set(self.NIKO_ASSETS.map(asset=>new URL(asset,base).href));
self.addEventListener('install',event=>{
  event.waitUntil((async()=>{const cache=await caches.open(CACHE);await cache.addAll([...assetUrls]);await self.skipWaiting();})());
});
self.addEventListener('activate',event=>{
  event.waitUntil((async()=>{await Promise.all((await caches.keys()).filter(key=>key.startsWith(PREFIX)&&key!==CACHE).map(key=>caches.delete(key)));await self.clients.claim();})());
});
self.addEventListener('fetch',event=>{
  if(event.request.method!=='GET')return;
  const url=new URL(event.request.url);
  if(url.origin!==base.origin||!url.pathname.startsWith(base.pathname))return;
  const isNavigation=event.request.mode==='navigate';
  if(!isNavigation&&!assetUrls.has(url.href))return;
  event.respondWith((async()=>{const cache=await caches.open(CACHE);
    if(isNavigation){const shell=await cache.match(new URL('index.html',base));return shell||fetch(event.request);}
    return (await cache.match(event.request))||fetch(event.request);
  })());
});
