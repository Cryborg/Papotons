# Dossier partagé entre écrans

Demande de Franck (2026-11-30) : mettre sur l'écran « IME » le dossier « Nourriture » de l'« Accueil », où il a ajouté une carte. Entre une copie et le même dossier, il choisit **le même dossier partout** : une carte ajoutée dans le dossier apparaît sur tous les écrans qui le montrent. Cela révise, pour les dossiers choisis par l'adulte, la décision du 2026-11-07 (« copie à part, rien de partagé entre écrans ») ; la copie du vocabulaire de base à la création d'un écran ne change pas.

## Contrat et fichiers touchés

### Ce que voit l'adulte

En édition, sur un emplacement libre (« + »), l'éditeur de case, genre « Dossier » choisi : une section « Quel dossier ? » propose, en puces sur une seule rangée qui passe à la ligne, « Un nouveau dossier » (présélectionné, comme aujourd'hui) puis les dossiers proposables, un par puce : « Nourriture (Accueil) », « Nourriture (IME) », « Fruits (Accueil) » (nom du dossier, puis les écrans d'où on l'atteint, séparés comme les prénoms). Choisir un dossier remplit le libellé avec son nom, et le picto et la catégorie avec ceux d'une case qui l'ouvre déjà, de préférence une case qui a un picto (pas sa photo : une photo appartient à une seule case, voir « Envisagé et écarté »). Ce préremplissage se fait dans le geste (le `onClick` de la puce), jamais dans un effet : le brouillon de l'éditeur survit à la rotation (`rememberSaveable` sous `openingId`) et un effet le réécraserait. Le même geste appelle `CellEditing.onFolderChosen(choice)`, qui pose `chosenFolder` et oublie le picto ou la photo choisis jusque-là (`chosenPictogram`, `chosenPhoto`, photo importée non enregistrée rendue par `discardUnsavedPhoto`), pour que leurs `LaunchedEffect` ne réappliquent pas un ancien choix par-dessus. L'adulte peut encore changer le picto, la photo ou la catégorie. Sous la liste, une ligne : « Le même dossier « %1$s », pas une copie : son nom et ce qu'il contient changent partout où il est. » Le libellé reste modifiable ; l'enregistrer renomme le dossier partout (§ Renommage). Deux dossiers de même nom donnent deux puces de même texte, distinguées par leurs écrans ; si les écrans sont les mêmes, l'adulte les distingue au picto repris (accepté : rare, et sans perte).

« Enregistrer » pose une case qui vise la grille du dossier choisi (`linkedBoardId`), sans créer de grille : même contenu, mêmes positions, partout.

Section absente si aucun dossier n'est proposable (ou si leur lecture a échoué, `Log.e`) : l'éditeur est alors celui d'aujourd'hui. La liste est lue à l'ouverture de l'éditeur d'un emplacement libre, en asynchrone ; son résultat ne s'applique que si l'éditeur ouvert est encore le même (`openingId` inchangé), comme les autres résultats tardifs de l'éditeur. Elle peut être périmée au moment d'enregistrer : `insertFolderLink` revérifie tout.

### Quels dossiers sont proposés (fonction pure `folderChoices`)

Parmi les grilles de l'utilisateur à qui appartient la grille affichée (celle qui reçoit la case, « la cible ») :

1. **Une grille de dossier seulement** : `screen_position IS NULL`. Un écran n'est jamais proposé (l'appli ne crée jamais de dossier qui vise un écran, MVP-11 ; `deleteScreen` refuserait ensuite de le supprimer).
2. **Atteinte depuis un écran** de l'utilisateur, en suivant les dossiers : c'est par ces écrans qu'on la nomme. Une grille que rien n'atteint (accueils cachés des autres tailles d'une base d'avant les écrans, MVP-11) n'est pas proposée.
3. **Pas de cycle** : la cible n'est pas atteignable depuis le dossier candidat, lui compris. Cela écarte le dossier affiché lui-même, chacun de ses ancêtres (quel que soit le chemin, puisque la cible est dans leur sous-arbre), et tout dossier qui contient l'un d'eux. Un cycle ferait boucler la navigation de l'enfant et empêcherait la suppression de libérer ses grilles (`deleteOrphanSubtree` ne supprime qu'une grille que plus rien ne vise : dans un cycle, chacune garde l'autre). L'appli ne peut pas en créer, mais une sauvegarde fabriquée à la main pourrait en contenir : les parcours (ici, dans `insertFolderLink`, et `deleteOrphanSubtree` qui tient un ensemble des grilles vues) se terminent quand même.
Toutes les tailles sont proposées ; une autre taille est marquée, voir § Taille.

