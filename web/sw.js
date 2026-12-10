// يحفظ ملفات التطبيق عشان يفتح بسرعة وبدون إنترنت (الصوت يحتاج إنترنت)
const CACHE = "juzamma-v11";
const FILES = [
  "./", "index.html", "style.css", "quran.js", "app.js", "manifest.json",
  "data/mushaf30.json", "data/juz30.json",
  "fonts/q45.woff2", "fonts/q46.woff2", "fonts/q47.woff2", "fonts/qB.woff2", "fonts/qS.woff2", "fonts/amiri.woff2",
  "icons/icon-180.png", "icons/icon-192.png", "icons/icon-512.png"
];
self.addEventListener("install", e => {
  e.waitUntil(caches.open(CACHE).then(c => c.addAll(FILES)).then(() => self.skipWaiting()));
});
self.addEventListener("activate", e => {
  e.waitUntil(caches.keys().then(keys => Promise.all(keys.filter(k => k !== CACHE).map(k => caches.delete(k))))
    .then(() => self.clients.claim()));
});
self.addEventListener("fetch", e => {
  const url = new URL(e.request.url);
  if (url.origin !== location.origin) return; // الصوت والتجويد من الإنترنت مباشرة
  // نجيب الجديد أول، وإذا ما فيه إنترنت نستخدم المحفوظ
  e.respondWith(fetch(e.request).then(r => {
    const copy = r.clone();
    caches.open(CACHE).then(c => c.put(e.request, copy));
    return r;
  }).catch(() => caches.match(e.request)));
});
