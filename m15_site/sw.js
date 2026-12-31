/* 戈帷杀官网：强制网络优先，绕过浏览器 HTTP 缓存，清理历史页面缓存。 */
const VER = 'geweisha-site-v2';

self.addEventListener('install', () => {
  self.skipWaiting();
});

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== VER).map((k) => caches.delete(k))))
      .then(() => self.clients.claim())
  );
});

self.addEventListener('fetch', (event) => {
  if (event.request.method !== 'GET') return;
  // cache:'reload' 强制绕过 HTTP max-age=600 缓存，向网络取最新版本
  const fresh = new Request(event.request, { cache: 'reload' });
  event.respondWith(
    fetch(fresh)
      .then((res) => {
        if (res.ok) {
          const copy = res.clone();
          caches.open(VER).then((c) => c.put(event.request, copy)).catch(() => {});
        }
        return res;
      })
      .catch(() => caches.match(event.request))
  );
});
