# TELEPHONE-PAYSAGE : une grille utilisable sur un téléphone couché

Retour de test relayé par Franck (2026-11-30) : « il faut que l'appli puisse être utilisée sur un téléphone : actuellement, en mode paysage, le champ avec les mots déjà choisis est trop gros, et les boutons tellement fins qu'on ne voit ni image ni texte ».

## Constat chiffré

Téléphone moyen couché (914 × 411 dp), accueil 7 × 8 :
- barre du haut 104 dp (phrase : carte de 78 dp, marges 6 et 20), barre des adultes 48 dp : il reste 259 dp à la grille ;
- marge de grille 2 × 8 dp, espacement 6 × 8 dp : cases de 28 × 105 dp, contenu de 16 dp de haut après la marge de 6 dp ;
- picto à 68 % et libellé à 32 % de la hauteur : 11 dp d'image, 5 dp de texte, rien de lisible.

Limite qu'aucune disposition ne lève : sept rangées de cibles de 48 dp et leurs espacements demandent 384 dp, plus que la hauteur d'un téléphone couché. L'accueil standard y reste petit : depuis le 2026-12-29, un nouvel utilisateur sur téléphone démarre avec les moyennes (5 × 6), et la taille « Grandes cases » (3 × 4) reste proposée pour des cases encore plus hautes.

## Contrat et fichiers touchés

**Fenêtre basse** : hauteur de fenêtre (`LocalWindowInfo`, pas `Configuration.screenHeightDp` dont le sens change avec la version d'Android) sous `COMPACT_WINDOW_HEIGHT` (480 dp, la borne « compacte » de Material). Décidé par la taille de la fenêtre, jamais par l'état : rien ne bouge sous le doigt, comme les bornes de largeur de `BoardTopBar`. Une tablette (plus de 480 dp dans les deux sens) ne change en rien : ses cases restent à leur place à l'écran.

En fenêtre basse :
- barre du haut de 64 dp au lieu de 104 (carte de la phrase de 48 dp, la cible minimale ; marges 4 et 12 au lieu de 6 et 20, le bas restant plus grand que le haut pour la même raison : un appui qui dépasse une case du haut tombe dans le vide, pas sur « Tout effacer ») ;
- l'espacement entre cases reste de 8 dp (`TARGET_SPACING` : un appui qui tremble ne doit pas toucher la voisine) ; seule la marge interne d'une case basse (moins de 56 dp de haut) passe de 6 à 3 dp. Depuis le 2026-12-29, une case étroite (moins de 56 dp de large : téléphone tenu droit) la prend aussi, et le plancher du libellé est en dp : il ne grossit plus avec la police système, qui coupait les mots.
- depuis le 2026-12-29, la barre d'état est masquée et sa place revient aux cases (épinglée, l'appli la montrait vide) : cases de l'accueil de 34 dp de haut au lieu de 30 à 411 dp, 26 au lieu de 23 à 360 dp. Elle revient par-dessus, sans bouger la grille ; en écran partagé, sa place reste réservée. Plus petit écran pris en compte : 360 dp.

Grille de l'exemple : 411 − 64 − 48 = 299 dp, moins 16 de marge et 6 × 8 d'espacement : cases de 34 × 105 dp, contenu de 28 dp de haut (barre d'état affichée, environ 24 dp de moins : cases de 30 dp, picto de 24 dp).

**Case large** (largeur au moins `WIDE_CELL_RATIO` fois la hauteur, 2 : les cases de l'accueil d'une tablette de 1280 × 800 dp couchée sont à 1,9 et gardent leur dessin, celles d'un téléphone couché à 3) : picto à gauche, carré à la hauteur de la case, libellé à droite sur la largeur restante (un dossier sans image y met son icône devant le libellé). Ainsi un picto de 28 dp et un libellé lisible au lieu de 11 et 5 dp. Une petite tablette couchée (environ 1000 × 600 dp) a des cases à 2,3 : elle prend aussi le dessin large, sans qu'aucune case ne change de place. La page des formes d'un verbe (7 rangées, 6 colonnes) a des cases larges même sur une tablette de 1280 × 800 dp (2,5) : le picto de l'infinitif y passe à gauche du mot, plus grand qu'au-dessus. Décidé par la forme de la case (donc par la fenêtre et la grille), jamais par son contenu : toutes les cases d'une grille ont la même forme, la grille reste régulière. Vaut aussi pour la page des formes d'un verbe, et pour toute grille dont les cases sont aussi larges. L'impression garde son dessin (picto au-dessus).

**Fichiers.** `ui/board/BoardTopBar.kt` (hauteur selon la fenêtre), `ui/board/MessageBar.kt` et `ui/board/ChildButton.kt` (marges du haut et du bas), `ui/board/CommunicationGrid.kt` (forme large des cases, connue de la grille par ses contraintes : une mesure par grille, pas par case), `ui/board/VerbFormsGrid.kt` (même chose), `ui/board/CellFace.kt` (disposition large), `ui/board/BoardScreen.kt` si la mesure de la fenêtre y est faite une fois et transmise, tests de disposition (`BoardScreenLayoutTest`, instrumenté).

**Invariants.** 3 : aucune case ne change de place dans sa grille (ligne, colonne) ; à l'écran, rien ne bouge sur une tablette, et sur un téléphone couché la disposition change avec la fenêtre (elle change déjà à chaque rotation), jamais avec l'état ; une petite tablette couchée change le dessin de ses cases, pas leur place. Le commentaire de `ADULT_BAR_THICKNESS` (« la changer déplacerait toutes les cases à l'écran ») reste vrai, et celui des métriques de la barre du haut (`ChildBarMetrics`) le dit pour une hauteur de fenêtre donnée.

## Envisagé et écarté

- Barre des adultes sur le côté en largeur : revient sur la décision du 2026-11-07 (« plus de rail en largeur »).
- Resserrer l'espacement entre cases : 4 dp de plus par case, mais au prix de la marge contre les appuis qui tremblent.
- Moins de lignes sur téléphone : déplacerait les cases (invariant 3).
- Masquer la phrase en fenêtre basse : la phrase est le seul moyen de dire (et la cible qui la dit).
- Bloquer le téléphone en portrait : contredit la décision « orientation libre » et n'aide pas une fenêtre partagée basse.

## Observabilité

Rien d'asynchrone ni de persistant : un rendu. Les tests de disposition vérifient les tailles aux bornes.

## Plan de test

- Pur (JVM) : la décision fenêtre basse (`isCompactHeight(heightDp)`) à la borne ; la forme large d'une case à la borne de `WIDE_CELL_RATIO`.
- Instrumenté (`BoardScreenLayoutTest`, fenêtre posée par `WindowSize` : `ForcedSize` ne change que la densité, pas la hauteur annoncée) : à 914 × 411 dp, la carte de la phrase fait au moins 48 dp, le picto d'une case de l'accueil au moins 75 % de sa hauteur et le libellé est à sa droite ; à 1280 × 800 dp (tablette), la carte garde 78 dp (barre de 104) et le picto reste au-dessus du libellé. Les tests des cases plates qui gardent le picto au-dessus (part du picto, libellé rapetissé, marque de dossier) passent sur cet accueil de tablette : les anciennes grilles 7 × 2 et 12 × 2 ont des cases larges. Barre basse : les trois alertes y restent, en icônes. Page des formes d'un verbe sur téléphone et tablette couchés (`VerbFormsScreenTest`).
- Essai visuel sur l'émulateur couché, et sur un téléphone de Franck par `adb install -r` si branché.