Ordre : les écrans dans l'ordre des onglets, puis les dossiers dans l'ordre où on les atteint (parcours en largeur, cases par ligne puis colonne). Un dossier atteint depuis deux écrans (déjà partagé) n'apparaît qu'une fois, avec les deux noms d'écrans.

Un dossier déjà ouvert depuis la grille affichée n'est pas proposé (et `insertFolderLink` le refuse) : en édition, `main` retrouve la case d'un dossier par sa grille parente (`BoardViewModel.openFolderCellEditor`, diff non commité de `main` : `cells.firstOrNull { it.linkedBoardId == folderId }`) ; deux cases vers le même dossier dans une grille rendraient ce choix arbitraire, sans rien apporter à l'enfant.

### Taille

Un dossier a la taille de son jeu (`BoardSize`, `docs/designs/MVP-8.md`). La grille affichée prend toute la place qu'on lui donne, quelles que soient ses dimensions (`CommunicationGrid`) : un dossier standard ouvert depuis un écran en grandes cases montrerait de petites cases à un enfant qui a besoin de grandes. **Tranché par Franck le 2026-11-30 : tous les dossiers sont proposés, et ceux d'une autre taille portent leurs dimensions** (« Nourriture (Accueil, 4 × 6) »), à l'adulte de juger. Confirmé le même jour : « La taille n'est que de l'affichage, ça ne doit pas cloisonner les catégories ». Aucun filtre par taille ; la mention des dimensions informe, elle n'écarte rien. « Autre taille » : la taille de l'écran affiché (`BoardSize.ofHome` des dimensions de sa racine `?: STANDARD`, lue au `core_board_id` avant le 2026-12-03, la règle de `BoardViewModel.onEditorSave`) n'est la taille d'aucun des écrans d'où l'on atteint le dossier. Le critère compare des tailles d'écran, pas des dimensions de grille : MVP-12 fait passer les dossiers de base à 7 × 8 (`docs/designs/MVP-12.md`), et un critère par dimensions marquerait alors tous les dossiers de base d'un écran standard. La puce marquée montre les dimensions du dossier (« Nourriture (Accueil, 4 × 6) »), ce que l'enfant verra. Le dossier garde ses dimensions partout (aucune case ne bouge, invariant 3). Conséquence connue : un sous-dossier créé dans un dossier partagé prend la taille de l'écran par lequel l'adulte est entré (règle existante d'`onEditorSave`), il pourra donc différer de ses voisins vus depuis l'autre écran : l'adulte le voit à l'écran et peut le recréer depuis l'autre écran s'il le veut.

### Écriture (`BoardDao.insertFolderLink`, une transaction)

`insertFolderLink(cell: CellEntity)` où `cell.linkedBoardId` est le dossier choisi. Refusé, rien d'écrit :
- au-delà de `MAX_CELLS` (`TooManyCellsException`, comme `insertWord`) ;
- dossier absent, d'un autre utilisateur que la grille qui porte la case, ou écran (`FolderNotLinkableException`, nouvelle, sous-classe de `SQLiteException` comme les autres refus du DAO) ;
- cycle : la grille qui porte la case est atteignable depuis le dossier (`FolderNotLinkableException`). Même parcours que la fonction pure, relu dans la transaction : la liste de l'éditeur peut être périmée.

Puis la case est insérée (index unique de l'emplacement : un « + » périmé échoue comme aujourd'hui, `SQLiteConstraintException`), et `renameFolder(dossier, libellé)` est toujours appelé (sans effet si le nom ne change pas) : la règle du renommage ci-dessous tient même si une case qui l'ouvre portait un libellé décalé. Refus et index unique : traduits par `CellEditing` en `EditFailure.SlotTakenOrCellGone` (« la grille a changé »), `FolderNotLinkableException` attrapée avant `SQLiteException` (sinon elle passerait pour une panne de stockage). `BoardRepository.addFolderLink(boardId, row, column, content, folderBoardId)` dans `write {}`.

### Renommage : un nom par dossier

Aujourd'hui, renommer une case-dossier renomme sa grille (`updateCellContentAndFolderName` → `renameBoard`). Avec deux cases vers la même grille, renommer l'une laisserait l'autre sous l'ancien nom, et la grille (titre lu par TalkBack) sous le nouveau. Règle retenue : **le nom d'un dossier est le même sur toutes les cases qui l'ouvrent**. Renommer une case-dossier renomme la grille et le libellé de toutes les cases qui la visent, dans la même transaction (`renameFolder(boardId, name)` : `renameBoard` + `UPDATE cells SET label = :name WHERE linked_board_id = :boardId`). Une nouvelle case vers un dossier existant dont le libellé diffère du nom du dossier le renomme de même. Le picto, la photo et la catégorie restent propres à chaque case.

Dans l'éditeur d'une case-dossier partagée (visée par au moins deux cases), la même ligne qu'à la création, au-dessus des boutons : « Ce dossier est aussi ailleurs : son nom et ce qu'il contient changent partout. »

### Suppression

- **Une case-dossier** (`deleteCellAndOrphanBoards`, inchangé) : la case part, puis `deleteOrphanSubtree` ne supprime que les grilles du sous-arbre **que plus rien ne vise** (`countLinksTo(it) == 0` dans `deleteOrphanSubtree`). Le dossier partagé, encore visé par l'autre case, reste, avec tout son sous-arbre (ses grilles restent visées par ses propres cases) et leurs photos (seules les photos des grilles supprimées sont rendues). Vérifié dans le code, à couvrir par un test.
- **Le message de confirmation** : pour une case-dossier partagée, « Supprimer le dossier « %1$s » d'ici ? Il reste ailleurs, avec tout ce qu'il contient. » au lieu de « Le dossier et tout ce qu'il contient seront supprimés. » L'état de l'éditeur porte `isSharedFolder` (lu à l'ouverture de l'éditeur d'une case-dossier : `countLinksTo(linkedBoardId) > 1`). Lecture asynchrone, appliquée seulement si l'éditeur ouvert est encore le même (`openingId`) et n'écrit pas (la fin d'une écriture compare l'éditeur à celui qu'elle a posé : changé entre-temps, il resterait figé) : la confirmation est une seconde étape, la lecture est faite bien avant ; une lecture ratée laisse `false` (message de suppression complète, le plus prudent) et `Log.e`. Ligne et message tiennent dans des paramètres booléens du dialogue (`isSharedFolder`), hors du `FlowRow` des boutons, pour garder le diff de `CellEditorDialog` serré.
- **Un écran** (`ScreensViewModel.onDelete` → `deleteScreen` → `deleteOrphanSubtree(écran)`) : même boucle, donc un dossier qu'un autre écran montre encore reste, et ses photos ne sont ni rendues ni effacées (TODO-49 ne change pas : il porte sur la phrase en cours, pas sur le partage). Le texte de confirmation (« L'écran et ses dossiers seront supprimés pour de bon, photos comprises. ») devient « L'écran et ses dossiers seront supprimés pour de bon, photos comprises (un dossier qu'un autre écran montre aussi reste). Pensez à faire une sauvegarde avant. »
- **Un utilisateur** (`deleteProfile`) : toutes ses cases puis toutes ses grilles ; un dossier ne relie jamais deux utilisateurs (vérifié par `insertFolderLink`), rien ne change.
- **Ménage des images orphelines** (`sweepOrphanImages`) : lit les pictos et photos visés par toutes les cases de la base (`referencedImages`), pas par grille : le partage ne change rien.
- **Grilles perdues** (`raiseLostBoardsIfNeeded`, base vide ou remplacée) : compte les grilles, rien ne dépend des liens.

