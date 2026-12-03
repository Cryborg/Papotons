# TODO-72 : une case jamais posée hors de sa grille

## Contrat et fichiers touchés

Garde en profondeur : un éditeur ouvert sur un « + » d'une grille qui rétrécit ensuite (Réglages > Écrans) enregistrerait une case hors de la grille, cachée. Aucun parcours d'interface n'ouvre aujourd'hui les Réglages pendant que l'éditeur (une modale) est affiché ; la garde coûte une lecture dans une transaction qui écrit déjà. L'enregistrement est refusé, rien n'est écrit, l'éditeur reste ouvert avec le message de conflit existant (« Cette place vient d'être prise, ou la case n'existe plus. Fermez et réessayez. »).

L'entrée proposait une `IllegalArgumentException` « déjà rendue en message » : faux, `CellEditing.writeFromEditor` (l.415-437) ne la rattrape pas, l'appli planterait. On imite `moveCell` (`BoardDao.kt:496`, déjà borné), qui refuse une arrivée hors de la grille par une `SQLiteException` rendue en conflit. Les copies du vocabulaire et la restauration passent par `insertAll`, pas par ces insertions ; `updateCellContentAndFolderName` ne touche pas la position.

- `data/board/BoardDao.kt` : `SlotGoneException(boardId, row, column) : SQLiteException`, à côté de `CellChangedException` ; une fonction privée `requireSlotInside(cell): BoardEntity` qui lit la grille de la case (`BoardNotFoundException` si elle a disparu) et refuse une position hors de `0 until rowCount` / `0 until columnCount`. Appelée en tête d'`insertWord`, d'`insertFolder` et d'`insertFolderLink`, dans leurs transactions, avant toute écriture (aucune grille orpheline, aucun dossier renommé) ; les deux dernières y prennent le `profileId` au lieu d'un second `profileOf`. KDoc d'`insertCell` : sans borne non plus.
- `ui/board/CellEditing.kt` : `SlotGoneException` et `BoardNotFoundException` rendues en `EditFailure.SlotTakenOrCellGone`, avant la branche `SQLiteException` (qui dirait « stockage »). `BoardNotFoundException` n'est levée que par ces insertions : une grille disparue donne le même message pour un mot, un dossier ou un lien (aujourd'hui « stockage » pour les deux derniers).
- `data/board/BoardRepository.kt` : KDoc d'`addWord`, `addFolder`, `addFolderLink` (échecs).
- Tests : `BoardEditingTest`, `BoardViewModelTest` ; `SharedFolderTest.assertRefused` pose en (2, 3) au lieu de (3, 3), hors de l'IME 3 × 4 ; KDoc de `FakeBoardDao` (transactions héritées : `insertWord` en plus).

Invariants : 3 (aucune case ne bouge : on refuse, on ne déplace pas) ; 4 (rien n'est perdu : rien n'est écrit, le contenu reste dans l'éditeur ouvert). Concurrence : `editScreen` et les insertions sont des transactions Room, sérialisées ; la grille est relue dans la transaction de l'insertion.

## Envisagé et écarté

- Borner dans `BoardRepository` : le DAO porte déjà les règles d'écriture (plafonds, boucles), et la grille doit se relire dans la transaction.
- Réutiliser `CellChangedException` : elle nomme une case existante qui a changé, il n'y en a pas ici.
- Fermer l'éditeur ou le réouvrir ailleurs : hors périmètre, le message dit déjà de fermer.
- Recontrôler la liste des dossiers proposés après un changement de taille : même famille, hors périmètre.

## Observabilité

Le refus passe par `reportEditFailure` : `Log.e` « Edit on board N failed (SlotTakenOrCellGone) » avec l'exception, dont le message donne la grille et la position (aucun mot de l'utilisateur). L'adulte voit le message de conflit.

## Retries et limites

Sans objet (aucun réseau).

## Plan de test

`BoardEditingTest` (corps du DAO hérités par `FakeBoardDao`, qui n'annule rien et ne borne pas `insertCell`), accueil 2 × 3 :
- `addWord` en (2, 0), (0, 3) et (-1, 0) : `SlotGoneException`, cases inchangées. Chaque borne séparément : une inversion ligne/colonne laisserait passer (2, 0) (2 < 3), un oubli du `>= 0` laisserait passer (-1, 0). Rougit sans l'appel dans `insertWord`.
- `addWord` sur une grille disparue : `BoardNotFoundException`, cases inchangées (le faux DAO n'imite pas la clé étrangère des cases : seule la garde le refuse).
- `addFolder` en (2, 0) : refusé, aucune grille ni case créée. Rougit sans l'appel dans `insertFolder`.
- `addFolderLink` en (0, 3) : refusé, aucune case, dossier pas renommé. Rougit sans l'appel dans `insertFolderLink`.

`BoardViewModelTest` : éditeur ouvert sur un « + » de la dernière ligne, grille rétrécie dans le faux DAO, « Enregistrer » : `EditFailure.SlotTakenOrCellGone`, éditeur ouvert, rien écrit. Rougit sans la garde (l'éditeur se ferme) et sans la branche de `CellEditing` (`Storage`).

Les insertions des tests existants visent des emplacements dans leur grille (relu par la revue du plan), sauf `SharedFolderTest.assertRefused`, corrigé.

## Revue du plan

Agent `plan-reviewer`, une passe : inventaire des appelants complété (`SharedFolderTest`), grille disparue rendue uniforme, test de la grille disparue et de la borne basse ajoutés, KDoc voisines.
