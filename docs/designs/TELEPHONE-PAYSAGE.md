# TELEPHONE-PAYSAGE : une grille utilisable sur un téléphone couché

Retour de test relayé par Franck (2026-11-30) : « il faut que l'appli puisse être utilisée sur un téléphone : actuellement, en mode paysage, le champ avec les mots déjà choisis est trop gros, et les boutons tellement fins qu'on ne voit ni image ni texte ».

## Constat chiffré

Téléphone moyen couché (914 × 411 dp, barres du système masquées), accueil 6 × 8 :
- barre du haut 104 dp (phrase : carte de 78 dp, marges 6 et 20), barre des adultes 48 dp : il reste 259 dp à la grille ;
- marge de grille 2 × 8 dp, espacement 5 × 8 dp : cases de 34 × 105 dp, contenu de 22 dp de haut après la marge de 6 dp ;
- picto à 68 % et libellé à 32 % de la hauteur : 15 dp d'image, 7 dp de texte, rien de lisible.

## Contrat et fichiers touchés

**Fenêtre basse** : hauteur de fenêtre sous `COMPACT_WINDOW_HEIGHT` (480 dp, la borne « compacte » de Material). Décidé par la taille de la fenêtre, jamais par l'état : rien ne bouge sous le doigt, comme les bornes de largeur de `BoardTopBar`. Une tablette (plus de 480 dp dans les deux sens) ne change en rien : ses cases restent à leur place à l'écran.

En fenêtre basse :
- barre du haut de 64 dp au lieu de 104 (carte de la phrase de 48 dp, la cible minimale ; marges 4 et 12 au lieu de 6 et 20, le bas restant plus grand que le haut pour la même raison : un appui qui dépasse une case du haut tombe dans le vide, pas sur « Tout effacer ») ;
- l'espacement entre cases reste de 8 dp (`TARGET_SPACING` : un appui qui tremble ne doit pas toucher la voisine) ; seule la marge interne d'une case basse (moins de 56 dp de haut) passe de 6 à 3 dp.

Grille de l'exemple : 411 − 64 − 48 = 299 dp, moins 16 de marge et 5 × 8 d'espacement : cases de 40 × 105 dp, contenu de 34 dp de haut.

**Case large** (largeur au moins `WIDE_CELL_RATIO` fois la hauteur, 2 : les cases de l'accueil d'une tablette couchée sont à 1,5 et gardent leur dessin, celles d'un téléphone couché à 2,6) : picto à gauche, carré à la hauteur de la case, libellé à droite sur la largeur restante. Ainsi un picto de 34 dp et un libellé lisible au lieu de 15 et 7 dp. Décidé par la forme de la case (donc par la fenêtre et la grille), jamais par son contenu : toutes les cases d'une grille ont la même forme, la grille reste régulière. Vaut aussi pour la page des formes d'un verbe, et pour toute grille dont les cases sont aussi larges. L'impression garde son dessin (picto au-dessus).

**Fichiers.** `ui/board/BoardTopBar.kt` (hauteur selon la fenêtre), `ui/board/MessageBar.kt` et `ui/board/ChildButton.kt` (marges du haut et du bas), `ui/board/CommunicationGrid.kt` (forme large des cases, connue de la grille par ses contraintes : une mesure par grille, pas par case), `ui/board/VerbFormsGrid.kt` (même chose), `ui/board/CellFace.kt` (disposition large), `ui/board/BoardScreen.kt` si la mesure de la fenêtre y est faite une fois et transmise, tests de disposition (`BoardScreenLayoutTest`, instrumenté).

**Invariants.** 3 : aucune case ne change de place dans sa grille (ligne, colonne) ; à l'écran, rien ne bouge sur une tablette, et sur un téléphone couché la disposition change avec la fenêtre (elle change déjà à chaque rotation), jamais avec l'état. Les commentaires de `TOP_BAR_HEIGHT` et `ADULT_BAR_THICKNESS` (« la changer déplacerait toutes les cases à l'écran ») restent vrais pour la hauteur d'une fenêtre donnée.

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
- Instrumenté (`BoardScreenLayoutTest`) : à 914 × 411 dp, chaque case de l'accueil fait au moins 38 dp de haut et son picto au moins 30 dp ; la carte de la phrase fait au moins 48 dp ; à 1280 × 800 dp (tablette), la barre du haut garde 104 dp.
- Essai visuel sur l'émulateur couché, et sur le Pixel de Franck par `adb install -r` si branché.