### Sauvegarde `.obz` et récupération

- **Export** (`backupEntries`) : une entrée par grille de la base (`for (board in content.boards)`), chaque case-dossier écrit `load_board` avec l'id de sa grille. Une grille visée deux fois s'exporte une fois, visée par deux boutons. `validate` n'exige rien sur le nombre de cases qui visent une grille (seulement qu'elle existe et soit du même utilisateur). Rien à changer, à couvrir par un test d'aller-retour.
- **Restauration** (`readBoard`, `backupContent`, `replaceAll`) : les cases reviennent avec leur `linkedBoardId`, donc partagées. Formats 1 et 2 (`legacyCoreBoardId`, `withFirstScreens`) : lisent l'ensemble des grilles visées, sans compter ; inchangés.
- **Copie abîmée** (`CorruptedCopyRecovery.recoverCells`) : chaque case garde son `linked_board_id` si la grille relue est du même utilisateur, sans unicité. Inchangé, à couvrir par un test.

### Schéma

Rien à migrer. `cells.linked_board_id` porte un index **non unique** (`CellEntity.kt` : `Index(value = ["linked_board_id"])`), et sa clé étrangère `RESTRICT` se vérifie ligne par ligne : deux cases peuvent viser la même grille, et la grille ne se supprime qu'une fois la dernière partie. Aucun code n'attend une seule case par grille (recherche de `linkedBoardId ==` et `linked_board_id =` : seulement `countLinksTo`, qui compte, et des tests). Pas de version Room, pas de schéma exporté (évite aussi la collision de la version 6 entre les branches APPLIS et voix).

