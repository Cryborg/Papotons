# Écran créé vide par défaut

Demande de Franck (2026-11-30) : « lorsqu'on crée un nouveau dossier, il ne faut pas le remplir par défaut ». Il parle de l'écran créé dans Réglages > Écrans, qui reçoit aujourd'hui tout le vocabulaire de base de sa taille (décision « écrans » du 2026-11-07, `docs/designs/MVP-11.md`). Une case « Dossier » ajoutée en édition crée déjà une grille vide : rien ne change pour elle.

## 1. Contrat et fichiers touchés

**Ce qui change, pour l'adulte** : la modale « Nouvel écran » crée une grille vide de la taille choisie (aucune case, aucun dossier). Une case à cocher « Partir du vocabulaire de base », décochée par défaut, donne l'écran d'aujourd'hui (mots de base aux places de l'instantané, dossiers compris).

La case à cocher n'est pas un luxe : sans elle, les vocabulaires des grandes cases et des moyennes ne s'atteignent plus du tout (un nouvel utilisateur reçoit seulement l'accueil standard, `insertProfileWithCoreVocabulary`). C'est le point soumis à Franck.

**Comment l'écran vide connaît sa taille.** (Depuis le 2026-12-03, la taille d'un écran se lit à ses dimensions, `docs/designs/SCREEN-SIZE-CHANGE.md` ; ce qui suit décrit l'état d'alors.) À l'époque, la taille d'un écran se lit au `core_board_id` de sa racine (`BoardSize.withHome`, `BoardUiState.boardSize`, `observeScreensOfOwner`) ; c'est elle qui donne la taille des dossiers que l'adulte y crée (`BoardViewModel.onEditorSave`, repli `STANDARD` si inconnue) et la taille présélectionnée du prochain écran. L'écran vide garde donc le `core_board_id` de l'accueil de sa taille, aux mêmes dimensions, sans aucune case. C'est l'état d'un écran copié dont l'adulte aurait supprimé toutes les cases : un état déjà atteignable, que tout le code (affichage, export, mise à niveau prévue) sait déjà lire.

**Mise en œuvre** : le dépôt bâtit une graine d'une seule grille sans case (la racine de la taille, prise dans `CoreVocabulary` : dimensions d'une seule source) et la passe au même `BoardDao.insertScreen` qu'aujourd'hui (plafonds, rang, renumérotation, nom). Aucune requête, aucune entité ni aucun schéma ne change.

