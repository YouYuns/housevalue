// Minimal pass-through Service Worker for PWA installability (no stale API caching)
self.addEventListener('install', () => {
  self.skipWaiting()
})

self.addEventListener('activate', (event) => {
  event.waitUntil(self.clients.claim())
})

self.addEventListener('fetch', () => {
  // Always use network to keep live real-estate prices fresh
})
