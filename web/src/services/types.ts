import type { Listing } from '../lib/market';
import type { Filters } from '../lib/search';
import type { Expense, NewVehicle, Vehicle } from '../lib/vehicle';

export interface Account {
  uid: string;
  name: string;
  email: string;
  emailVerified: boolean;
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
  usesPassword(): boolean;
  deleteAccount(): Promise<void>;

  entitlement(): Promise<Entitlement>;
  watchSettings(onChange: (settings: Settings) => void): () => void;
  saveSettings(settings: Settings): Promise<void>;
  watchVehicles(onChange: (vehicles: Vehicle[]) => void, onError: () => void): () => void;
  watchExpenses(onChange: (expenses: Expense[]) => void): () => void;
  addVehicle(vehicle: NewVehicle, listingText: string): Promise<string>;
  updateVehicle(id: string, fields: Partial<NewVehicle>): Promise<void>;
  deleteVehicle(id: string): Promise<void>;
  addExpense(vehicleId: string, label: string, amount: number): Promise<void>;
  deleteExpense(id: string): Promise<void>;

  search(filters: Filters, signal: AbortSignal): Promise<SearchAnswer>;
  alerts(): Promise<Alert[]>;
  alertEvents(): Promise<AlertEvent[]>;
  createAlert(filters: Filters, name: string): Promise<void>;
  setAlert(id: number, enabled: boolean): Promise<void>;
  deleteAlert(id: number): Promise<void>;
}
