import { euro } from './format';
import { t } from './i18n';

// Same reading of the Dutch register as DutchPlateReport in the Android app.
export type Level = 'good' | 'info' | 'warning' | 'danger';
export interface Finding {
  level: Level;
  text: string;
}
export interface PlateReport {
  plate: string;
  title: string;
  details: string;
  findings: Finding[];
}

type Row = Record<string, string | undefined>;
const ORDER: Level[] = ['danger', 'warning', 'info', 'good'];
const FUELS: Record<string, string> = {
  Benzine: 'Essence', Elektriciteit: 'Électrique', Waterstof: 'Hydrogène', Alcohol: 'Éthanol',
};

export function normalizePlate(raw: string): string | undefined {
  const plate = raw.toUpperCase().replace(/[\s.-]/g, '');
  return /^(?=.*[A-Z])(?=.*\d)[A-Z\d]{6}$/.test(plate) ? plate : undefined;
}

function day(raw: string | undefined): string | undefined {
  return raw && /^\d{8}$/.test(raw) ? `${raw.slice(6)}/${raw.slice(4, 6)}/${raw.slice(0, 4)}` : undefined;
}

export function readPlate(plate: string, row: Row, fuels: string[], today: string): PlateReport {
  const findings: Finding[] = [];
  const add = (level: Level, text: string) => findings.push({ level, text });

  const last = row.jaar_laatste_registratie_tellerstand
    ? ` ${t('Dernier relevé : {year}.', { year: row.jaar_laatste_registratie_tellerstand })}`
    : '';
  if (row.tellerstandoordeel === 'Logisch') {
    add('good', t('Kilométrage logique : chaque relevé est plus haut que le précédent.') + last);
  } else if (row.tellerstandoordeel === 'Onlogisch') {
    add('danger', t('Kilométrage illogique : un relevé est plus bas que le précédent. Compteur peut-être trafiqué, ou erreur de saisie.') + last);
  } else {
    add('info', t('Le registre ne se prononce pas sur le kilométrage. Demande les factures d’entretien.') + last);
  }

  const expiry = day(row.vervaldatum_apk);
  if (!expiry) add('info', t('Aucune date de contrôle technique (APK) au registre.'));
  else if (row.vervaldatum_apk! < today) add('warning', t('Contrôle technique (APK) expiré depuis le {date}.', { date: expiry }));
  else add('good', t('Contrôle technique (APK) valable jusqu’au {date}.', { date: expiry }));

  if (row.openstaande_terugroepactie_indicator === 'Ja') {
    add('warning', t('Rappel constructeur pas encore réparé. Demande la preuve de réparation.'));
  } else if (row.openstaande_terugroepactie_indicator === 'Nee') {
    add('good', t('Aucun rappel constructeur en attente.'));
  }
  if (row.tenaamstellen_mogelijk === 'Nee') {
    add('danger', t('Changement de propriétaire bloqué au registre. Fais régler ça avant de payer.'));
  }
  if (row.export_indicator === 'Ja') {
    add('warning', t('Déclarée exportée : elle n’est plus censée rouler avec cette plaque.'));
  }
  if (row.taxi_indicator === 'Ja') add('warning', t('Enregistrée comme taxi : usure et kilométrage souvent élevés.'));
  if (row.wam_verzekerd === 'Nee') {
    add('info', t('Pas d’assurance obligatoire active. C’est courant chez un marchand, mais pas d’essai sur route sans assurance.'));
  }
  const firstUse = row.datum_eerste_toelating;
  const firstDutch = row.datum_eerste_tenaamstelling_in_nederland;
  if (day(firstUse) && day(firstDutch) && firstDutch!.slice(0, 4) > firstUse!.slice(0, 4)) {
    add('info', t('Sans doute importée : aux Pays-Bas depuis le {date} seulement. Son passé à l’étranger peut manquer ici.', { date: day(firstDutch)! }));
  }

  const brand = row.merk?.trim() ?? '';
  const name = (row.handelsbenaming ?? '').trim();
  const price = Number(row.catalogusprijs);
  return {
    plate,
    title: [brand, name.startsWith(brand) ? name.slice(brand.length).trim() : name].filter(Boolean).join(' ') || plate,
    details: [
      day(firstUse) && t('1re mise en circulation {date}', { date: day(firstUse)! }),
      [...new Set(fuels)].map((fuel) => t(FUELS[fuel] ?? fuel)).join(' + '),
      price > 0 && t('prix neuf {price}', { price: euro(price) }),
    ].filter(Boolean).join(' • '),
    findings: findings.sort((a, b) => ORDER.indexOf(a.level) - ORDER.indexOf(b.level)),
  };
}

async function rows(dataset: string, plate: string): Promise<Row[]> {
  const answer = await fetch(`https://opendata.rdw.nl/resource/${dataset}.json?kenteken=${plate}`);
  if (!answer.ok) throw new Error(`RDW HTTP ${answer.status}`);
  return answer.json();
}

/** Asks the open register straight from the browser; undefined when the plate is unknown there. */
export async function checkPlate(plate: string): Promise<PlateReport | undefined> {
  const [vehicles, fuels] = await Promise.all([
    rows('m9d7-ebf2', plate),
    // Only a detail: the report is still useful without the fuel.
    rows('8ys7-d773', plate).catch((): Row[] => []),
  ]);
  if (!vehicles[0]) return undefined;
  const today = new Date().toISOString().slice(0, 10).replaceAll('-', '');
  return readPlate(plate, vehicles[0], fuels.flatMap((row) => row.brandstof_omschrijving ?? []), today);
}
