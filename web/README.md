# Flipus web

The web version of the Android app, at https://app.flipus.be: search, stock, alerts, Dutch plate check
and account. Same Firebase account, same plan and same stock as on the phone.

- **Accounts and stock**: Firebase Auth and Firestore, straight from the browser. `firestore.rules`
  decides what an account may read and write.
- **Search, trial and alerts**: the server in `backend/`, called with the Firebase sign-in token. The
  page holds no key. A browser cannot read the advert sites itself.
  A search covers Belgium and the Netherlands, or one other country; `peers` then brings adverts of the
  resale country, to compare prices only.
- **Account** (`/compte`): name, preferences, plan, sign-in methods, sign-out of every device, download
  and deletion of the data. The settings are the ones of the phone app; the language is kept per browser.
- Alerts on the computer: off until the person turns them on. `public/sw.js` shows them and remembers what it
  announced, so an advert rings once per browser. Not offered on Android, where the app already notifies.
- **Plate check**: open data of the Dutch register (RDW), straight from the browser.
- **Position** ("Près de moi"): used in the page only, never sent.

The margin and market rules in `src/lib/` follow the Kotlin engines (`ProfitabilityEngine`,
`CommercialOpportunityEngine`, `DutchPlateReport`): change both together.

## Commands

```bash
npm ci
npm run dev -- --mode demo   # made-up data, no account (add ?free, ?empty, ?signedout, ?offline)
npm run dev                  # real Firebase project
npm run lint && npm test && npm run build
```

`VITE_EMULATORS=1 npm run dev` uses the Firebase emulators (Auth on 9099, Firestore on 8080) instead
of the real project.

Texts are written in French; each one needs its Dutch line in `src/lib/nl.ts` (`npm test` checks it).

## Publishing

`dist/` goes to the Cloudflare Pages project `flipus-app`. A new host must be added to
`AUTOFLIP_CORS_ORIGINS` in `backend/fly.toml` and to the authorized domains of Firebase Auth. A new
outside service must be added to the Content-Security-Policy in `public/_headers`.
