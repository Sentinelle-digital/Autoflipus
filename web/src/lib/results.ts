import { distanceKm, marketView, warnings, type Listing, type MarketView, type Place } from './market';

export interface Result {
  listing: Listing;
  market?: MarketView;
  warnings: string[];
  distance?: number;
}

export const toResults = (items: Listing[], market: string, place?: Place, peers: Listing[] = []): Result[] =>
  items.map((listing) => {
    const view = marketView(listing, [...items, ...peers], market);
    return { listing, market: view, warnings: warnings(listing, view), distance: place && distanceKm(place, listing) };
  });

/** Adverts worth a look first: priced, with a photo, no warning sign, best margin on top. */
export const bestFirst = (results: Result[]) =>
  results
    .filter(({ listing, warnings: signs }) => listing.price && listing.imageUrl && !signs.length)
    .sort((a, b) => (b.market?.margin ?? -1e9) - (a.market?.margin ?? -1e9));
