import { readdir, writeFile, readFile } from 'node:fs/promises'
import { createHash } from 'node:crypto'
const dist=new URL('../dist/',import.meta.url)
const files=['index.html','manifest.webmanifest','icon-192.png','icon-512.png',...(await readdir(new URL('assets/',dist))).map(f=>'assets/'+f)]
const stamp=(await Promise.all(files.map(f=>readFile(new URL(f,dist))))).reduce((hash,bytes)=>hash.update(bytes),createHash('sha256')).digest('hex').slice(0,14)
const body=`
const shell = 'prakhar-app-${stamp}';
const vision = 'prakhar-vision-pack-v1';
const assets = ${JSON.stringify(files.map(a=>'./'+a))};
self.addEventListener('install', event => {
  event.waitUntil(caches.open(shell).then(cache => cache.addAll(assets)).then(() => self.skipWaiting()));
});
self.addEventListener('activate', event => {
  event.waitUntil(caches.keys().then(keys => Promise.all(keys.filter(key => key.startsWith('prakhar-app-') && key !== shell).map(key => caches.delete(key)))).then(() => self.clients.claim()));
});
self.addEventListener('fetch', event => {
  const request = event.request;
  const url = new URL(request.url);
  const scope = new URL(self.registration.scope);
  if (request.method !== 'GET' || url.origin !== scope.origin || !url.pathname.startsWith(scope.pathname)) return;
  const path = url.pathname.slice(scope.pathname.length);
  if (request.mode === 'navigate') {
    event.respondWith(fetch(request).catch(() => caches.open(shell).then(cache => cache.match('./index.html')).then(value => value || Response.error())));
  } else if (path.startsWith('vision/')) {
    event.respondWith(caches.open(vision).then(async cache => {
      const cached = await cache.match(request);
      if (cached) return cached;
      const response = await fetch(request);
      if (response.ok && response.status === 200) await cache.put(request,response.clone()).catch(() => {});
      return response;
    }));
  } else if (path.startsWith('assets/') || assets.includes('./'+path)) {
    event.respondWith(caches.open(shell).then(cache => cache.match(request, { ignoreVary: true })).then(cached => cached || fetch(request)));
  }
});`
await writeFile(new URL('sw.js',dist),body)
