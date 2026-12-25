import { services } from '@services';
import { Check, Copy, ExternalLink, Plus, TriangleAlert } from 'lucide-react';
import { useState, type ReactNode } from 'react';
import { FREE_STOCK, useSession, type Page } from '../lib/context';
import { euro, km, safeUrl, signedEuro } from '../lib/format';
import { LANG, t, translate, type Lang } from '../lib/i18n';
import type { Listing } from '../lib/market';
import { importCosts, retailPrice, suggestDeal, type LocalTax } from '../lib/profit';
import { vehicleTitle, type NewVehicle } from '../lib/vehicle';
import type { Result } from '../lib/results';
import { CarPhoto, Drawer, Notice, useAction } from './ui';

export function toVehicle(listing: Listing, marginPercent: number, market: string, usualPrice?: number): NewVehicle {
  const price = listing.price ?? 0;
  const deal = suggestDeal(price, marginPercent, listing.country);
  const resale = usualPrice ? Math.round(usualPrice) : deal.resale;
  const arrival = importCosts(listing.country, market, listing);
  const words = listing.title.split(' ');
  return {
    brand: listing.brand || words[0] || 'Véhicule',
    model: listing.model || words.slice(1, 3).join(' ') || 'Modèle',
    version: listing.version,
    // The phone app needs a year: it stores 2020 too when the advert gives none.
    year: listing.year || 2020,
    mileageKm: listing.mileageKm,
    fuel: listing.fuel || 'À vérifier',
    gearbox: listing.gearbox || 'À vérifier',
    powerHp: listing.powerHp,
    originCountry: listing.country,
    location: listing.location,
    sellerType: listing.sellerType,
    askingPrice: price,
    negotiatedPrice: deal.offer,
    transportCost: arrival.transport,
    inspectionCost: arrival.inspection,
    otherCost: arrival.vat,
    // The preparation counted in the search results stays counted in the stock.
    repairCost: deal.fees,
    resalePrudent: retailPrice(resale * 0.94),
    resaleRealistic: resale,
    resaleAmbitious: retailPrice(resale * 1.06),
    crmStatus: 'TO_CONTACT',
    sourcePlatform: listing.sourceLabel,
    listingUrl: safeUrl(listing.url),
    imageUrl: listing.imageUrl,
    missingFields: [
      ...(price ? [] : ['Prix demandé']), ...(listing.year ? [] : ['Année']),
      ...(listing.mileageKm ? [] : ['Kilométrage']), 'VIN (17 caractères)',
      // Same words as LiveListingStockBuilder in the phone app.
      ...(arrival.tax ? [`${arrival.tax} : à calculer avant d'acheter`] : []),
    ],
  };
}

const TAX_TEXTS: Record<LocalTax, string> = {
  BPM: 'La taxe BPM s’ajoute : calcule-la avant d’acheter.',
  'Malus écologique (import)': 'Le malus écologique français peut s’ajouter : calcule-le avant d’acheter.',
  'Impuesto de matriculación': 'La taxe d’immatriculation espagnole peut s’ajouter : calcule-la avant d’acheter.',
};