### MVP-12 (mise à niveau du vocabulaire, à venir)

Le calcul de MVP-12 parcourt les grilles de chaque écran et pose les mots nouveaux d'une grille dont la version est en retard, une transaction par écran. Un dossier de base partagé est dans le sous-arbre de deux écrans : la version d'une grille se relit dans la transaction de chaque écran, donc le premier écran qui la met à niveau la fait passer à la version courante et le second la voit à jour ; un mot n'est jamais posé deux fois (l'index unique de l'emplacement le refuserait d'ailleurs, en annulant tout l'écran). Ajouté comme contrainte dans `docs/designs/MVP-12.md` § Le calcul, avec un test à écrire là-bas.

### Invariants

1. Rien de réseau.
2. Inchangé : un picto proposé à la création vient d'une case qui l'a déjà sur l'appareil.
3. La case est posée sur l'emplacement libre que l'adulte a touché ; rien d'autre ne bouge. Le dossier partagé a les mêmes positions partout, ce qui sert la planification motrice. Corollaire assumé : un geste de l'adulte dans un dossier partagé (ajouter, déplacer, retirer une case) vaut sur tous les écrans qui le montrent ; c'est ce que Franck demande, et l'éditeur le dit (lignes de partage ci-dessus).
4. Pas de migration ; aucune suppression nouvelle : une grille partagée ne part que quand la dernière case qui l'ouvre part ; l'export et la restauration gardent le partage ; les plafonds de la sauvegarde tiennent (une case de plus, aucune grille).
5. Inchangé.

### Fichiers

