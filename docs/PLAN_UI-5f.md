# Plan UI-5f — Accueil personnalisable façon Google Health

Pas de commit automatique : l'utilisateur commite lui-même. Arrêts accessibilité à la fin de E et F.

## Étapes

- [x] **A** — Retouches visuelles (icônes, chip série, cercles 1-2-3, label Pompes semaine) — commitée
- [x] **B** — Modèle de pages + DataStore (`home/HomeLayout.kt`, `HomeLayoutRepository.kt`, DataStore « home »). Corrigée : deux types de page, 4 pages max, emplacements vides — en attente de validation sur téléphone (accessibilité) avant commit
- [ ] **C** — Nouvelles tuiles
- [ ] **D** — Actions au tap
- [ ] **E** — Écran « Modifier l'accueil » *(lire health_edit_2.jpeg, health_edit_3.jpeg, health_goals.jpeg avant)* — **arrêt accessibilité + résumé pour commit**
- [ ] **F** — Détail des objectifs *(lire les mêmes références avant)* — **arrêt accessibilité + résumé pour commit**
- [ ] **G** — Captures / mesures

## Décisions validées

- Record de série initialisé avec le max calculable sur l'historique `KEEP_DAYS`.
- `ProgressScreen` reçoit un paramètre de focus (+ petite carte série).
- Tuile Jokers sans appli bloquée → « Aucune appli bloquée à débloquer ».
- Tuile Défis du jour = même logique que le bouton principal.
- Détail appli bloquée = feuille réutilisant la carte « Temps restant ».
- Défis suggérés aussi pour les objectifs « sous tes limites » et « sans joker », avec coaching expliquant le lien.
- Pas de mode Standard/Expanded.
- « Maximum en 1 minute » reporté.
- Séries 3 × 10 gérées dans `ChallengeFlowScreen`, 20 min de récompense.
- Défis suggérés = même comportement que le défi libre actuel.

## Modèle de pages (correction de B)

- Deux types de page : `RING_TILES` (anneau + 3 tuiles empilées) et `GRID` (6 tuiles, 2 colonnes × 3 lignes, sans anneau — réf. `health_today_grid.jpeg`). Le type est dans le modèle et dans l'encodage stocké (`TYPE:ANNEAU:EMPLACEMENTS`, vide = `_`).
- 4 pages maximum, 1 minimum.
- Emplacements fixes par type (3 ou 6) ; `null` = emplacement vide. Une tuile retirée sans remplacement laisse un emplacement vide, de même un anneau retiré (`ring = null`) sur une page RING_TILES.
- Affichage d'un emplacement vide sur l'Accueil : tuile grise (ou disque gris pour l'anneau) avec un « + » qui ouvrira l'édition (toast « Bientôt » jusqu'à l'étape E).
- Une tuile n'apparaît qu'une fois sur tout l'Accueil.
- Ancien format de stockage de B (jamais écrit sur disque) : non repris, retombe sur la disposition d'origine.

## Spec UI-5f d'origine

Ce fichier ne contient PAS le texte intégral de la spec UI-5f (sections 1 à 5) : seulement le plan A–G, les décisions de reprise et la correction de B ci-dessus. À recoller si besoin.

## Références

`docs/ref/health_edit_1..3.jpeg`, `health_goal_detail.jpeg`, `health_goals.jpeg`, `health_tile_normal.jpeg`, `health_tile_rewarded.jpeg`.