export function ListingDrawer({ result: { listing, market, warnings, distance }, onClose }: { result: Result; onClose: () => void }) {
  const { settings, vehicles, entitlement, go } = useSession();
  const { busy, error, run } = useAction();
  const deal = suggestDeal(listing.price ?? 0, settings.targetMarginPercent, listing.country);
  const saved = !!vehicles?.some((vehicle) => vehicle.listingUrl && vehicle.listingUrl === safeUrl(listing.url));
  const full = entitlement.plan === 'FREE' && (vehicles?.length ?? 0) >= FREE_STOCK;
  const url = safeUrl(listing.url);
  const leave = (page: Page) => {
    onClose();
    go(page);
  };
  const arrival = importCosts(listing.country, settings.defaultMarket, listing);
  const imported = arrival.transport + arrival.inspection + arrival.vat;

  return (
    <Drawer
      title={listing.title}
      onClose={onClose}
      footer={
        <>
          {url && <a className="btn btn-soft flex-1" href={url} target="_blank" rel="noreferrer">{t('Voir l’annonce')}<ExternalLink className="size-4" aria-hidden /></a>}
          {saved ? (
            <button type="button" className="btn btn-soft flex-1 text-mojito" onClick={() => leave('/stock')}><Check className="size-4" aria-hidden />{t('Dans ton stock')}</button>
          ) : full ? (
            <button type="button" className="btn btn-main flex-1" onClick={() => leave('/compte')}>{t('Stock plein : voir Pro')}</button>
          ) : (
            <button
              type="button" className="btn btn-main flex-1" disabled={busy || !vehicles}
              onClick={() => run(() => services.addVehicle(toVehicle(listing, settings.targetMarginPercent, settings.defaultMarket, market?.median), `${listing.title} ${listing.description}`))}
            >
              <Plus className="size-4" aria-hidden />{t('Ajouter au stock')}
            </button>
          )}
        </>
      }
    >
      <CarPhoto large url={listing.imageUrl} className="aspect-[16/10] w-full rounded-[0.875rem]" />
      <p className="mt-5 font-display text-4xl font-semibold tabular-nums">{listing.price ? euro(listing.price) : t('Prix à demander')}</p>
      <p className="mt-2 text-mist">
        {[
          listing.year || undefined, listing.mileageKm ? km(listing.mileageKm) : undefined, listing.fuel && t(listing.fuel),
          listing.gearbox && t(listing.gearbox), listing.powerHp ? t('{hp} ch', { hp: listing.powerHp }) : undefined,
          listing.sellerType === 'DEALER' ? t('Professionnel') : listing.sellerType === 'PRIVATE' ? t('Particulier') : undefined,
        ].filter(Boolean).join(' · ')}
      </p>
      <p className="mt-1 text-muted">
        {[listing.location, listing.country, distance !== undefined && t('à {km} km', { km: Math.round(distance) })].filter(Boolean).join(' · ')}
      </p>
      {error && <div className="mt-4"><Notice tone="error">{error}</Notice></div>}

      {warnings.length > 0 && (
        <div className="mt-5 rounded-[0.875rem] border border-coral/35 bg-coral/10 p-4">
          <h3 className="flex items-center gap-2 font-bold text-coral"><TriangleAlert className="size-5" aria-hidden />{t('À vérifier avant de payer')}</h3>
          <ul className="mt-2 list-disc space-y-1 pl-6">{warnings.map((sign) => <li key={sign}>{t(sign)}</li>)}</ul>
        </div>
      )}

      {!!listing.price && (
        <Block title={t('Ton offre')}>
          <Line label={t('Offre à proposer en premier')} value={euro(deal.offer)} strong />
          <Line label={t('Préparation à prévoir')} value={euro(deal.fees)} />
          {imported > 0 && <Line label={t('Import, estimation')} value={euro(imported)} />}
          {arrival.vat > 0 && <p className="pt-2 text-sm text-amber">{t('Voiture presque neuve : la TVA du pays d’arrivée est comptée dans l’import.')}</p>}
          {arrival.tax && <p className="pt-2 text-sm text-amber">{t(TAX_TEXTS[arrival.tax])}</p>}
        </Block>
      )}

      <Block title={t('Prix du marché')}>
        {market ? (
          <>
            <Line label={t('Prix courant ({count} annonces similaires)', { count: market.peers.length })} value={euro(market.median)} />
            <Line
              label={market.below >= 0 ? t('Sous le prix courant') : t('Au-dessus du prix courant')}
              value={`${Math.abs(Math.round(market.below))} %`}
            />
            <Line label={t('Marge possible')} value={signedEuro(market.margin)} strong tone={market.margin > 0 ? 'text-mojito' : 'text-coral'} />
            <ul className="mt-3 space-y-2 border-t border-line pt-3 text-sm">
              {market.peers.slice(0, 5).map((peer) => (
                <li key={peer.id} className="flex justify-between gap-4">
                  <a href={safeUrl(peer.url)} target="_blank" rel="noreferrer" className="truncate text-mist underline decoration-white/25 hover:text-ivory">
                    {[peer.year, peer.mileageKm ? km(peer.mileageKm) : undefined, peer.sourceLabel].filter(Boolean).join(' · ')}
                  </a>
                  <span className="shrink-0 tabular-nums">{euro(peer.price!)}</span>
                </li>
              ))}
            </ul>
            <p className="mt-3 text-sm text-muted">{t('Calculé sur des prix demandés, pas sur des ventes réelles.')}</p>
          </>
        ) : (
          <p className="text-mist">{t('Pas assez d’annonces similaires dans cette recherche pour comparer. Cherche le modèle exact, sans filtre.')}</p>
        )}
      </Block>

      {!!listing.price && <SellerMessage listing={listing} offer={deal.offer} />}
      {listing.description && <Block title={t('Description')}><p className="whitespace-pre-line text-mist">{listing.description}</p></Block>}
    </Drawer>
  );
}

function SellerMessage({ listing, offer }: { listing: Listing; offer: number }) {
  const [lang, setLang] = useState<Lang>(listing.country === 'NL' ? 'nl' : LANG);
  const [copied, setCopied] = useState(false);
  const car = [listing.brand, listing.model].filter(Boolean).join(' ') || vehicleTitle({ brand: listing.title, model: '' });
  const text = translate(
    lang,
    'Bonjour, votre {car} m’intéresse. En tenant compte de la préparation à prévoir, je peux proposer {price}. Quand puis-je venir la voir ?',
    { car, price: euro(offer) },
  );
  return (
    <Block title={t('Message au vendeur')}>
      <p lang={lang} className="rounded-xl bg-white/5 p-4">{text}</p>
      <div className="mt-3 flex flex-wrap gap-2">
        {(['fr', 'nl'] as const).map((code) => (
          <button key={code} type="button" className="chip" aria-pressed={lang === code} onClick={() => setLang(code)}>{code.toUpperCase()}</button>
        ))}
        <button
          type="button" className="chip ml-auto"
          onClick={async () => {
            await navigator.clipboard.writeText(text).then(() => setCopied(true), () => undefined);
            setTimeout(() => setCopied(false), 2000);
          }}
        >
          {copied ? <Check className="size-4" aria-hidden /> : <Copy className="size-4" aria-hidden />}
          {copied ? t('Copié') : t('Copier')}
        </button>
      </div>
    </Block>
  );
}

export function Block({ title, children }: { title: string; children: ReactNode }) {
  return <section className="panel mt-5 p-5"><h3 className="mb-3 text-lg font-bold">{title}</h3>{children}</section>;
}

export function Line({ label, value, strong, tone = '' }: { label: string; value: string; strong?: boolean; tone?: string }) {
  return (
    <div className="flex items-baseline justify-between gap-4 py-1.5">
      <span className="text-mist">{label}</span>
      <span className={`shrink-0 tabular-nums ${strong ? 'text-xl font-bold' : 'font-semibold'} ${tone}`}>{value}</span>
    </div>
  );
}
