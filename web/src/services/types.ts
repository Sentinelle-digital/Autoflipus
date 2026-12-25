import type { Listing } from '../lib/market';
import type { Filters } from '../lib/search';
import type { Expense, NewVehicle, Vehicle } from '../lib/vehicle';

export interface Account {
  uid: string;
  name: string;
  email: string;
  emailVerified: boolean;
  photoUrl?: string;
  createdAt?: string;
  lastSignInAt?: string;
  google: boolean;
  password: boolean;
}

export type Plan = 'FREE' | 'PRO' | 'BUSINESS';

export interface Entitlement {
  /** What the account may use now: a running trial counts as Pro. */
  plan: Plan;
  trialEndsAt?: number;
  /** Pro is not on sale yet, so the trial goes on after its end date. */
  trialOpenEnded?: boolean;
  needsEmail?: boolean;
}

export interface Settings {
  displayName: string;
  defaultMarket: string;
  targetMarginPercent: number;
}

export interface SearchAnswer {
  items: Listing[];
  /** Adverts of the resale country, to compare prices only. */
  peers?: Listing[];
  total: number;
  sources: { source: string; label: string; status: 'ok' | 'busy' | 'unavailable'; count: number }[];
  plan: Plan;
  searches_left: number | null;
}

export interface Alert {
  id: number;
  name: string;
  query: string;
  countries: string[];
  min_price: number | null;
  max_price: number | null;
  min_year: number | null;
  max_mileage_km: number | null;
  fuel: string;
  gearbox: string;
  enabled: boolean;
}

export interface AlertEvent {
  id: number;
  title: string;
  listing_url: string;
  price: number | null;
  image_url?: string | null;
  year?: number | null;
  mileage_km?: number | null;
  created_at: string;
}

/** A line of the inspection list, shared with the phone. */
export interface VehicleCheck {
  checkKey: string;
  completed: boolean;
}

export interface Note {
  id: string;
  content: string;
  createdAtMs: number;
}

/**
 * Alerts shown by this browser. `phone`: the Android app already shows them on this device.
 * `blocked`: the person refused notifications for this site.
 */
export type BrowserAlerts = 'unsupported' | 'phone' | 'blocked' | 'off' | 'on';

/** Error with a code the screens know (see `lib/errors.ts`). */
export class ServiceError extends Error {
  constructor(readonly code: string) {
    super(code);
  }
}

export interface Services {
  watchAccount(onChange: (account: Account | null) => void): () => void;
  signInWithGoogle(): Promise<void>;
  signIn(email: string, password: string): Promise<void>;
  signUp(email: string, password: string): Promise<void>;
  resetPassword(email: string): Promise<void>;
  sendVerification(): Promise<void>;
  refreshAccount(): Promise<void>;
  signOut(): Promise<void>;
  /** Asks for the sign-in again, which must come before the account is erased. */
  confirmIdentity(password?: string): Promise<void>;
  deleteAccount(): Promise<void>;
  /** Changes the password, or adds one to an account made with Google. */
  setPassword(password: string): Promise<void>;
  linkGoogle(): Promise<void>;
  /** The address changes once the link sent to the new one is opened. */
  changeEmail(email: string): Promise<void>;
  signOutEverywhere(): Promise<void>;
  /** Everything Flipus keeps about this account, as the person may ask for it. */
  exportData(): Promise<Record<string, unknown>>;

  entitlement(): Promise<Entitlement>;
  /** Is Pro on sale for this account, and did it ask to be told? */
  proStatus(): Promise<{ open: boolean; reserved: boolean }>;
  reservePro(): Promise<void>;
  watchSettings(onChange: (settings: Settings) => void): () => void;
  saveSettings(settings: Settings): Promise<void>;
  watchVehicles(onChange: (vehicles: Vehicle[]) => void, onError: () => void): () => void;
  watchExpenses(onChange: (expenses: Expense[]) => void): () => void;
  addVehicle(vehicle: NewVehicle, listingText: string): Promise<string>;
  updateVehicle(id: string, fields: Partial<NewVehicle>): Promise<void>;
  deleteVehicle(id: string): Promise<void>;
  addExpense(vehicleId: string, label: string, amount: number): Promise<void>;
  deleteExpense(id: string): Promise<void>;
  watchChecks(vehicleId: string, onChange: (checks: VehicleCheck[]) => void, onError: () => void): () => void;
  setCheck(vehicleId: string, checkKey: string, label: string, completed: boolean): Promise<void>;
  watchNotes(vehicleId: string, onChange: (notes: Note[]) => void, onError: () => void): () => void;
  addNote(vehicleId: string, content: string): Promise<void>;
  deleteNote(id: string): Promise<void>;

  search(filters: Filters, signal: AbortSignal, market: string): Promise<SearchAnswer>;
  alerts(): Promise<Alert[]>;
  alertEvents(): Promise<AlertEvent[]>;
  createAlert(filters: Filters, name: string): Promise<void>;
  setAlert(id: number, enabled: boolean): Promise<void>;
  deleteAlert(id: number): Promise<void>;

  browserAlerts(): BrowserAlerts;
  setBrowserAlerts(on: boolean): Promise<void>;
  testBrowserAlerts(): Promise<void>;
  /** At each visit: the browser's address changes now and then, and a browser serves one account. */
  renewBrowserAlerts(): Promise<void>;
}
