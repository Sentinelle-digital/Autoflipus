#!/usr/bin/env python3
"""Merge catalog/brands/*.json into the Flipus vehicle catalogue.

Outputs
- app/src/main/assets/vehicle_catalog.json  (read by the app)
- catalog/flipus_catalogue_vehicules.json    (readable master copy)
- catalog/flipus_catalogue_vehicules.csv     (one line per generation, opens in Excel)
- catalog/flipus_catalogue_vehicules.xlsx    (same, when openpyxl is installed)

Euro norms are computed from each generation's years and its category, so the whole
catalogue follows the same rules (see EURO_WINDOWS).
"""
from __future__ import annotations

import csv
import json
import re
import sys
import unicodedata
from pathlib import Path

ROOT = Path(__file__).resolve().parent
REPO = ROOT.parent
CURRENT_YEAR = 2026

CATEGORIES = {"auto", "moto", "utilitaire", "camion", "camping-car", "quad", "voiture-sans-permis"}
FUELS = ["Essence", "Diesel", "Hybride", "Hybride rechargeable", "Électrique", "GPL", "GNC", "Hydrogène"]
FUEL_FIX = {
    "electrique": "Électrique", "electric": "Électrique", "ev": "Électrique", "hybrid": "Hybride",
    "phev": "Hybride rechargeable", "hybride rechargeable": "Hybride rechargeable", "plug-in": "Hybride rechargeable",
    "lpg": "GPL", "cng": "GNC", "gnv": "GNC", "petrol": "Essence", "benzine": "Essence", "hydrogene": "Hydrogène",
    "essence": "Essence", "diesel": "Diesel", "hybride": "Hybride", "gpl": "GPL", "gnc": "GNC",
}

# Years during which new vehicles could be sold with each norm (new types → last registrations).
EURO_WINDOWS = {
    "auto": [("Euro 1", 1992, 1996), ("Euro 2", 1996, 2000), ("Euro 3", 2000, 2005), ("Euro 4", 2005, 2010),
             ("Euro 5", 2009, 2015), ("Euro 6", 2014, 2019), ("Euro 6d-TEMP", 2017, 2020), ("Euro 6d", 2020, 2024),
             ("Euro 6e", 2023, 2027), ("Euro 7", 2027, 9999)],
    "utilitaire": [("Euro 1", 1993, 1997), ("Euro 2", 1997, 2001), ("Euro 3", 2001, 2006), ("Euro 4", 2006, 2011),
                   ("Euro 5", 2010, 2016), ("Euro 6", 2015, 2020), ("Euro 6d-TEMP", 2018, 2021), ("Euro 6d", 2020, 2025),
                   ("Euro 6e", 2024, 2028), ("Euro 7", 2028, 9999)],
    "moto": [("Euro 1", 1999, 2003), ("Euro 2", 2003, 2007), ("Euro 3", 2006, 2017), ("Euro 4", 2016, 2021),
             ("Euro 5", 2020, 2025), ("Euro 5+", 2024, 9999)],
    "voiture-sans-permis": [("Euro 2", 2003, 2017), ("Euro 4", 2017, 2021), ("Euro 5", 2021, 9999)],
    "camion": [("Euro I", 1992, 1996), ("Euro II", 1995, 2001), ("Euro III", 2000, 2006), ("Euro IV", 2005, 2009),
               ("Euro V", 2008, 2014), ("Euro VI", 2013, 2029), ("Euro 7", 2029, 9999)],
}
EURO_WINDOWS["camping-car"] = EURO_WINDOWS["utilitaire"]
EURO_WINDOWS["quad"] = EURO_WINDOWS["moto"]


def fold(text: str) -> str:
    text = unicodedata.normalize("NFD", text.lower())
    return re.sub(r"[^a-z0-9]", "", "".join(c for c in text if not unicodedata.combining(c)))


def norms_for(category: str, start: int, end: int, fuels: list[str]) -> list[str]:
    if fuels and all(f in ("Électrique", "Hydrogène") for f in fuels):
        return ["Zéro émission"]
    found = [name for name, a, b in EURO_WINDOWS[category] if start <= b and end >= a]
    if any(f in ("Électrique", "Hydrogène") for f in fuels):
        found.append("Zéro émission")
    return found


