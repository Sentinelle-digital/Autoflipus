# Flipus : design de l'application

Application mobile Android (Jetpack Compose). Dark mode exclusif, outil pro de sourcing et de revente de véhicules.
Références : AutoScout24 (clarté), Linear / Raycast (élégance dark), Revolut (premium).

## 1. Tokens

### Couleurs (`ui/theme/Color.kt`)

| Token | Valeur | Usage |
|---|---|---|
| `Background` | `#0A0C10` | Fond de l'app |
| `Surface` | `#14171C` | Cartes, barre de recherche, nav |
| `SurfaceElevated` | `#1E222A` | Panneaux d'analyse, boutons icône, chips inactives |
| `Primary` | `#00C853` | Accent unique, actions, prix cible |
| `PrimaryHover` | `#00E676` | Survol / accent clair |
| `PrimaryMuted` | `rgba(0,200,83,0.15)` | Pills sélectionnées, badges discrets |
| `TextPrimary` | `#FFFFFF` | Prix, titres |
| `TextSecondary` | `#A0A7B5` | Meta, labels |
| `TextTertiary` | `#6B7280` | Captions, notes |
| `Success` | `#00C853` | Statut OK |
| `Warning` | `#FFB300` | Vigilance, estimation |
| `Danger` | `#FF5252` | Erreur, risque élevé |
| `DangerMuted` | `rgba(255,82,82,0.15)` | Badge risque (discret) |
| `Border` | `rgba(255,255,255,0.09)` | Bordure par défaut |
| `BorderStrong` | `rgba(255,255,255,0.18)` | Séparateurs, contours actifs |

Les anciens noms (`TerminalObsidian`, `SignalOrange`, `MojitoGreen`, `MarketCyan`…) sont conservés comme alias des nouveaux tokens pour que tous les écrans héritent du thème sans régression.

### Typographie (`ui/theme/Type.kt`)

| Rôle | Style | Police |
|---|---|---|
| Prix | 28 sp / Bold / blanc, chiffres tabulaires | Space Grotesk |
| Titre véhicule | 17 sp / SemiBold | Inter |
| Meta (année, km, carburant) | 14 sp / Regular / `TextSecondary` | Inter |
| Caption / badge | 12 sp / Medium | Inter |
| Titres d'écran | 20 sp / SemiBold | Space Grotesk |

### Espacement & rayons (`ui/theme/Dimens.kt`)

- `Spacing` : xs 4, sm 8, md 12, lg 16, xl 20, xxl 24, xxxl 32.
- `AutoFlipRadius` : carte 20, bouton 12, recherche 12, chip 20, panneau 12, image 14, pill 50.
- `AutoFlipSize` : barre de navigation 80, chip 36, bouton 48, barre de recherche 48, photo véhicule 224.

### Principes visuels

- Beaucoup d'espace, coins arrondis 16–20 px, ombres absentes.
- Bordures en filet `rgba(255,255,255,0.09)`.
- Hiérarchie stricte : Photo → Prix → Titre → Infos → Actions.
- Les cartes sont un peu plus claires en haut (`CardBrush`), comme éclairées.
- Carburant, boîte et puissance restent neutres : seules les infos qui aident à décider sont en couleur.
- Un seul accent vert. Les badges de risque sont dans des fonds à 15 % d'opacité et ne crient jamais plus fort que le véhicule.

## 2. Composants (`ui/components/DesignSystem.kt`)

| Composant | Spec |
|---|---|
| `AutoFlipSearchBar` | Hauteur 48, fond `Surface`, rayon 12, icône loupe, anneau vert au focus |
| `AutoFlipPrimaryButton` | Hauteur 48 (40 en variante compacte), rayon 12, fond `Primary`, texte sombre |
| `AutoFlipFilterChip` | Hauteur 36, rayon 20, fond `Surface` inactif, `PrimaryMuted` + texte `Primary` actif |
| `AutoFlipIconButton` | Carré 36, rayon 10, fond `SurfaceElevated`, filet `Border` |
| `VehicleCardSkeleton` | Bloc photo 224 + barres prix/titre/meta/actions, pulsation douce 900 ms |
| `StatusPill` | Pill 12 sp Medium, sans bordure, fond teinté |
| `TerminalCardContainer` | Carte rayon 18, fond `Surface`, filet, padding 16, pas d'ombre |
| `NearMeSheet` | Panneau « Près de moi » : ville ou position, rayon 25 à 200 km |
| Panneau « Filtres » | Filtres courants, puis « Plus de filtres » ; bouton « Voir les annonces » toujours visible |
| `ActiveSourcesSheet` | Panneau « Sources actives » (voir § 5) |

## 3. VehicleCard (`ui/components/ListingFlipCard.kt`)

Carte recto-verso, rayon 18, fond `Surface`, clic = retournement 3D doux + haptique.

