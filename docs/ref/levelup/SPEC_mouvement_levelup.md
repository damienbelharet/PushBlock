# Montée de niveau — spécification du mouvement (validée)

Source : maquette animée `maquette_levelup.dc.html` (même dossier). C'est un fichier
« Design Component » : il ne s'ouvre pas seul dans un navigateur, mais son code
(CSS + classe `Component`) contient toutes les valeurs exactes. **Le code de la maquette fait foi
sur ce texte quand ils diffèrent** (décision de Damien, 01/11/2026) ; ce texte a été corrigé en conséquence
(les corrections sont marquées « [corrigé] »).

Écran de référence : 448 dp de large, 997 dp de haut (Pixel 8 Pro). Tailles en dp, textes en sp.

## Jetons de mouvement (objet `PbMotion`, `ui/theme/PbMotion.kt`)

| Jeton | Courbe | Usage |
|---|---|---|
| `Pop` | cubic-bezier(0.3, 1.6, 0.5, 1) (dépassement) | rebonds du chiffre, pop du badge, pop de déverrouillage |
| `PopSoft` [corrigé] | cubic-bezier(0.3, 1.5, 0.5, 1) | titre (entrée et montée), entrée de la nouvelle forme d'un rang |
| `Glide` | cubic-bezier(0.2, 0.8, 0.2, 1) | déplacements (montée du titre) |
| `In` | ease-in CSS : cubic-bezier(0.42, 0, 1, 1) | sorties |
| `Out` | ease-out CSS : cubic-bezier(0, 0, 0.58, 1) | anneaux, envol du cadenas |
| `Linear` | linéaire | défilement continu |
| `Ease` [ajouté] | ease CSS : cubic-bezier(0.25, 0.1, 0.25, 1) | fondus et translations sans courbe nommée |
| `InOut` [ajouté] | ease-in-out CSS : cubic-bezier(0.42, 0, 0.58, 1) | tremblement du cadenas |

Durées nommées [corrigé : valeurs exactes du code, plus de plages] : Voile 220 · Fondu 200 · Pop du titre 420 · Pop du badge 480 ·
Pop de déverrouillage 520 · Rebond du chiffre 380 · Sortie 360 · Anneau d'entrée 900 · Anneau flash 700 · Couleur 300 · Halo 400 ·
Forme qui s'éclaircit 450 · Cadenas : tremblement 420, envol 420 · Texte de rang 420 · Bouton 300 · Cycle des chevrons 1 400.

## Chronologie (t en ms)

| t | Élément | Animation |
|---|---|---|
| 0 | Voile | fond rgba(8,8,9,0.82), opacité 0→1, 220 ms (Ease) |
| 60 | « LEVEL UP ! » | [corrigé] bord haut de la boîte à 44 % de la hauteur (et non centre), échelle 0,5→1 (PopSoft, 420 ms), opacité 0→1 (200 ms, Ease) |
| 800 | « LEVEL UP ! » | le bord haut passe à 150 dp du haut (Glide, 420 ms), échelle →0,92 (PopSoft, 420 ms) |
| 800 | Chevrons | deux bandes de 26 dp apparaissent (opacité 0→0,55, 300 ms), défilement continu : bande du haut (y 98 dp) vers la droite, bande du bas (y 226 dp) vers la gauche. [corrigé] Vitesse 448 dp par 1,4 s (320 dp/s) ; le motif (chevron 30 × 26 dp, écart 10 dp, pas 40 dp, 4 couleurs en alternance pour Gigachad : pas 160 dp) boucle SANS coupure (la maquette saute à chaque cycle car 448 n'est pas un multiple de 40 : écart assumé) |
| 800 | Badge | échelle 0→1 (Pop, 480 ms), opacité 0→1 (200 ms) + anneau d'entrée : échelle 0,8→1,7, opacité 0,9→0 (Out, 900 ms, trait 3 dp ; il suit l'échelle du badge qui grandit) |
| 1450 | Niveaux | un pas par niveau : chiffre remplacé + rebond 1→1,28→1 (Pop sur chaque segment, 380 ms, point haut à 40 %) + petite vibration ; 620 ms entre deux niveaux ; si plus de 3 niveaux : 70 ms entre deux niveaux sauf avant le dernier (le dernier pas garde ses 620 ms) |
| fin + 150 | Bouton « Continuer » | opacité 0→1 + translation 20→0 dp (300 ms, Ease) ; « fin » = instant du dernier pas + 620 ms |

