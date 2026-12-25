import { initializeApp } from 'firebase/app';
import {
  EmailAuthProvider, GoogleAuthProvider, browserLocalPersistence, browserPopupRedirectResolver,
  connectAuthEmulator, createUserWithEmailAndPassword, initializeAuth, linkWithCredential, linkWithPopup, onIdTokenChanged,
  reauthenticateWithCredential,
  reauthenticateWithPopup, sendEmailVerification, sendPasswordResetEmail, signInWithEmailAndPassword,
  signInWithPopup, signOut, updatePassword, verifyBeforeUpdateEmail, type User,
} from 'firebase/auth';
import {
  Timestamp, collection, connectFirestoreEmulator, deleteDoc, deleteField, doc, getDoc, getDocs, getFirestore, onSnapshot, query,
  serverTimestamp, setDoc, updateDoc, where, writeBatch, type DocumentData,
} from 'firebase/firestore';
import { LANG } from '../lib/i18n';
import { serverQuery } from '../lib/search';
import { CHECKLIST, cleanFields, firstRisk, type Expense, type Vehicle } from '../lib/vehicle';
import { ServiceError, type Account, type Plan, type Services } from './types';

// Public identifiers: the access rules are in firestore.rules and on the server.
const app = initializeApp({
  apiKey: 'AIzaSyAf9vnj-UBA0PLq5RwQmjx2pWcMgNDseuI',
  authDomain: 'flipus-7bafa.firebaseapp.com',
  projectId: 'flipus-7bafa',
  messagingSenderId: '467848961479',
  appId: '1:467848961479:web:288fdd65bc64a0d8cccde2',
});
const SERVER = 'https://flipus-alertes.fly.dev/v1';

const auth = initializeAuth(app, {
  persistence: browserLocalPersistence,
  popupRedirectResolver: browserPopupRedirectResolver,
});
auth.languageCode = LANG;
const db = getFirestore(app);
// Test accounts and a test database on this machine (see README.md); absent from the real build.
if (import.meta.env.VITE_EMULATORS) {
  connectAuthEmulator(auth, 'http://127.0.0.1:9099', { disableWarnings: true });
  connectFirestoreEmulator(db, '127.0.0.1', 8080);
}

function user(): User {
  if (!auth.currentUser) throw new ServiceError('signed_out');
  return auth.currentUser;
}

const mine = (...path: string[]) => doc(db, 'users', user().uid, ...path);
const mineAll = (name: string) => collection(db, 'users', user().uid, name);

async function call<T>(path: string, init: RequestInit = {}): Promise<T> {
  const token = await user().getIdToken();
  let answer: Response;
  try {
    answer = await fetch(SERVER + path, {
      ...init,
      headers: { Authorization: `Bearer ${token}`, ...(init.body ? { 'Content-Type': 'application/json' } : {}) },
    });
  } catch (error) {
    if (init.signal?.aborted) throw error;
    throw new ServiceError('unreachable');
  }
  if (answer.ok) return answer.status === 204 ? (undefined as T) : answer.json();
  const body = await answer.json().catch(() => ({}));
  const detail = typeof body.detail === 'string' ? body.detail.split(':')[0] : '';
  throw new ServiceError(detail || `http_${answer.status}`);
}