Fichiers :
- `data/board/ProfileVocabulary.kt` : `VocabularySeed.emptyRoot(rootId)`, à côté de `subtree` ;
- `data/board/BoardRepository.kt` : `createScreen(name, size, withCoreVocabulary)` ;
- `data/board/BoardDao.kt`, `data/board/BoardEntity.kt`, `domain/BoardSize.kt` : KDoc seulement (« copie » devient « copie, ou racine vide d'un écran de cette taille ») ;
- `ui/settings/ScreensViewModel.kt`, `ScreensPage.kt` (`ScreenActions.onCreate`), `ScreenDialog.kt` (case à cocher), `SettingsDialog.kt` (aperçu) ;
- `res/values/strings_screens.xml` : explication réécrite, libellé de la case ;
- tests : `BoardScreensTest`, `ScreensViewModelTest`, et les appels de `createScreen` des autres tests JVM ;
- docs : `docs/TODO.md` § Décisions actées (décision « écrans » révisée), `docs/designs/MVP-11.md`, `docs/designs/MVP-12.md` (un écran vide n'est pas une copie).

**Ce qui ne change pas (vérifié dans le code)** :
- premier lancement : `ensureHomeBoard` → `seedIfEmpty` copie toujours `homeVocabulary()` ; nouvel utilisateur : `insertProfileWithCoreVocabulary(name, homeVocabulary())`. Ni l'un ni l'autre ne passe par `createScreen`. Couvert par `a fresh install gets the standard home only, as its first screen` (`BoardScreensTest`) et `BoardProfilesTest`.
- Invariant 3 : seule une insertion neuve ; aucune case existante n'est lue ni écrite. Une grille vide n'a rien à déplacer.
- Invariant 4 : l'écran vide passe par les mêmes plafonds d'export (`isOverExportLimits`, `MAX_SCREEN_POSITION`). L'export écrit `ext_papotons_core_board_id` tel quel (`BackupArchive.kt:255`) et le relit (`:347`) : la taille survit à l'aller-retour. Une grille sans case s'exporte déjà (tout dossier neuf en est une). La récupération d'une copie abîmée garde un `core_board_id` de 1 à 999 (`CorruptedCopyRecovery.kt:179`).
- Invariants 1, 2, 5 : non concernés.

**Ce qu'un écran vide change ailleurs** :
- Mise à niveau du vocabulaire (MVP-12, pas encore codée) : sa règle « grille ignorée s'il ne lui reste aucune case de base » couvre déjà l'écran vide. Mais elle prévoit que « un nouvel écran » prend la version courante : un écran créé vide n'est pas une copie et doit prendre la version `null` (grille de l'adulte), sinon un mot ajouté au vocabulaire pourrait tomber dans les cases libres d'un écran que l'adulte a rempli lui-même. Corrigé dans `MVP-12.md`.
- `legacyFirstScreenOf` (préférence pour `core_board_id = 1`) : seulement pour la migration 4 → 5 et les sauvegardes aux formats 1 et 2, qui ne connaissent pas d'écran créé.
- Impression d'un écran (branche `claude/impression-grille-b09613`, pas sur `main`) : un écran vide s'imprime comme un dossier neuf, une grille de cases vides. Signalé à la session dans les notes communes.
- Mode enfant : un écran vide s'affiche comme un dossier vide, rien à dire tant que l'adulte ne l'a pas rempli.

## 2. Envisagé et écarté

- **Racine vide avec `core_board_id = null`, taille lue aux dimensions** : la taille de 3 × 4 serait ambiguë (accueil des grandes cases et dossier des moyennes), et il faudrait toucher `BoardViewModel` (flux `rootCoreBoardId`) et la requête des écrans, alors que l'état « racine de taille sans case » existe déjà. Écarté.
- **Nouvelle colonne de taille** : migration Room, en collision avec les branches `boutons-applis` et `voix-utilisateur` qui prennent déjà les versions 6 et 7. Écarté.
- **Nouvelle méthode DAO `insertEmptyScreen`** : dupliquerait les plafonds et le calcul du rang. La graine d'une grille passe par `insertScreen` tel quel.
- **Paramètre par défaut `withCoreVocabulary = false`** : chaque appelant doit choisir, le compilateur les montre tous.
- **Choix radio à deux options** (vide / vocabulaire de base) : une case à cocher suffit pour un oui ou non, décochée = le défaut demandé.
- **Copier un écran existant** : reporté (déjà écarté par MVP-11).

## 3. Observabilité

- `Log.i` de création inchangé : l'id, l'utilisateur et le nombre de grilles (1 pour un écran vide, jamais le nom).
- Échec d'écriture (plafond, base perdue) : chemin d'aujourd'hui, `SettingsWork` → `Log.e` et message sous la liste des écrans (`screen_not_created`, `screen_too_many`).

## 4. Retries et limites

Aucun réseau, aucun service externe : sans objet.

## 5. Plan de test

JVM (`BoardScreensTest`, `FakeBoardDao`) :
- **écran vide par défaut** : `createScreen("Moyen", MEDIUM, withCoreVocabulary = false)` → une seule grille de plus, 5 × 6, aucune case, rang après le dernier écran, taille `MEDIUM` lue par `observeScreensOfOwner` (les Réglages) et par `observeCoreBoardId` (ce que l'éditeur lit pour la taille des dossiers créés dedans). Taille moyenne (pas standard) : un `core_board_id` oublié retomberait sur `STANDARD` sans qu'un test standard le voie. Rougit si la graine vide garde des cases, perd la racine ou le `core_board_id`.
- **vocabulaire demandé** : le test existant (`a new screen gets the vocabulary of its size…`) passe `withCoreVocabulary = true` et garde ses assertions (positions de l'instantané). Rougit si le drapeau est ignoré.
- `ScreensViewModelTest` : le drapeau de la modale arrive au dépôt (données asymétriques : un écran vide et un écran avec vocabulaire dans le même test).

Les tests existants passent `withCoreVocabulary = true` : leur sens ne change pas (plusieurs comptent sur les dossiers d'un nouvel écran).

Instrumenté : `BoardDaoTest` appelle `insertScreen` directement, signature inchangée. `SettingsDialogTest` ouvre la modale : la création sans toucher la case donne un écran vide (`false`), une création qui coche la ligne entière donne `true` (seul garde du défaut « décochée »).

Manuel (émulateur, puis tablette) : créer un écran sans cocher (grille vide, onglet ajouté, dossier créé dedans à la bonne taille), puis en cochant (vocabulaire présent) ; TalkBack lit la case à cocher et son état.

## Relecture du plan (niveau standard, sans agent)

Vérifié dans le code : seul `ScreensViewModel.onCreate` appelle `createScreen` dans `main/` ; `ScreenActions.onCreate` reçoit `screensViewModel::onCreate` (`BoardScreen.kt:380`), référence qui suit la signature sans modifier ce fichier ; `insertScreen` n'exige qu'une grille de `core_board_id` égal à la racine (`asScreen` : `check(count == 1)` ; depuis le 2026-12-04, `insertScreen` pose lui-même la racine vide, sans graine) ; `forProfile` accepte une graine sans case ; `isOverExportLimits` compte grilles et cases de la graine.
