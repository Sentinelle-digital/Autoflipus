// Shows the alerts sent by the server (AlertNotifier.browser_message in backend/app/services/alerts.py).
const SEEN = 'flipus-announced';
const KEPT = 500;

self.addEventListener('install', () => self.skipWaiting());
self.addEventListener('activate', (event) => event.waitUntil(self.clients.claim()));

/** True the first time an advert comes in. Kept on disk: the server can forget what it sent. */
async function isNew(id) {
  if (!id) return true;
  const seen = await caches.open(SEEN);
  const key = `/announced/${encodeURIComponent(id)}`;
  if (await seen.match(key)) return false;
  await seen.put(key, new Response(''));
  const all = await seen.keys();
  await Promise.all(all.slice(0, Math.max(0, all.length - KEPT)).map((old) => seen.delete(old)));
  return true;
}

const https = (url) => (typeof url === 'string' && url.startsWith('https://') ? url : undefined);

async function show({ title, body, id, url, image }) {
  if (!title || !(await isNew(id))) return;
  await self.registration.showNotification(title, {
    body, icon: '/apple-touch-icon.png', image: https(image), tag: id || 'flipus', data: { url: https(url) },
  });
}

// One at a time, so that two copies of an advert arriving together cannot both be new.
let queue = Promise.resolve();
self.addEventListener('push', (event) => {
  let data = {};
  try {
    data = event.data.json().data ?? {};
  } catch {
    return;
  }
  queue = queue.then(() => show(data)).catch(() => undefined);
  event.waitUntil(queue);
});

self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  event.waitUntil(self.clients.openWindow(event.notification.data?.url ?? '/alertes'));
});
