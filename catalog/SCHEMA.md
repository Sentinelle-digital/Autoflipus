# Vehicle catalogue brand file schema (one JSON file per group)

The file is a JSON array of brand objects:

```json
[
  {
    "brand": "Volkswagen",
    "aliases": ["VW"],
    "country": "DE",
    "models": [
      {
        "name": "Golf",
        "aliases": ["Golf Variant", "Golf SW"],
        "category": "auto",
        "body": "compacte",
        "generations": [
          {"name": "Golf IV", "code": "1J", "from": 1997, "to": 2003, "fuels": ["Essence", "Diesel", "GPL"]},
          {"name": "Golf VIII", "code": "CD", "from": 2020, "to": null, "fuels": ["Essence", "Diesel", "Hybride", "Hybride rechargeable"]}
        ]
      }
    ]
  }
]
```

Rules
- `category`: one of `auto`, `moto`, `utilitaire`, `camion`, `camping-car`, `quad`, `voiture-sans-permis`.
- `body`: auto: `citadine`, `compacte`, `berline`, `break`, `suv`, `monospace`, `coupe`, `cabriolet`, `pick-up`, `sportive`;
  utilitaire: `fourgonnette`, `fourgon`, `plateau`, `minibus`; moto: `roadster`, `sportive`, `trail`, `scooter`, `custom`,
  `routiere`, `cross-enduro`, `supermotard`, `125`, `electrique`; camion: `porteur`, `tracteur`; camping-car: `profile`, `integral`, `capucine`, `van`.
- `fuels` (exact spelling): `Essence`, `Diesel`, `Hybride`, `Hybride rechargeable`, `Électrique`, `GPL`, `GNC`, `Hydrogène`.
- `from` / `to`: model years sold in Europe; `to: null` when still on sale (today is December 2026).
- Cover every model sold in Europe (BE, NL, LU, FR, DE, ES) from 1990 to 2026, including vans and the
  current Chinese / electric models. Older iconic models are optional.
- Every generation listed separately with its real years. If unsure about exact years, give your best
  estimate (±1 year is fine) rather than skipping the generation.
- `aliases` = other ways sellers write the model ("T-Max", "Tmax"; "Série 3", "3 Series", "3er").
  Keep them short; do not list engine versions.
- Names as written by the maker in Europe ("Classe C" is written "C-Klasse"/"Classe C"/"C-Class": use "Classe C"
  as name and the others as aliases). Use French names when the French market name differs.
- No comments, no trailing commas: the file must parse with `python3 -m json.tool`.
