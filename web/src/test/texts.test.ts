import { readFileSync, readdirSync } from 'node:fs';
import { join } from 'node:path';
import { describe, expect, it } from 'vitest';
import { translate } from '../lib/i18n';
import { NL } from '../lib/nl';

const root = join(import.meta.dirname, '..');
const files = readdirSync(root, { recursive: true, encoding: 'utf8' }).filter(
  (name) => /\.tsx?$/.test(name) && !/^(services|test)|nl\.ts$|vehicle\.ts$/.test(name),
);
const source = files.map((name) => readFileSync(join(root, name), 'utf8').replace(/\/\/.*$|\/\*[\s\S]*?\*\//gm, '')).join('\n');

describe('Dutch texts', () => {
  it('exist for every t() text', () => {
    const texts = [...source.matchAll(/\bt\(\s*'((?:[^'\\]|\\.)*)'/g)].map((match) => match[1]);
    expect(texts.length).toBeGreaterThan(100);
    expect([...new Set(texts)].filter((text) => !(text in NL))).toEqual([]);
  });

  it('exist for the labels kept in lists', () => {
    // French is recognised by its accents or typographic apostrophe.
    const texts = [...source.matchAll(/'(\p{L}[^'\n]*[À-ÿ’][^'\n]*|[À-ÿ][^'\n]*)'|"([^"\n<>=]*[À-ÿ][^"\n<>=]*)"/gu)].map((match) => match[1] ?? match[2]);
    // Stored for the phone app, or already in its own language.
    const NOT_SHOWN = ['Vérifier avant contact : ', 'Prix déjà baissé de ', 'Français', 'Véhicule', 'Kilométrage', 'VIN (17 caractères)', 'Malus écologique (import)', 'Impuesto de matriculación'];
    const words = readFileSync(join(root, 'lib/market.ts'), 'utf8');
    const missing = [...new Set(texts)].filter(
      (text) => !(text in NL) && !NOT_SHOWN.includes(text) && !(text === text.toLowerCase() && words.includes(text)),
    );
    expect(missing).toEqual([]);
  });

  it('keep the same values to fill in', () => {
    const names = (text: string) => (text.match(/\{\w+\}/g) ?? []).sort();
    for (const [french, dutch] of Object.entries(NL)) expect(names(dutch), french).toEqual(names(french));
  });

  it('are filled in', () => {
    expect(translate('nl', '{count} annonces', { count: 3 })).toBe('3 advertenties');
    expect(translate('fr', 'Texte {unknown}')).toBe('Texte {unknown}');
  });
});