- `data/board/BoardDao.kt` : `insertFolderLink`, `FolderNotLinkableException`, `renameFolder` (et son appel dans `updateCellContentAndFolderName`), `folderChoices(boardId, size)` (lecture en transaction des grilles et des cases-dossiers de l'utilisateur), requêtes `boardsOfProfile`, `folderCellsOfProfile`, `renameFolderCells`.
- nouveau `domain/FolderChoice.kt` : `FolderChoice` ; nouveau `data/board/FolderChoices.kt` : `folderChoices` et `wouldLoop`, fonctions pures.
- `data/board/BoardRepository.kt` : `addFolderLink`, `folderChoices`, `isSharedFolder`.
- `ui/board/CellEditorState.kt` : `folderChoices`, `chosenFolder`, `isSharedFolder`.
- `ui/board/CellEditing.kt` : chargement à l'ouverture, `onFolderChosen`, écriture du lien, refus traduit en `EditFailure.SlotTakenOrCellGone`.
- `ui/board/BoardViewModel.kt` : la taille passée à `CellEditing`, `onFolderChosen` relayé (diff de quelques lignes).
- `ui/board/BoardScreen.kt` : le rappel passé à l'éditeur (une ligne, loin de la ligne d'« Ouvrir le dossier » que `main` retire).
- nouveau `ui/edit/FolderChoiceSection.kt` : la section « Quel dossier ? » et le libellé des puces.
- `ui/edit/CellEditorDialog.kt` : appel de la section, ligne de partage hors du `FlowRow` des boutons, un booléen de plus pour `DeleteConfirmDialog` (diff serré : la session APPLIS ajoute un genre dans la section « Type de case », `main` retire « Ouvrir le dossier »).
- `res/values/strings_edit.xml`, `res/values/strings_screens.xml`.
- `docs/TODO.md` (décision révisée), `docs/designs/MVP-11.md`, `docs/designs/MVP-12.md`.
- Tests : `FakeBoardDao` (nouvelles requêtes, lecture retenue), nouveaux `FolderChoicesTest` et `SharedFolderTest` (dépôt : lien, refus, renommage, suppressions d'une case et d'un écran), `BackupArchiveTest`, `CorruptedCopyRecoveryTest`, `BoardViewModelTest` (ou le test de l'édition existant), `androidTest/BoardDaoTest`.

## Envisagé et écarté

- **Copie du dossier** (l'autre option offerte à Franck) : écartée par lui, il veut une carte ajoutée visible partout.
- **Partager la photo** de la case source : une photo appartient à une seule case (`deleteCell` et le changement de photo effacent le fichier) ; deux cases sur un même fichier, et la suppression de l'une effacerait l'image de l'autre. Copier le fichier : du code pour un confort. La nouvelle case reprend le picto, pas la photo.
- **Synchroniser aussi picto, photo et catégorie** de toutes les cases d'un dossier : la photo ne se peut pas (ci-dessus), et une règle « tout sauf la photo » serait plus dure à comprendre que « le nom est commun, l'image est à chaque case ».
- **Laisser chaque case garder son nom** (renommer ne touche que la case et la grille) : deux noms pour un même dossier, et un titre lu par TalkBack qui ne correspond plus à la case touchée.
- **Interdire de supprimer une case-dossier partagée**, ou supprimer le dossier partout : la case seule part, le dossier reste là où il est encore, comme le fait déjà `deleteOrphanSubtree`.
- **Proposer aussi les écrans**, ou les dossiers d'un autre utilisateur : un dossier vers un écran bloque sa suppression (`ScreenStillLinkedException`), un dossier vers un autre utilisateur bloque la sienne et la sauvegarde le refuse.
- **Ne proposer que les dossiers de même taille** : écarté par Franck (2026-11-30), l'adulte juge ; le marquage des dimensions l'avertit.
- **Marquer « partagé » sur la grille** (pastille sur la case en édition) : la ligne de l'éditeur suffit pour un premier temps ; reporté si le test fermé montre des surprises.
- **Bandeau « Aussi sur : IME » dans le bandeau d'édition d'un dossier partagé** : l'endroit juste pour prévenir avant un geste dans le dossier, mais `EditBanner` est en pleine refonte sur `main` (diff non commité : nom du dossier, « Modifier le dossier ») ; reporté après l'intégration de ce travail, en suite.
- **Une colonne ou une table de partage** : la relation existe déjà (`linked_board_id`), compter les cases qui visent une grille suffit.
- **Transformer une case-dossier existante en lien vers un autre dossier** : non demandé ; une case existante garde son genre et sa cible (reporté).
- **Une liste dédiée (page de choix)** au lieu de puces : avec quelques dizaines de dossiers au plus, des puces défilent dans l'éditeur déjà défilant et se lisent avec TalkBack ; une page en plus si la liste grandit (MVP-12, une vingtaine de dossiers de thèmes par écran).

## Observabilité

- Liste des dossiers illisible (base fermée, `SQLiteException`) : `Log.e(TAG, "Folders of board <id> could not be read")` (le même pour la lecture du partage, message de suppression prudent), section absente, l'adulte peut toujours créer un nouveau dossier. Pas de libellé ni de nom au journal (mots de l'utilisateur).
- Lien refusé (`FolderNotLinkableException`, raison et ids dans le message : dossier absent, autre utilisateur, écran, cycle) : le `Log.e` existant de `reportEditFailure` avec la cause, message « Cette place vient d'être prise, ou la case n'existe plus. Fermez et réessayez. » à l'écran ; seule une liste périmée y mène.
- Plafond de cases : message d'échec d'écriture existant.
- Lien posé : `Log.i(TAG, "Folder <id> linked from board <id>")` dans `BoardRepository`, comme les déplacements.
- Partage illisible à l'ouverture d'un dossier : `Log.e`, message de suppression complète (le plus prudent).

## Retries et limites

Sans objet : rien de réseau. Une écriture refusée se retente par « Enregistrer » ; elle est idempotente côté base (transaction, rien d'écrit à moitié).

## Plan de test

JVM, `FolderChoicesTest` (fonction pure, données à deux écrans asymétriques : l'Accueil avec trois dossiers dont un imbriqué, l'IME avec un seul) :
- propose les dossiers des autres écrans et ceux de l'écran affiché, avec leurs écrans ; un dossier atteint depuis deux écrans une seule fois, avec les deux noms (attrape un doublon ou un nom d'écran perdu) ;
- n'offre ni le dossier affiché, ni un de ses ancêtres, ni un dossier qui contient un ancêtre (attrape un cycle : le test casse si on retire la condition) ;
- n'offre ni un écran, ni une grille qu'aucun écran n'atteint, ni une grille d'un autre utilisateur ;
- marque un dossier qu'aucun écran de la taille affichée n'atteint, et seulement celui-là ; un dossier partagé entre une taille standard et une autre n'est marqué ni d'un côté ni de l'autre ; un écran sans taille reconnue compte comme standard ;
- reprend le picto et la catégorie d'une case qui l'ouvre, de préférence une case qui a un picto ;
- se termine sur une base où un cycle existe déjà (restauré d'une ancienne sauvegarde) et n'offre aucun dossier du cycle qui mène à la cible ;
- ordre : écrans dans l'ordre des onglets, puis parcours en largeur.

JVM, `SharedFolderTest` (`FakeBoardDao`) :
- un lien ajoute une case qui vise la même grille, aucune grille de plus ;
- refusé, rien d'écrit, une garde par test : dossier absent, écran, autre utilisateur, déjà ouvert depuis cette grille, cycle (dossier affiché, ancêtre), base pleine de cases (`MAX_CELLS` refusé, `MAX_CELLS - 1` accepté) ;
- aucune case existante ne change de place après un lien puis un renommage (invariant 3) ;
- deux dossiers nommés « Nourriture » : en renommer un ne renomme pas les cases de l'autre (le renommage passe par l'id) ;
- `isSharedFolder` : faux pour un dossier visé une fois, vrai pour deux ;
- un libellé différent renomme la grille et toutes les cases qui l'ouvrent ; renommer une des deux cases renomme l'autre ; une case-mot ne renomme rien ;
- supprimer une des deux cases garde la grille, son sous-arbre et ses photos (rien de rendu) ; supprimer la dernière supprime tout et rend les photos.

JVM, `SharedFolderTest` aussi : supprimer l'écran Accueil garde le dossier que l'IME montre aussi, et ne rend pas ses photos ; un dossier de l'Accueil seul part.

JVM, `BackupArchiveTest` : aller-retour d'une base où deux cases visent la même grille : une seule entrée `boards/<id>.obf`, deux boutons `load_board` vers elle, `validate` passe, les deux cases reviennent vers la même grille.

JVM, `CorruptedCopyRecoveryTest` : deux cases d'une copie abîmée qui visent la même grille reviennent toutes les deux.

JVM, test du ViewModel (`BoardViewModelTest`) : l'éditeur d'un « + » reçoit les dossiers proposables ; choisir un dossier puis enregistrer pose un lien (aucune grille de plus) ; repasser à « nouveau dossier » crée une grille ; l'éditeur d'une case-dossier partagée dit `isSharedFolder`, celui d'un dossier seul non ; une lecture (liste ou partage) qui revient après la fermeture de l'éditeur ou l'ouverture d'un autre ne s'applique pas ; choisir un dossier oublie le picto ou la photo choisis avant ; un refus du lien rend `SlotTakenOrCellGone`, pas une panne de stockage.

Instrumenté, `BoardDaoTest` (vraie Room, si l'émulateur est là) : deux cases vers la même grille passent la clé étrangère ; supprimer la grille tant qu'une case la vise échoue (RESTRICT) ; `deleteCellAndOrphanBoards` sur la première garde la grille, sur la seconde la supprime.

À la main (émulateur, puis tablette de Franck) : créer un dossier partagé de l'Accueil vers l'IME, y ajouter une carte depuis l'IME, la voir depuis l'Accueil ; renommer ; supprimer une case puis l'autre ; supprimer l'écran IME ; TalkBack sur la section et les puces.

## Point soumis à Franck

Taille : tranché le 2026-11-30, tous les dossiers, ceux d'une autre taille marqués de leurs dimensions (§ Taille).