## Changement de rang (dure 2 000 ms, inséré au pas du niveau qui change de rang)

Le groupe forme + chiffre + cadenas est un seul bloc : l'ancienne forme part avec son chiffre, la nouvelle arrive avec le cadenas.

| t relatif | Animation |
|---|---|
| 0 | ancienne forme (avec son chiffre) : échelle →0,3, rotation −30°, opacité →0 (In, 360 ms) |
| +380 | nouvelle forme : entrée échelle 0,3→1, opacité 0→1 (PopSoft, 480 ms) ; son remplissage s'atténue à 0,35 (450 ms) ; halo à alpha 0,08 (400 ms) ; chiffre masqué ; cadenas 54 dp au centre qui tremble 0→−12°→+12°→0 (420 ms en boucle, InOut) |
| +1150 | déverrouillage : cadenas s'envole (−30 dp, échelle 1,6, rotation 20°, opacité →0, 420 ms, Out) ; remplissage →1 (450 ms) + pop du bloc 1→1,16→1 (520 ms, point haut à 45 %) ; anneau flash 0,8→1,7 / 0,9→0 (Out, 700 ms) ; vibration plus forte ; « UP », chevrons, anneau, texte et bouton passent à la couleur du nouveau rang (300 ms) et le halo aussi (400 ms, retrouve alpha 0,28) ; le chiffre réapparaît avec son rebond 1→1,28→1 |
| +1650 | rareté + nom + phrase : opacité 0→1, translation 14→0 dp (420 ms, Ease) |

[corrigé] Les couleurs ne basculent qu'au déverrouillage : avant, les éléments d'accent gardent la couleur de l'ancien rang. Dans le navigateur
seul « UP » se fond réellement ; les autres éléments basculent d'un coup (limite CSS). PushBlock fond tous les éléments d'accent sur 300 ms
(halo 400 ms), comme la spec l'écrit.

Gros saut (plus de 3 niveaux) : seule l'entrée dans le rang FINAL a l'animation
complète ; les rangs intermédiaires changent instantanément (forme et couleur d'un coup, au pas du niveau).

Appui n'importe où pendant l'animation : saut direct à l'état final.
« Supprimer les animations » : affichage direct de l'état final, aucune animation.

## Mise en page de l'état final

- « LEVEL UP ! » : 46 sp, graisse 850, interlettrage 0,16 em, blanc ; « UP » dans la couleur du rang. Une seule ligne ; [ajouté, décision du 01/11] à grande police il rétrécit pour tenir dans la largeur moins 24 dp de chaque côté.
- Badge : forme du rang 200 dp, centrée, haut à 300 dp. Halo radial (diamètre ≈ 340 dp, alpha 0,28 au centre → 0 à 62 %).
- Chiffre : 66 sp (54 sp à 3 chiffres ou dans la couronne, placé plus bas dans la couronne), couleur #141617. [ajouté] À grande police : même règle que le badge de l'Accueil (plafond relatif à la forme, marge d'encre ≥ 6 %).
- Changement de rang seulement : sous le badge (haut à 560 dp), pile centrée, écart 12 dp :
  - puce de rareté : 15 sp gras, interlettrage 0,14 em, marges 16×8 dp, coins 12 dp, fond couleur du rang à alpha 0,14, texte couleur du rang ;
  - nom du rang : 40 sp, #E2E2E2 ;
  - phrase : 19 sp, couleur du rang, entre guillemets « ».
  - [ajouté] Peut passer sur plusieurs lignes ; le bouton ne la recouvre jamais : si la place manque, le bloc du badge remonte.
- Niveau simple : rien sous le badge.
- Bouton « Continuer » : hauteur 56 dp, pilule, marges latérales 24 dp, 40 dp du bas, texte 18 sp graisse 600 #131314 sur la couleur du rang.
- Gigachad : dégradé prisme #A8C7FA → #CDB4FF → #FFB2BC → #F6C944 sur « UP », la puce et le bouton ; chevrons alternant les 4 couleurs ; anneau, halo et cadenas en #CDB4FF.
