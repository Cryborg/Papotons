# Changer la taille d'un écran

Demande de Franck (2026-12-03) : « on doit pouvoir passer d'une taille de grille à une autre, à partir du moment où on n'a pas trop de boutons ». Tranché avec lui le même jour : une taille plus petite seulement si **toutes les cases y tiennent déjà à leur place** (aucune case ne bouge, invariant 3) ; **les dossiers propres à l'écran le suivent, un dossier partagé avec un autre écran garde ses dimensions** (« Un dossier garde donc sa taille »). Revient sur la décision du 2026-11-07 « une taille de cases = un jeu de grilles à part » (la taille ne se choisissait qu'à la création) et sur la phrase « le `core_board_id` donne la taille de ses dossiers » de la décision du 2026-11-30 « un écran créé vide ».

## Contrat

Dans la modale d'un écran existant, sous le nom : le choix de la taille (les trois cartes de la création), la taille actuelle cochée (aucune pour un écran de taille inconnue : enregistrer sans choix ne change pas la taille). Une taille où des cases ne tiendraient pas est grisée dès l'ouverture, avec, sous elle, la grille qui bloque : « Des cases de « Nourriture » sont hors de cette taille. Rapprochez-les du coin en haut à gauche, en mode Modifier. » Enregistrer écrit le nom et la taille **ensemble** (une transaction), puis ferme la modale.