/** The phone writes this document too: whichever is first creates it. */
async function ensureProfile(current: User) {
  const ref = doc(db, 'users', current.uid);
  const email = (current.email ?? '').slice(0, 160);
  const known = await getDoc(ref);
  if (known.exists()) {
    // The address can change from the security page: the profile follows.
    if (email && known.data().email !== email) await updateDoc(ref, { email, updatedAt: serverTimestamp() });
    return;
  }
  await setDoc(ref, {
    userId: current.uid,
    displayName: (current.displayName || email.split('@')[0] || 'Acheteur Pro').slice(0, 120),
    ...(email ? { email } : {}),
    defaultMarket: 'BE',
    targetMarginPercent: 15,
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

const time = (value: unknown) => (value instanceof Timestamp ? value.toMillis() : undefined);
/** Firestore values as plain JSON, dates included. */
const plain = (data: DocumentData | undefined) =>
  data && Object.fromEntries(Object.entries(data).map(([key, value]) => [key, value instanceof Timestamp ? value.toDate().toISOString() : value]));
const hasProvider = (current: User, id: string) => current.providerData.some((provider) => provider.providerId === id);
// Every collection of firestore.rules under users/{uid}.
const COLLECTIONS = [
  'vehicles', 'expenses', 'vehicleChecks', 'notes', 'transactions', 'documents', 'listings', 'marketComparables',
  'riskAssessments', 'notifications', 'entitlements', 'usage',
];
const newest = (a: { createdAtMs: number }, b: { createdAtMs: number }) => b.createdAtMs - a.createdAtMs;

const PUSH_KEY = 'flipus.push';
/** The account whose alerts this browser shows, and its address for the server. */
function savedPush(): { uid: string; token: string } | undefined {
  try {
    const saved = JSON.parse(localStorage.getItem(PUSH_KEY) ?? 'null');
    return typeof saved?.uid === 'string' && typeof saved.token === 'string' ? saved : undefined;
  } catch {
    return undefined;
  }
}

async function pushTools() {
  const { deleteToken, getMessaging, getToken } = await import('firebase/messaging');
  return { deleteToken, getToken, messaging: getMessaging(app) };
}

async function startPush() {
  const { getToken, messaging } = await pushTools();
  await navigator.serviceWorker.register('/sw.js');
  const token = await getToken(messaging, { serviceWorkerRegistration: await navigator.serviceWorker.ready });
  const old = savedPush();
  await call('/account/browsers', { method: 'PUT', body: JSON.stringify({ token, language: LANG }) });
  localStorage.setItem(PUSH_KEY, JSON.stringify({ uid: user().uid, token }));
  if (old && old.uid === user().uid && old.token !== token) await removePush(old.token);
}

const removePush = (token: string) =>
  call<void>('/account/browsers/remove', { method: 'POST', body: JSON.stringify({ token, language: LANG }) });

/** Google stops delivering to this browser, even when our server cannot be told. */
async function dropPush() {
  const { deleteToken, messaging } = await pushTools();
  await deleteToken(messaging);
  localStorage.removeItem(PUSH_KEY);
}

async function stopPush() {
  const saved = savedPush();
  if (!saved) return;
  await dropPush();
  // Without this the server finds out by itself at the next advert.
  await removePush(saved.token).catch(() => undefined);
}

const live: Services = {
  watchAccount: (onChange) =>
    onIdTokenChanged(auth, (current) => {
      const account: Account | null = current && {
        uid: current.uid,
        name: current.displayName ?? '',
        email: current.email ?? '',
        emailVerified: current.emailVerified,
        photoUrl: current.photoURL ?? undefined,
        createdAt: current.metadata.creationTime,
        lastSignInAt: current.metadata.lastSignInTime,
        google: hasProvider(current, 'google.com'),
        password: hasProvider(current, 'password'),
      };
      onChange(account);
    }),
  async signInWithGoogle() {
    const provider = new GoogleAuthProvider();
    provider.setCustomParameters({ prompt: 'select_account' });
    await signInWithPopup(auth, provider);
  },
  async signIn(email, password) {
    await signInWithEmailAndPassword(auth, email, password);
  },
  async signUp(email, password) {
    const { user: created } = await createUserWithEmailAndPassword(auth, email, password);
    await sendEmailVerification(created);
  },
  resetPassword: (email) => sendPasswordResetEmail(auth, email),
  sendVerification: () => sendEmailVerification(user()),
  async refreshAccount() {
    await user().reload();
    await user().getIdToken(true);
  },
  async signOut() {
    // The next person on this computer must not see these alerts. A failure never keeps anyone signed in.
    if (savedPush()) await Promise.race([stopPush().catch(() => undefined), new Promise((done) => setTimeout(done, 4000))]);
    await signOut(auth);
  },
  async confirmIdentity(password) {
    if (password !== undefined) {
      await reauthenticateWithCredential(user(), EmailAuthProvider.credential(user().email ?? '', password));
    } else {
      await reauthenticateWithPopup(user(), new GoogleAuthProvider());
    }
  },
  async deleteAccount() {
    await call('/account', { method: 'DELETE' });
    if (savedPush()) await dropPush().catch(() => undefined);
    await signOut(auth);
  },
  async setPassword(password) {
    if (hasProvider(user(), 'password')) await updatePassword(user(), password);
    else await linkWithCredential(user(), EmailAuthProvider.credential(user().email ?? '', password));
    await live.refreshAccount();
  },
  async linkGoogle() {
    await linkWithPopup(user(), new GoogleAuthProvider());
    await live.refreshAccount();
  },
  changeEmail: (email) => verifyBeforeUpdateEmail(user(), email),
  async signOutEverywhere() {
    await call('/account/sign-out-everywhere', { method: 'POST' });
    if (savedPush()) await dropPush().catch(() => undefined);
    await signOut(auth);
  },
  async exportData() {
    const current = user();
    const [profile, rules, ...lists] = await Promise.all([
      getDoc(mine()),
      live.alerts().catch((error) => {
        // A free account has no alerts to give back.
        if (error instanceof ServiceError && error.code === 'plan_upgrade_required') return [];
        throw error;
      }),
      ...COLLECTIONS.map((name) => getDocs(mineAll(name))),
    ]);
    return {
      exportedAt: new Date().toISOString(),
      account: {
        uid: current.uid, email: current.email, name: current.displayName,
        createdAt: current.metadata.creationTime, lastSignInAt: current.metadata.lastSignInTime,
        signInMethods: current.providerData.map((provider) => provider.providerId),
      },
      profile: plain(profile.data()),
      alerts: rules,
      ...Object.fromEntries(lists.map((list, i) => [COLLECTIONS[i], list.docs.map((entry) => ({ id: entry.id, ...plain(entry.data()) }))])),
    };
  },

  async entitlement() {
    await ensureProfile(user());
    const stored = (await getDoc(mine('entitlements', 'current'))).data();
    const plan: Plan = stored?.plan === 'PRO' || stored?.plan === 'BUSINESS' ? stored.plan : 'FREE';
    if (plan !== 'FREE') return { plan };
    try {
      // Same free Pro days as on the phone: one trial per person, given by the server.
      const trial = await call<{ trial_ends_at_ms: number; open_ended: boolean }>('/account/trial', { method: 'POST' });
      const running = trial.open_ended || trial.trial_ends_at_ms > Date.now();
      return { plan: running ? 'PRO' : 'FREE', trialEndsAt: trial.trial_ends_at_ms, trialOpenEnded: trial.open_ended };
    } catch (error) {
      if (error instanceof ServiceError && error.code === 'email_not_verified') return { plan, needsEmail: true };
      const endsAt = time(stored?.trialEndsAt);
      return { plan: endsAt && endsAt > Date.now() ? 'PRO' : 'FREE', trialEndsAt: endsAt };
    }
  },
  proStatus: () => call('/billing/status'),
  reservePro: () => call('/billing/reservation', { method: 'POST' }),
  watchSettings: (onChange) =>
    onSnapshot(mine(), (snap) => {
      const data = snap.data();
      if (data) {
        onChange({
          displayName: data.displayName ?? '',
          defaultMarket: data.defaultMarket ?? 'BE',
          targetMarginPercent: data.targetMarginPercent ?? 15,
        });
      }
    }, () => undefined),
  saveSettings: (settings) => updateDoc(mine(), { ...settings, updatedAt: serverTimestamp() }),
  watchVehicles: (onChange, onError) =>
    onSnapshot(mineAll('vehicles'), (snap) => {
      onChange(
        snap.docs
          .map((entry) => ({
            ...entry.data(),
            id: entry.id,
            createdAtMs: time(entry.data({ serverTimestamps: 'estimate' }).createdAt) ?? 0,
          }) as Vehicle)
          .sort(newest),
      );
    }, onError),
  watchExpenses: (onChange) =>
    onSnapshot(mineAll('expenses'), (snap) => {
      onChange(snap.docs.map((entry) => ({ ...entry.data(), id: entry.id }) as Expense));
    }, () => undefined),
  async addVehicle(vehicle, listingText) {
    const { uid } = user();
    const ref = doc(mineAll('vehicles'));
    const risk = firstRisk(vehicle, listingText);
    const stamp = { userId: uid, createdAt: serverTimestamp(), updatedAt: serverTimestamp() };
    const batch = writeBatch(db);
    const fields = Object.entries(cleanFields(vehicle)).filter(([, value]) => value !== undefined);
    batch.set(ref, { ...Object.fromEntries(fields), riskScore: risk.score, riskLevel: risk.level, ...stamp });
    batch.set(mine('riskAssessments', ref.id), {
      vehicleId: ref.id, vigilanceScore: risk.score, riskLevel: risk.level, recommendation: risk.recommendation,
      detectedFlags: risk.flags, triggeredMotifs: risk.motifs, pendingVerifications: CHECKLIST.map(([, label]) => label),
      ...stamp,
    });
    for (const [checkKey, label] of CHECKLIST) {
      batch.set(mine('vehicleChecks', `${ref.id}_${checkKey}`), {
        vehicleId: ref.id, checkKey, label, completed: false, ...stamp,
      });
    }
    await batch.commit();
    return ref.id;
  },
  async updateVehicle(id, fields) {
    const changes: DocumentData = { updatedAt: serverTimestamp() };
    for (const [key, value] of Object.entries(cleanFields(fields))) changes[key] = value === undefined ? deleteField() : value;
    await updateDoc(mine('vehicles', id), changes);
  },
  deleteVehicle: (id) => deleteDoc(mine('vehicles', id)),
  async addExpense(vehicleId, label, amount) {
    const name = label.trim().slice(0, 160) || 'Frais';
    await setDoc(doc(mineAll('expenses')), {
      userId: user().uid, vehicleId, category: 'AUTRE', label: name, amount: Math.min(1_000_000, Math.max(0, amount)),
      createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    });
  },
  deleteExpense: (id) => deleteDoc(mine('expenses', id)),
  watchChecks: (vehicleId, onChange, onError) =>
    onSnapshot(query(mineAll('vehicleChecks'), where('vehicleId', '==', vehicleId)), (snap) => {
      onChange(snap.docs.map((entry) => ({ checkKey: entry.data().checkKey, completed: entry.data().completed === true })));
    }, onError),
  async setCheck(vehicleId, checkKey, label, completed) {
    const ref = mine('vehicleChecks', `${vehicleId}_${checkKey}`);
    if ((await getDoc(ref)).exists()) {
      await updateDoc(ref, { completed, updatedAt: serverTimestamp() });
    } else {
      await setDoc(ref, { userId: user().uid, vehicleId, checkKey, label, completed, createdAt: serverTimestamp(), updatedAt: serverTimestamp() });
    }
  },
  watchNotes: (vehicleId, onChange, onError) =>
    onSnapshot(query(mineAll('notes'), where('vehicleId', '==', vehicleId)), (snap) => {
      onChange(
        snap.docs
          .map((entry) => ({ id: entry.id, content: String(entry.data().content ?? ''), createdAtMs: time(entry.data({ serverTimestamps: 'estimate' }).createdAt) ?? 0 }))
          .sort(newest),
      );
    }, onError),
  addNote: (vehicleId, content) =>
    setDoc(doc(mineAll('notes')), {
      userId: user().uid, vehicleId, noteType: 'NOTE', content: content.trim().slice(0, 4000),
      createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
    }),
  deleteNote: (id) => deleteDoc(mine('notes', id)),

  search: (filters, signal, market) => call(`/web/search?${serverQuery(filters, market)}`, { signal }),
  alerts: async () => (await call<{ alerts: Awaited<ReturnType<Services['alerts']>> }>('/alerts?limit=100')).alerts,
  alertEvents: async () =>
    (await call<{ events: Awaited<ReturnType<Services['alertEvents']>> }>('/alert-events?limit=30')).events,
  createAlert: (filters, name) =>
    call('/alerts', {
      method: 'POST',
      body: JSON.stringify({
        name: name.slice(0, 120), query: filters.q.trim(), language: LANG,
        countries: filters.country ? [filters.country] : [],
        min_price: filters.minPrice, max_price: filters.maxPrice, min_year: filters.minYear,
        max_mileage_km: filters.maxMileage, fuel: filters.fuel, gearbox: filters.gearbox, enabled: true,
      }),
    }),
  setAlert: (id, enabled) => call(`/alerts/${id}`, { method: 'PATCH', body: JSON.stringify({ enabled }) }),
  deleteAlert: (id) => call(`/alerts/${id}`, { method: 'DELETE' }),

  browserAlerts() {
    // The Android app already shows them there: the same advert would ring twice.
    if (/Android/i.test(navigator.userAgent)) return 'phone';
    if (!('serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window)) return 'unsupported';
    if (Notification.permission === 'denied') return 'blocked';
    return Notification.permission === 'granted' && savedPush()?.uid === user().uid ? 'on' : 'off';
  },
  async setBrowserAlerts(on) {
    if (!on) return stopPush();
    // Asked first, straight after the click: some browsers refuse the question later.
    if ((await Notification.requestPermission()) !== 'granted') throw new ServiceError('notifications_refused');
    await startPush();
  },
  async testBrowserAlerts() {
    await call('/account/browsers/test', { method: 'POST', body: JSON.stringify({ token: savedPush()?.token ?? '', language: LANG }) });
  },
  async renewBrowserAlerts() {
    const saved = savedPush();
    if (!saved) return;
    if (saved.uid !== user().uid) await dropPush();
    else if (live.browserAlerts() === 'on') await startPush();
  },
};

export const services = live;
