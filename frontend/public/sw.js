/**
 * MES Service Worker（PWA 基础缓存）：
 * - 静态壳（HTML/JS/CSS/图标/manifest）cache-first，车间断网也能打开应用壳；
 * - 页面导航 network-first，断网回退缓存壳；
 * - /api 请求永不缓存（生产数据必须实时，断网时明确报错而非给旧数据误导操作）。
 * 发版时递增 CACHE_VERSION 即可清旧壳。
 */
const CACHE_VERSION = 'mes-shell-v1'
const SHELL = ['./', './index.html', './manifest.webmanifest', './icons/icon.svg']

self.addEventListener('install', (event) => {
  event.waitUntil(
    caches.open(CACHE_VERSION).then((cache) => cache.addAll(SHELL)).then(() => self.skipWaiting()),
  )
})

self.addEventListener('activate', (event) => {
  event.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== CACHE_VERSION).map((k) => caches.delete(k))))
      .then(() => self.clients.claim()),
  )
})

self.addEventListener('fetch', (event) => {
  const url = new URL(event.request.url)
  if (event.request.method !== 'GET') return
  if (url.pathname.includes('/api/')) return // API 直连网络，不缓存
  if (event.request.mode === 'navigate') {
    event.respondWith(
      fetch(event.request).catch(() => caches.match('./index.html')),
    )
    return
  }
  event.respondWith(
    caches.match(event.request).then(
      (cached) =>
        cached ||
        fetch(event.request).then((resp) => {
          if (resp.ok && url.origin === self.location.origin) {
            const copy = resp.clone()
            caches.open(CACHE_VERSION).then((cache) => cache.put(event.request, copy))
          }
          return resp
        }),
    ),
  )
})
