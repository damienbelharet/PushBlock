# Étude : changer d'onglet en glissant horizontalement (demande de Damien)

Claude Code, nuit du 09 au 10/12/2026. Étude seule, aucun code écrit.

## Aujourd'hui
`MainShell` affiche UN onglet à la fois dans un `AnimatedContent` (glissement de 1/6 de largeur + fondu, `tabTransition`, ressorts `PbMotion`). L'onglet quitté est **détruit** ; il est recomposé à son retour. Retour système hors Accueil = Accueil (`BackHandler`). Réglages intercepte le retour quand le brouillon est modifié (boîte « Réglages en brouillon »). Le retour prédictif est activé (`enableOnBackInvokedCallback="true"`).

## Comment faire
- **Option A — `HorizontalPager` à 4 pages** (recommandée si on le fait) : `rememberPagerState { 4 }` remplace l'`AnimatedContent` ; la barre du bas appelle `animateScrollToPage` ; `tab` devient `pagerState.settledPage` (ou `targetPage`) remonté à `MainActivity`. `beyondViewportPageCount = 0` (valeur par défaut) : seuls l'onglet affiché et, pendant le glissement, son voisin sont composés. Courbes : `flingBehavior` / `animateScrollToPage` avec un ressort `PbMotion` (nouveau jeton, par ex. `PbMotion.TabSwipe`).
- **Option B — geste maison** (`Modifier.draggable` sur la coque + `AnimatedContent` actuel déclenché au-delà d'un seuil) : garde la transition actuelle et la destruction de l'onglet quitté, mais le contenu ne suit pas le doigt (moins naturel) ; moins de risques sur les animations.

## Conflits de gestes
- **Carrousel de l'Accueil** (`HomeModules`, `HorizontalPager` imbriqué) : Compose donne le glissement au pager le plus profond ; arrivé au bout (dernière page du carrousel), le glissement passe au pager des onglets (défilement imbriqué). Effet : depuis la page 1 du carrousel, glisser vers la gauche fait défiler le carrousel, pas l'onglet. Comportement standard (Play Store), mais à tester au doigt. Idem pour l'aperçu d'`EditHomeScreen` (hors coque, non concerné) et les graphiques du détail Progrès (hors coque).
- **Geste retour** (bords gauche / droit, Android 10+) : le système le prend dans la zone de bord ; aucun conflit de code, mais un glissement commencé trop près du bord devient « retour » (donc Accueil). Rien à faire sinon le savoir.
- **Réglages en brouillon** : glisser hors des Réglages contournerait la boîte « Réglages en brouillon ». Il faut bloquer le glissement quand `dirty` (`userScrollEnabled = false`), ou ramener la page et ouvrir la boîte. **Décidé par Damien (10/12) : le glissement entre onglets est BLOQUÉ tant que le brouillon des Réglages est modifié.**

## Effets sur le mouvement (règles validées)
- **Cascade une fois par session** (`HomeSessionViewModel`, `Appearance.session`) : les mémoires sont dans le ViewModel, pas dans la composition : composer/détruire une page ne la rejoue pas. Mais avec le pager, le hub Progrès commence à se composer dès que le doigt l'entrouvre : sa cascade partirait pendant le glissement, à moitié hors écran. Il faut ne libérer l'apparition qu'à la page posée (`settledPage == page`), comme le carrousel suit déjà « la page la plus proche du centre » (`reportPage`).
- **Retenue sous LEVEL UP** (`rememberLevelUpHold`, `AppearanceGate`) : inchangée (vaut pour toute la coque) ; à vérifier qu'une page voisine composée pendant le voile reste retenue (test à ajouter).
- **Animations des écrans voisins** : compteurs, barres d'XP, pastille du supplément (`rememberBonusGrowth`, une fois par session) démarrent à la composition. Avec un voisin visible à moitié, elles joueraient « dans le vide ». Même remède : porte « page posée » transmise par un `CompositionLocal` (`LocalPageSettled`), lue par `ProvideAppearance`. `LocalMotionEnabled` faux : rien ne change (état final direct).
- **Transition actuelle** (`tabTransition`, `PbSizeTransform`) : supprimée avec l'option A ; les tests qui la mesurent sont à réécrire.

## Coût estimé (option A)
2 à 3 jours de travail agent : coque + état d'onglet (½ j), porte « page posée » et cascade (½ j), brouillon des Réglages (¼ j), tests JVM à horloge figée (glissement, carrousel imbriqué, cascade non rejouée, retenue, animations coupées, TalkBack : les onglets restent annoncés par la barre) (1 j), captures 4 échelles et téléphone ×1,3 avec vidéo (½ j).

## Risques
- Régressions de la cascade « une fois par session » et du supplément (règles validées, nombreuses captures de référence) : le plus gros risque.
- Glissements involontaires en faisant défiler verticalement une liste (Progrès, Réglages) : le pager ne prend que les gestes nettement horizontaux, mais à tester au doigt.
- Mémoire : deux écrans composés pendant le glissement (Progrès et Accueil sont les plus lourds) ; négligeable sur le Pixel 8 Pro.
- TalkBack : le pager ne doit pas devenir un élément « défilable » annoncé ; garder la barre du bas comme seul moyen accessible.

## Recommandation
Faisable, mais pas maintenant : à faire APRÈS la fin du chantier horloge + série et du chantier « grandes polices », comme chantier à part avec plan et arrêts. Option A (`HorizontalPager`) avec porte « page posée », glissement bloqué quand le brouillon des Réglages est modifié, et test au doigt du carrousel imbriqué dès la première phase (si le conflit gêne, repli sur l'option B).
