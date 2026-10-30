# Plan UI-5f — Accueil personnalisable façon Google Health

Pas de commit automatique : l'utilisateur commite lui-même. Arrêts accessibilité à la fin de E et F.

## Étapes

- [x] **A** — Retouches visuelles (icônes, chip série, cercles 1-2-3, label Pompes semaine) — commitée
- [x] **B** — Modèle de pages + DataStore (`home/HomeLayout.kt`, `HomeLayoutRepository.kt`, DataStore « home »), deux types de page, 4 pages max, emplacements vides — vérifiée sur téléphone, commitée
- [x] **C** — Nouvelles tuiles (Pompes semaine, Série, Meilleure série ; record de série persisté dans le DataStore « home »)
- [x] **D** — Actions au tap (`HomeScreen.onTile`, `ProgressFocus` + carte « Série » dans Progrès)
- [x] **E** (codée, en attente de validation sur téléphone) — Écran « Modifier l'accueil » (`EditHomeScreen`) *(lire health_edit_2.jpeg, health_edit_3.jpeg, health_goals.jpeg avant)* — **arrêt accessibilité + résumé pour commit**
- [x] **F** (codée, en attente de validation sur téléphone) — Détail des objectifs (`GoalDetailScreen`, `GoalCoaching`, séries 3 × 10 dans `ChallengeFlowScreen`) *(lire les mêmes références avant)* — **arrêt accessibilité + résumé pour commit**
- [x] **G** (captures faites, corrections installées, à re-vérifier après réactivation de l'accessibilité) — Captures / mesures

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

Les décisions de reprise ci-dessus priment en cas de conflit avec cette spec. La section 1 correspond à l'étape A (faite).

Références : docs/ref/health_edit_1.jpeg, health_edit_2.jpeg, health_edit_3.jpeg (écran "Edit focus"), health_goals.jpeg (cartes d'objectifs, sceau vert "atteint"), health_goal_detail.jpeg (détail d'un objectif). Fidélité stricte, mesure comme pour UI-5d.

### 1. Retouches visuelles de l'Accueil (FAIT, étape A)
Icônes des tuiles agrandies selon mesure ; chip haut-gauche = flamme + nombre ; cercles d'objectifs 1 2 3 remplis de gauche à droite ; anneau hebdo labellisé "Pompes semaine".

### 2. Actions au tap sur les tuiles (remplacent le Bottom Sheet de description)
- Appli bloquée : si bloquée → écran de défi ; sinon → détail du temps restant par appli.
- Jokers : utiliser un joker avec confirmation ; si 0 → "Plus de joker aujourd'hui".
- Défis du jour : lance un défi.
- Niveau : onglet Parcours.
- Écran du jour, Écran moy./jour : onglet Progrès sur le temps d'écran.
- Pompes semaine, Série, Meilleure série : onglet Progrès sur la statistique correspondante.
Aucune règle de blocage ou de joker ne change : réutiliser les actions existantes.

### 3. Nouvelles tuiles (étape C)
- **Pompes semaine** : valeur "N / objectif hebdo", libellé "Pompes semaine". Couleur = bleu clair de l'anneau hebdo. Remplissage = N / objectif hebdo. Sceau quand l'objectif hebdo est atteint.
- **Série** : valeur "N j", libellé "Série", icône flamme. Couleur ambre/orange. Fond plein (pas de remplissage partiel). Sceau quand la série égale ou bat le record (et N > 0).
- **Meilleure série** : valeur "N j", libellé "Meilleure série", icône trophée. Couleur ambre plus sombre. Fond plein, pas de sceau. Valeur 0 → état "sans donnée" (gris).
Même anatomie que les autres tuiles (pilule, valeur en haut, libellé en dessous, polices UI-5e).

### 4. Écran d'édition (bouton crayon) — clone de "Edit focus"
- L'Accueil = liste de pages (max 4), types ANNEAU + 3 TUILES et GRILLE DE 6 (déjà fait en B).
- Catalogue : tuiles = Écran du jour, Appli bloquée, Jokers, Niveau, Écran moy./jour, Défis du jour, Pompes semaine, Série, Meilleure série ; anneaux = Pompes du jour, Pompes semaine. Un élément n'est placé qu'une fois.
- Barre du haut : flèche retour + "Modifier l'accueil".
- Aperçu de la page courante (rendu identique à l'Accueil), swipe entre pages, pagination, bouton rond bleu "−" en haut à droite de chaque élément pour le retirer.
- Section "Ajouter des tuiles" : "Petites" (grille 2 colonnes, toutes les tuiles avec leurs vraies données) et "Grandes" (les anneaux). Disponible = en couleur avec "+" bleu ; déjà placé = grisé sans bouton. "+" place dans le premier emplacement compatible libre de la page affichée ; sinon message court.
- Ajouter une page (choix du type), supprimer une page vide. Pas de glisser-déposer dans ce lot.
- Changements appliqués immédiatement. Sur l'Accueil, les "+" des emplacements vides ouvrent cet écran.
- Pas de sélecteur Standard/Expanded.

### 5. Détail d'un objectif — clone de l'écran Health
Tap sur une carte d'objectif → écran plein :
- Barre du haut avec retour ; carte de l'objectif avec sa progression.
- Texte de coaching : phrases préécrites choisies par règles selon les données (3 à 5 variantes par objectif), pas d'IA.
- "Défis suggérés" (style "Workout suggestions" : icône dans rond teal + titre + sous-titre) : "Défi rapide" 10 pompes ; "Séries" 3 × 10 (flux de séries avec repos, 20 min de récompense) ; pas de "Maximum en 1 minute" (reporté). Tap → lance le défi. Même comportement que le défi libre actuel.
- "Ta progression" : phrase préécrite selon l'avancement.
- Objectif atteint : sceau vert avec coche (réutiliser le sceau), sur la carte de l'Accueil et dans le détail.

### 6. Règles de travail
- Ne pas toucher à la détection ML Kit, à l'AccessibilityService ni aux règles de blocage.
- Après chaque réinstallation : s'arrêter et dire "réactive l'accessibilité". Pas d'appops, pas d'écriture des réglages d'accessibilité par adb.
- Build + tests à chaque étape, captures comparées aux références à la fin. Pas de commit.

### Remarque
Les « + » des emplacements vides de l'Accueil, déjà en place (B), ouvriront l'écran d'édition (E).

## Ajouts D / E

- Un anneau n'est placé qu'une fois sur tout l'Accueil (comme les tuiles) ; une nouvelle page est créée vide, sans anneau.
- Tap des tuiles : toutes ont une action ; `ProgressFocus` amène la carte voulue à l'écran de Progrès (Pompes jour/semaine, Écran, Série).
- Écran d'édition : `Screen.EDIT_HOME`, ouvert par le crayon et par les « + » des emplacements vides ; boutons « − »/« + » ronds bleu foncé (couleurs `PbColors.EditButton`) ; « Supprimer la page » seulement si la page est vide.

## UI-5g — boutons « − » / « + » (mesures sur health_edit_1/2, 919 px, tuile 421 px de large)

Les boutons ne dépendent pas de la hauteur de la tuile (170 px dans l'aperçu, 148 px dans le catalogue, même bouton) mais de sa largeur W : disque bleu 63–64 px = 0,152 W, contour sombre ≈ 4,5 px = 0,0105 W, centre à 25–26,5 px = 0,0606 W du bord haut et du bord droit de la colonne (anneau compris), donc débordement de ≈ 0,025 W. Signe : 32 px de long, 4 px d'épaisseur. Implémenté dans `EditControls.kt` ; l'aperçu a un pager élargi (`bleed`) pour que le débordement soit visible.

## Références

`docs/ref/health_edit_1..3.jpeg`, `health_goal_detail.jpeg`, `health_goals.jpeg`, `health_tile_normal.jpeg`, `health_tile_rewarded.jpeg`.