La taille change :
- l'écran prend les dimensions de l'accueil de la nouvelle taille, et chacun de **ses dossiers propres** celles des dossiers de la nouvelle taille ; quand l'écran grandit, un dossier ne rétrécit jamais (il garde la plus grande des deux, dimension par dimension : revue du code, un dossier importé ou créé ailleurs pouvait sinon griser une taille plus grande). Dossier propre : atteint depuis cet écran par des dossiers seulement (la règle de `FolderChoices` : une case qui ouvre un autre écran ne mène pas à ses dossiers), et depuis aucun autre écran. Profondeur quelconque, cycles compris ;
- un dossier partagé garde ses dimensions (décision du 2026-11-30 « un dossier existant se partage entre écrans » : « le dossier garde ses dimensions partout ») ;
- aucune case ne change de place. Seules comptent les cases **visibles** aujourd'hui (dans les dimensions actuelles de leur grille) : une case déjà hors de sa grille (import ancien), que `layoutGrid` cache, ne bloque rien et reste en base, cachée ou révélée par un agrandissement. Une grille agrandie gagne des emplacements libres en bas et à droite ;
- tout ou rien : vérification puis écriture dans la même transaction ; un refus (course avec une autre écriture) lève `ScreenDoesNotFitException` (sous-classe de `SQLiteException`, comme ses voisines de `Screens.kt`, pour que `SettingsWork` l'attrape), affiché `DoesNotFit`.

**La taille se lit aux dimensions de la racine de l'écran** (`BoardSize.ofHome(rowCount, columnCount)`), plus à son `core_board_id`, qui garde son seul sens : la copie de quel vocabulaire (ce que la mise à niveau de MVP-12 vise). Objection d'`ECRAN-VIDE.md` (§ 2 : « 3 × 4 est ambigu, accueil des grandes cases et dossier des moyennes ») : `ofHome` ne s'applique qu'aux racines d'écran, jamais à un dossier. Seul cas limite : un écran d'avant les écrans dont la racine serait un dossier moyen (`legacyFirstScreenOf`, appareils de développement) se lirait « grandes cases » au lieu de « taille inconnue » : accepté.

**MVP-12** : un écran redimensionné reste mis à niveau. La mise à niveau pose un mot de sa version d'origine (`core_board_id`) seulement si sa place existe dans les dimensions actuelles de la grille et y est libre ; elle ne fait plus grandir un dossier dont l'adulte a changé la taille. `MVP-12.md` est corrigé dans le même commit.

## Fichiers

- `domain/BoardSize.kt` : `ofHome(rowCount, columnCount)` remplace `withHome(coreBoardId)` ; KDoc de la taille.
- `data/board/FolderChoices.kt` : `ownFoldersOf(screenId, boards, folderCells)` (dossiers atteints par des dossiers seulement, moins ceux qu'un autre écran atteint), tirée de la même règle que `folderChoices`, qui la partage ; `isOtherSize` par les dimensions des écrans.
- `data/board/BoardDao.kt` : `blockedScreenSizes(profileId, boardId)` (pour chaque taille : le nom de la première grille qui ne tiendrait pas) et `editScreen(profileId, boardId, name, size)` (transaction : renommer, revérifier, `UPDATE` par grille) ; requête des places de cases par utilisateur sans liste d'ids (`cellSlotsOfProfile` : API < 31, 999 paramètres), les cases cachées écartées en Kotlin (`blockingBoardOf`) ; `observeCoreBoardId` supprimée.
- `data/board/BoardRepository.kt` : `editScreen`, `blockedScreenSizes`, `observeScreensOfOwner` par les dimensions ; `observeCoreBoardId` supprimée.
- `ui/board/BoardViewModel.kt`, `ui/board/BoardUiState.kt` : `boardSize` lue sur l'écran de `rootId` parmi les `screens` déjà observés ; `rootCoreBoardId` et son flux supprimés.
- `ui/settings/ScreensViewModel.kt` : `onEdit(screenId, name, size)` remplace `onRename` ; options de taille chargées à l'ouverture de la modale ; `ScreenFailure.DoesNotFit` ; `NotRenamed` devient `NotChanged` (« L'écran n'a pas pu être modifié »).
- `ui/settings/ScreenDialog.kt`, `ui/settings/BoardSizeChoice.kt` (taille choisie nullable, carte grisée avec sa raison), `ui/settings/ScreensPage.kt`, `ui/board/BoardScreen.kt`, `ui/settings/SettingsDialog.kt` ; `res/values/strings_screens.xml`.
- Docs : `docs/TODO.md` § Décisions actées (2026-11-07 et 2026-11-30 « écran créé vide » révisées), `ECRAN-VIDE.md`, `MVP-12.md`, `DOSSIER-PARTAGE.md` (critère « autre taille »).
- Tests : `BoardScreensTest`, `FolderChoicesTest`, `BoardSizeTest`, `ScreensViewModelTest`, `BoardViewModelTest`, `BoardRepositoryTest`, `ProfileSwitchTest`, `DatabaseCorruptionTest` (sonde à changer), `FakeBoardDao`, `BoardScreenLayoutTest` et `SettingsDialogTest` (instrumentés). Fixtures d'écran mises aux dimensions d'un accueil, une fixture moyenne gardée (un repli standard passerait inaperçu dans un test standard).

Invariants : 3 (aucune case ne bouge), 4 (aucune case supprimée, aucune migration : les colonnes existent), 2 (rien de réseau).

## Envisagé et écarté

- Compter les cases et ranger celles qui dépassent : Franck a choisi « tout tient à sa place ».
- Les dossiers partagés suivent aussi : un agrandissement refusé à cause d'un dossier plein de l'autre écran, ou la grille d'un autre écran changée sans qu'on y touche. Écarté par Franck.
- Changer le `core_board_id` de la racine pour dire la taille : la mise à niveau viserait la copie d'un vocabulaire que l'écran ne porte pas.
- Une colonne `size` : une migration pour ce que les dimensions donnent.
- Refuser seulement à l'enregistrement : le refus arriverait modale fermée, sans dire quelle grille bloque.
- Borner les positions dans `insertWord`, `insertFolder`, `insertFolderLink` : utile maintenant que les dimensions changent (éditeur ouvert pendant un redimensionnement), mais hors de ce chantier ; noté au TODO (TODO-72).

## Observabilité

`editScreen` journalise « Screen N resized to SIZE with K boards » ; un refus journalise l'id de la grille qui bloque. Un autre échec : `NotChanged`, journalisé par `SettingsWork`.

## Retries et limites

Sans objet (base locale).

## Plan de test

1. `BoardScreensTest` (écran 3 × 4, dossier propre 2 × 3, sous-dossier, dossier partagé avec l'Accueil standard) :
   - vers 5 × 6 : racine 5 × 6, dossier et sous-dossier 3 × 4, partagé inchangé, cases aux mêmes places ;
   - une case racine en (3, 0) : 3 × 4 refusé ; en (0, 3) : permis (inversion lignes/colonnes) ;
   - une case du dossier propre en (2, 0) : refusé, et la racine garde ses dimensions (rougit si la racine est écrite avant la vérification des dossiers) ;
   - une case hors grille déjà en base : ne bloque pas, reste en base ;
   - une case de l'écran A qui ouvre la racine de l'écran B : B inchangé ;
   - un cycle entre dossiers, un dossier qui rouvre la racine : le calcul finit ;
   - nom et taille écrits ensemble ; écran d'un autre utilisateur : `ScreenNotFoundException`.
2. `blockedScreenSizes` : la grille bloquante nommée, aucune pour la taille actuelle.
3. `BoardSizeTest` : `ofHome(5, 6)` = MEDIUM, `ofHome(6, 5)` = null, dimensions d'accueil distinctes entre tailles.
4. `ScreensViewModelTest` : nom seul, taille seule, les deux, refus `DoesNotFit`.
5. `FolderChoicesTest` : `isOtherSize` suit les dimensions d'un écran agrandi ; `ownFoldersOf` exclut le partagé.
6. `BoardViewModelTest` : après agrandissement, un dossier neuf prend la taille de dossier de la nouvelle taille.
7. `SettingsDialogTest` (instrumenté) : la modale coche la taille de l'écran, grise celle qui ne tient pas avec sa raison, enregistrer appelle `onEdit` avec le nom et la taille ; écran de taille inconnue : aucune cochée.
