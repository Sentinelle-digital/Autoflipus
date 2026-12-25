import { createContext, useContext } from 'react';
import type { Account, Entitlement, Settings } from '../services/types';
import type { Filters } from './search';
import type { Expense, Vehicle } from './vehicle';

export type Page = '/' | '/stock' | '/alertes' | '/plaque' | '/compte';
export const FREE_STOCK = 5;

export interface Session {
  account: Account;
  entitlement: Entitlement;
  reloadEntitlement: () => Promise<void>;
  settings: Settings;
  vehicles: Vehicle[] | undefined;
  stockError: boolean;
  expenses: Expense[];
  filters: Filters;
  setFilters: (filters: Filters) => void;
  go: (page: Page) => void;
}

export const SessionContext = createContext<Session | null>(null);

export function useSession(): Session {
  const session = useContext(SessionContext);
  if (!session) throw new Error('No session');
  return session;
}
