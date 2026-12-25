import { createContext, useContext } from 'react';
import type { Account, Entitlement, Settings } from '../services/types';
import type { Car, Group } from './cars';
import type { Filters } from './search';
import type { Expense, Vehicle } from './vehicle';

export type AccountPath = '/compte' | '/compte/preferences' | '/compte/forfait' | '/compte/securite' | '/compte/donnees';
export const ACCOUNT_PATHS: AccountPath[] = ['/compte', '/compte/preferences', '/compte/forfait', '/compte/securite', '/compte/donnees'];
export type Page = '/' | '/recherche' | '/stock' | '/alertes' | '/plaque' | AccountPath;
export const FREE_STOCK = 5;

export interface Session {
  account: Account;
  entitlement: Entitlement;
  reloadEntitlement: () => Promise<void>;
  settings: Settings;
  vehicles: Vehicle[] | undefined;
  stockError: boolean;
  expenses: Expense[];
  /** The stock with its margins; undefined until it is loaded. */
  cars: Car[] | undefined;
  stockGroup: Group | undefined;
  setStockGroup: (group: Group | undefined) => void;
  filters: Filters;
  setFilters: (filters: Filters) => void;
  /** Search to run now; a new object starts a new one. */
  wanted: Filters | undefined;
  startSearch: (filters: Filters) => void;
  go: (page: Page) => void;
}

export const SessionContext = createContext<Session | null>(null);

export function useSession(): Session {
  const session = useContext(SessionContext);
  if (!session) throw new Error('No session');
  return session;
}