def clean_fuels(raw: list, problems: list[str], where: str) -> list[str]:
    out = []
    for fuel in raw or []:
        fixed = fuel if fuel in FUELS else FUEL_FIX.get(fold(fuel)) or FUEL_FIX.get(str(fuel).strip().lower())
        if not fixed:
            problems.append(f"{where}: unknown fuel {fuel!r}")
            continue
        if fixed not in out:
            out.append(fixed)
    return sorted(out, key=FUELS.index)


def load_brands() -> tuple[list[dict], list[str]]:
    problems: list[str] = []
    merged: dict[str, dict] = {}
    for path in sorted((ROOT / "brands").glob("*.json")):
        try:
            data = json.loads(path.read_text(encoding="utf-8"))
        except json.JSONDecodeError as exc:
            problems.append(f"{path.name}: invalid JSON ({exc})")
            continue
        for brand in data:
            name = str(brand.get("brand", "")).strip()
            if not name:
                problems.append(f"{path.name}: brand without name")
                continue
            key = fold(name)
            target = merged.setdefault(key, {"brand": name, "aliases": [], "country": brand.get("country", ""), "models": []})
            for alias in brand.get("aliases") or []:
                if alias and fold(alias) != key and alias not in target["aliases"]:
                    target["aliases"].append(alias)
            known = {fold(m["name"]): m for m in target["models"]}
            for model in brand.get("models") or []:
                mname = str(model.get("name", "")).strip()
                if not mname:
                    problems.append(f"{name}: model without name")
                    continue
                category = model.get("category", "auto")
                if category not in CATEGORIES:
                    problems.append(f"{name} {mname}: unknown category {category!r} → auto")
                    category = "auto"
                gens = []
                for gen in model.get("generations") or []:
                    where = f"{name} {mname} {gen.get('name', '')}"
                    start = gen.get("from")
                    end = gen.get("to")
                    if not isinstance(start, int) or not (1900 <= start <= CURRENT_YEAR + 1):
                        problems.append(f"{where}: bad start year {start!r}")
                        continue
                    if end is not None and (not isinstance(end, int) or end < start):
                        problems.append(f"{where}: bad end year {end!r} → ongoing")
                        end = None
                    if end is not None and end > CURRENT_YEAR:
                        end = None
                    fuels = clean_fuels(gen.get("fuels"), problems, where)
                    gens.append({
                        "name": str(gen.get("name") or mname).strip(),
                        "code": str(gen.get("code") or "").strip(),
                        "from": start,
                        "to": end,
                        "fuels": fuels,
                        "euro": norms_for(category, start, end or CURRENT_YEAR, fuels),
                    })
                if not gens:
                    problems.append(f"{name} {mname}: no valid generation (skipped)")
                    continue
                gens.sort(key=lambda g: g["from"])
                entry = {
                    "name": mname,
                    "aliases": [a for a in dict.fromkeys(model.get("aliases") or []) if a and fold(a) != fold(mname)],
                    "category": category,
                    "body": str(model.get("body") or ""),
                    "generations": gens,
                }
                if fold(mname) in known:
                    old = known[fold(mname)]
                    seen = {(g["name"], g["from"]) for g in old["generations"]}
                    old["generations"] += [g for g in gens if (g["name"], g["from"]) not in seen]
                    old["generations"].sort(key=lambda g: g["from"])
                    old["aliases"] = list(dict.fromkeys(old["aliases"] + entry["aliases"]))
                else:
                    target["models"].append(entry)
                    known[fold(mname)] = entry
    brands = sorted(merged.values(), key=lambda b: fold(b["brand"]))
    for brand in brands:
        brand["models"].sort(key=lambda m: fold(m["name"]))
    return [b for b in brands if b["models"]], problems


CATEGORY_LABELS = {
    "auto": "Voiture", "moto": "Moto / scooter", "utilitaire": "Utilitaire", "camion": "Camion",
    "camping-car": "Camping-car", "quad": "Quad", "voiture-sans-permis": "Voiture sans permis",
}
HEADERS = ["Catégorie", "Marque", "Modèle", "Génération", "Code", "Carrosserie", "Année début", "Année fin",
           "Carburants", "Normes Euro", "Autres écritures", "Pays marque"]


