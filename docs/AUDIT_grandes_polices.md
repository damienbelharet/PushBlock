# Audit « grandes polices » (×1,5 et ×2,0) — sans correction

Claude Code, nuit du 09 au 10/12/2026. Relevé seul : aucun écran modifié.

## Méthode
- Test `app/src/test/kotlin/com/pushblock/app/typographie/AuditGrandesPolicesTest.kt` (classes `AuditGrandesPolicesX15Test` et `…X20Test`) : 32 écrans × 2 échelles, `@Config(fontScale = 1.5f / 2.0f)`, 448 × 997 dp à 3 px/dp, animations coupées (état final). Échelle NON linéaire, comme le téléphone : 20 sp sont rendus à ×1,30 à « ×1,5 » et à ×1,70 à « ×2,0 » (ligne `#` de chaque relevé).
- Contrôle automatique de chaque texte (même règle que `TypographieCaptureTest`) : points de suspension, mot coupé, ligne plus large que sa boîte, lignes masquées, hors écran, chevauchement ; puis revue des 64 captures à l'œil pour ce que le contrôle ne voit pas (texte rogné par un conteneur, taille fixe).
- Captures et relevés : `docs/ref/grandes_polices/audit/<écran>_x1_5.png`, `…_x2_0.png`, `textes_<écran>_x….tsv`.
- Faux positifs écartés : « chevauche » d'un texte avec LUI-MÊME (même texte, même boîte : nœuds dupliqués des chiffres stables) sur `badges` et `badge_feuille`.

## Défauts, du plus grave au moins grave

| # | Gravité | Écran | Échelles | Défaut | Capture | Piste de correction |
|---|---|---|---|---|---|---|
| 1 | Critique | Feuille « Défi libre », plafond atteint | ×1,5, ×2,0 | La colonne « 10 pompes » est écrasée par « 0 min (plafond atteint) » : une lettre par ligne à ×2,0 (« 1 / 0 / p / o / m… »), mot coupé dès ×1,5 | `defi_libre_feuille_plafond_x2_0.png` | Même règle que « Où mettre ton temps ? » (5b bis) : quand les deux textes ne tiennent pas côte à côte, la valeur passe SOUS le libellé ; libellé en largeur intrinsèque (`IntrinsicSize`/`weight(fill = false)`), jamais compressé sous sa largeur d'un mot |
| 2 | Critique (règle « un bouton n'est jamais coupé ») | Modifier l'accueil | ×2,0 | Bouton « Supprimer la page » : « Suppri / mer la », « page » masqué | `personnalisation_accueil_x2_0.png` | Les deux boutons en colonne (pleine largeur) quand ils ne tiennent pas sur une ligne (`FlowRow` ou mesure), comme les autres paires de boutons |
| 3 | Élevée | Progrès (hub) | ×1,5, ×2,0 | Fin de phrase masquée : « Aujourd'hui · 1 h 02 min » sans « restantes », « encore 13 » sans « pompes », titre « Temps d'écran » sans « total » : le sens change | `progres_x2_0.png`, `progres_x1_5.png` | Lever le `maxLines` des sous-titres de carte (ou 3 lignes) et laisser la carte grandir ; titre sur 2 lignes ; le mini-graphique peut passer sous le texte à ×2,0 |
| 4 | Élevée | Réglages (et sous la boîte d'info) | ×2,0 | « Objectif hebdomad / aire » : mot coupé au milieu (colonne du libellé trop étroite à côté de « Auto · 350 » et des boutons − / +) | `reglages_x2_0.png`, `reglages_info_x2_0.png` | Libellé avec césure interdite (`Hyphens.None`, `LineBreak.Heading`) et largeur mini d'un mot ; à ×2,0, valeur et boutons sur une 2ᵉ ligne sous le libellé |
| 5 | Élevée | Détail Progrès, vue Année | ×1,5, ×2,0 | Titre de section « déc. 2025–nov. 2026 » chevauche « Moy. par jour » ; en tête, « déc. 2025–nov. » (« 2026 » masqué) à côté des flèches | `progres_detail_annee_x2_0.png`, `…_x1_5.png` | Ligne de section : « Moy. par jour » sous la période quand elles ne tiennent pas côte à côte ; en tête, période sur 2 lignes ou forme courte (« déc. 25 – nov. 26 ») |
| 6 | Moyenne (connu, 18/11) | Détail d'objectif « 7 jours sous tes limites » | ×2,0 | Lettres des jours du mini-graphique « L M M J V S D » qui se chevauchent (« M M ») et rognées en bas | `objectif_detail_x2_0.png` | Lettres plafonnées à l'échelle qui tient dans la largeur d'une barre (comme `NAV_LABEL_MAX_FONT_SCALE`), ou hauteur de la zone qui suit l'échelle |
| 7 | Moyenne | Écran de fin du défi libre | ×2,0 | « Niveau 10 · 20 / 250 XP » rogné au bord droit (« XP » coupé) ; non vu par le contrôle (rognage du conteneur) | `fin_defi_libre_x2_0.png` | Ligne sur 2 lignes (« Niveau 10 » puis « 20 / 250 XP ») quand elle dépasse, ou badge de niveau au-dessus du texte |
| 8 | Moyenne (connu) | Accueil, tuiles | ×1,5, ×2,0 | La valeur des tuiles (« 0 min », « 15 min », « 2 restants ») et leur légende restent à taille fixe en dp (≈ 23,9 dp à toute échelle) : elles ne suivent pas la police (règle « tout suit l'échelle ») ; même chose pour « Pompes / sur 50 » de l'anneau et la pastille « +20 » | `accueil_x2_0.png`, `personnalisation_accueil_x2_0.png` | Taille en sp avec plafond d'échelle (comme la barre du bas) et tuiles plus hautes à ×1,5+ (grille sur 1 colonne, ou anneau au-dessus des tuiles) ; à mesurer sur la référence avant de choisir |
| 9 | Faible | Accueil, « Temps restant » | ×2,0 | « Instagram Lite » en points de suspension (« Instagra… ») | `accueil_x2_0.png` | Accepté pour les noms d'applis (décision du 09/12, pastille) ; sinon nom sur sa propre ligne au-dessus de la valeur |
| 10 | Faible | Détail Progrès, vue Semaine | ×2,0 | Graduations « 3 h » (limite) et « 2 h » de l'axe très proches | `progres_detail_semaine_x2_0.png` | Masquer la graduation qui touche celle de la limite |

## Sans défaut vu (×1,5 et ×2,0)
Parcours, Badges, feuille de badge, Réglages > choix des applis, onboarding (6 écrans), blocage, défi sans caméra, repos entre séries, feuille « Défi libre » normale, « Où mettre ton temps ? », boîtes Joker et « Ajouter une page », cartes d'objectifs et alertes, LEVEL UP (niveau et rang), détails Jour / Semaine / Mois (hors n° 10).

## Limites
- JVM seule (Robolectric, police Google Sans Flex embarquée) : à confirmer sur le téléphone, qui est à ×1,3 et ne sera pas mis à ×1,5 / ×2,0 (interdit).
- Données de démonstration : un nom d'appli plus long ou de plus grandes valeurs peuvent faire apparaître d'autres coupures (ex. « 10 h 59 min » dans les cartes du hub).
- L'écran du défi avec caméra n'est pas capturable en JVM (CameraX).