**Recto**
1. `ImageContainer` 210 dp plein cadre, photo HD, `SourceBadge` (drapeau + portail) en haut à gauche, `CategoryTag` en haut à droite. Pills sombres `rgba(15,17,21,0.8)`.
2. Contenu padding 16 :
   - Prix 26 sp Bold blanc (`PriceTextStyle`). Si prix inconnu : « Prix sur l'annonce » en 17 sp secondaire.
   - Titre véhicule 17 sp SemiBold, 2 lignes max.
   - Meta 14 sp `TextSecondary` : `1999 • 205 332 km • Essence • Boîte • Euro`.
   - Pills discrètes : opportunité, vigilance, « Nouveau », « Pépite < 1 000 € ».
   - Panneau d'analyse (fond `SurfaceElevated`, rayon 12) : Prix négociant (vert) / Prix de rachat / Revente.
   - Footer : `ScoreBadge` en pill discrète (point coloré selon le risque + « Score 64 ») à gauche ; à droite `+ Suivre` (vert, 36 dp, rayon 12) + Ouvrir + Partager + Retourner.
3. Micro-interactions : haptique sur Suivre et retourner, échelle 0.985 à l'appui, apparition douce dans la liste.

**Verso** : photo HD 180 dp, description nettoyée, provenance, points de vigilance, calcul de marge (Prudent / Réaliste / Au top), vendeur (WhatsApp + appel), fiche complète.

## 4. Navigation (`ui/AutoFlipApp.kt`)

- **Top bar** : logo Flipus, badge « Pro » (pill `PrimaryMuted`, passe en « Vue Client » en mode discret), icône bouclier avec compteur d'alertes.
- **Bottom bar** : hauteur 80 dp, fond `Surface`, filet supérieur 1 dp, 4 onglets — Accueil, Sourcing, Stock, Compte. Sur grand écran, un rail latéral ajoute Radar. Actif = `Primary` + indicator `PrimaryMuted`, inactif = `TextSecondary`.

## 5. Écran Sourcing (`ui/screens/MarketplaceSearchScreen.kt`)

1. En-tête « Sourcing » + raccourcis Catalogue / Analyser.
2. Barre de recherche 48 dp + bouton « Trouver » 48 dp.
3. Chips scrollables :
   - Catégories : Toutes, Citadine, Berline, Break, SUV, Électrique/Hybride, Utilitaire, Moto…
   - Outils : Prix, Année, Pays, Options, Sources actives, Recherches, Groupes.
   - Presets 1 tap : Bonnes affaires, Pépites < 1k, Citadines < 10k…
4. Options avancées repliées (marché, langue, budget, année, km, carburant, boîte, vendeur, Euro, provenance, tri, switches alertes).
5. Résultats :
   - Chargement : 3 squelettes de VehicleCard + ligne d'état.
   - Succès : pill « X annonces • Y sites », bouton « Sources actives », bouton Actualiser, chips par site, puis VehicleCards espacées de 16 dp.
   - Échec / vide : `EmptyTerminalState` avec relance.
   - Pull-to-refresh : tirer la liste vers le bas relance une recherche.
6. **Sources actives** (remplace l'ancien log technique) :
   - Titre, dernière synchronisation, bouton Actualiser.
   - Statistiques : sources actives, annonces, sources en échec.
   - Sections par pays : Belgique, Pays-Bas, Luxembourg, France, Allemagne, Espagne, International.
   - Chaque ligne : point de statut coloré, drapeau + nom, nombre d'annonces, latence (ms), statut d'erreur, switch activer/désactiver.
   - Désactiver une source masque immédiatement ses annonces dans les résultats et les compteurs.

## 6. Autres écrans

- **Accueil** (`TerminalDashboardScreen.kt`) : stats rapides en grille 2×2 (Suivis, En négociation, Vendus, Bénéfice réalisé), hero compact avec CTA « Scanner tous les sites », bloc Alertes en direct, puis Opportunités du jour (squelettes au chargement).
- **Détail annonce** : verso de la VehicleCard (galerie photo, analyse de prix, notes, CTA) + fiche complète.
- **Stock** (`CrmPipelineScreen.kt`) : strip Kanban léger en haut — À contacter / En négociation / Acheté / Archivé — avec compteurs, filtre au tap, puis dossier du véhicule.
- **Compte** (`SettingsScreen.kt`) : carte compte, carte Sources liées (ouvre Sourcing), carte Abonnement Pro, alertes, sauvegarde / export, notifications.
- **Radar**, **Marché**, **Analyseur** : héritent des tokens et des surfaces.

## 7. Recommandations d'implémentation

- **Android / Compose (implémentation actuelle)** : les tokens sont des `val` Kotlin dans `ui/theme`, exposés aussi via `MaterialTheme.colorScheme`. Les alias historiques évitent une migration fichier par fichier.
- **React Native** : miroir des tokens dans `theme/tokens.ts` (`colors`, `spacing`, `radius`, `typography`) ; composants `VehicleCard`, `FilterChip`, `PrimaryButton`, `SearchBar`, `SourcesSheet` ; utiliser `react-native-reanimated` pour le flip et `expo-haptics` pour le retour haptique.
- **Flutter** : `ThemeData.dark()` + `ThemeExtension<AutoFlipTokens>` ; `VehicleCard` en `AnimatedBuilder` + `Transform` (rotation Y) ; `HapticFeedback.mediumImpact()` ; `ModalBottomSheet` pour les sources.
- **Règles non négociables** : Photo + Prix d'abord, 16 dp entre les cartes, aucun badge plus saturé que le prix, un pro doit scanner 30 annonces en moins de 40 secondes.
