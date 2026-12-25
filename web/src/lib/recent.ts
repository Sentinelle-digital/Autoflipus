import { NO_FILTERS, type Filters } from './search';

const KEEP = 5;
const key = (uid: string) => `flipus.recent.${uid}`;

/** Last searches made in this browser, newest first. */
export function recentSearches(uid: string): Filters[] {
  try {
    const saved: unknown = JSON.parse(localStorage.getItem(key(uid)) ?? '[]');
    return Array.isArray(saved) ? saved.filter((item) => typeof item?.q === 'string').map((item) => ({ ...NO_FILTERS, ...item })) : [];
  } catch {
    return [];
  }
}

export function forgetSearches(uid: string) {
  try {
    localStorage.removeItem(key(uid));
  } catch {
    // Closed storage holds nothing to erase.
  }
}

export function rememberSearch(uid: string, filters: Filters) {
  const q = filters.q.trim();
  const others = recentSearches(uid).filter((item) => item.q.toLowerCase() !== q.toLowerCase());
  try {
    localStorage.setItem(key(uid), JSON.stringify([{ ...filters, q }, ...others].slice(0, KEEP)));
  } catch {
    // Storage can be closed (private window): the search itself still works.
  }
}