def rows(brands: list[dict]):
    for brand in brands:
        for model in brand["models"]:
            for gen in model["generations"]:
                yield [
                    CATEGORY_LABELS[model["category"]], brand["brand"], model["name"], gen["name"], gen["code"],
                    model["body"], gen["from"], gen["to"] if gen["to"] else "en production",
                    ", ".join(gen["fuels"]), ", ".join(gen["euro"]), ", ".join(model["aliases"]), brand["country"],
                ]


def main() -> int:
    brands, problems = load_brands()
    models = sum(len(b["models"]) for b in brands)
    gens = sum(len(m["generations"]) for b in brands for m in b["models"])
    payload = {"version": f"{CURRENT_YEAR}-12", "brands": brands}

    asset = REPO / "app/src/main/assets/vehicle_catalog.json"
    asset.parent.mkdir(parents=True, exist_ok=True)
    asset.write_text(json.dumps(payload, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    (ROOT / "flipus_catalogue_vehicules.json").write_text(json.dumps(payload, ensure_ascii=False, indent=1), encoding="utf-8")

    with (ROOT / "flipus_catalogue_vehicules.csv").open("w", encoding="utf-8-sig", newline="") as handle:
        writer = csv.writer(handle, delimiter=";")
        writer.writerow(HEADERS)
        writer.writerows(rows(brands))

    try:
        from openpyxl import Workbook
        from openpyxl.styles import Font, PatternFill
        from openpyxl.utils import get_column_letter
    except ImportError:
        print("openpyxl missing: no .xlsx")
    else:
        book = Workbook()
        sheet = book.active
        sheet.title = "Catalogue"
        sheet.append(HEADERS)
        for row in rows(brands):
            sheet.append(row)
        for cell in sheet[1]:
            cell.font = Font(bold=True, color="FFFFFF")
            cell.fill = PatternFill("solid", fgColor="00A651")
        widths = [18, 20, 26, 26, 10, 14, 11, 13, 40, 40, 34, 10]
        for index, width in enumerate(widths, start=1):
            sheet.column_dimensions[get_column_letter(index)].width = width
        sheet.freeze_panes = "A2"
        sheet.auto_filter.ref = sheet.dimensions
        summary = book.create_sheet("Marques")
        summary.append(["Marque", "Pays", "Catégories", "Modèles", "Générations", "Autres écritures"])
        for cell in summary[1]:
            cell.font = Font(bold=True)
        for brand in brands:
            summary.append([
                brand["brand"], brand["country"],
                ", ".join(sorted({CATEGORY_LABELS[m["category"]] for m in brand["models"]})),
                len(brand["models"]), sum(len(m["generations"]) for m in brand["models"]), ", ".join(brand["aliases"]),
            ])
        summary.column_dimensions["A"].width = 26
        summary.column_dimensions["C"].width = 40
        norms = book.create_sheet("Normes Euro")
        norms.append(["Catégorie", "Norme", "Première année possible", "Dernière année de vente neuve"])
        for cell in norms[1]:
            cell.font = Font(bold=True)
        for category, windows in EURO_WINDOWS.items():
            for name, start, end in windows:
                norms.append([CATEGORY_LABELS[category], name, start, "toujours" if end == 9999 else end])
        norms.append([])
        norms.append(["Règle : une génération reçoit chaque norme dont la période croise ses années de vente."])
        norms.append(["Euro 7 voitures/utilitaires : nouveaux types dès le 29/11/2026, toutes les immatriculations neuves dès le 29/11/2027."])
        norms.append(["Euro 7 camions : 2028-2029. Électrique / hydrogène = Zéro émission."])
        norms.column_dimensions["A"].width = 22
        norms.column_dimensions["B"].width = 16
        book.save(ROOT / "flipus_catalogue_vehicules.xlsx")

    print(f"brands={len(brands)} models={models} generations={gens} problems={len(problems)}")
    for line in problems[:60]:
        print("  -", line)
    return 0


if __name__ == "__main__":
    sys.exit(main())
