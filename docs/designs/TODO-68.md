# TODO-68 : lancer une appli depuis la barre du bas

Décision de Franck (2026-11-30, retours de test) : on lance une appli depuis la barre du bas, et plus depuis une case de la grille. Elle revient sur « cases Appli » du même jour (`docs/designs/APPLIS.md`, livré : `apps/`, `ui/board/AppsViewModel.kt`, section Appli de l'éditeur, colonnes `cells.app_package` et `app_minutes`, schéma 7).

Points tranchés par Franck le 2026-11-30 :
1. l'adulte règle la liste dans les **Réglages, par utilisateur** ;
2. **pas de migration des cases Appli** (aucune version publiée ne les a : la dernière est v0.1.1 du 2026-11-17) ; la case Appli disparaît, et ses deux colonnes sont **retirées en version 10** ;
3. le bouton est **absent pour l'enfant** tant que son utilisateur n'a aucune appli ;
4. au retour d'une appli, l'enfant retrouve **la grille** (la page Applis se ferme au lancement).

Ce qui reste tel quel (`APPLIS.md`) : temps d'utilisation et ses durées, session, service au premier plan, bulle de retour, retour à l'échéance, désépinglage puis réépinglage, autorisation de superposition, manifeste et autorisations (`InvariantsTest` inchangé), liste des applis du lanceur et icônes (`InstalledApps`).

## Contrat

### Pour l'enfant : le bouton Applis et sa page

- **Bouton Applis** dans la barre du bas (`BoardAdultBar`), juste après le bouton Clavier, dessiné comme lui (carte pleine quand la page est ouverte, contour sinon, `CHILD_BUTTON_MIN_WIDTH`, rôle bouton, icône `ic_apps`). TalkBack : « Ouvrir les applis » / « Fermer les applis ». Présent hors édition, grille chargée, quand l'utilisateur ouvert a au moins une appli (ou que la page est ouverte, pour pouvoir la fermer). Jamais en édition : la liste se règle dans les Réglages. La barre garde son épaisseur : le bouton qui apparaît ne déplace que le prénom, jamais une case (invariant 3).
- **La page** s'affiche à la place de la grille, comme le clavier (`BoardContent`, `paneTitle` « Applis ») : un état de `BoardViewModel` (`isAppsPageOpen`), jamais sauvé (comme le clavier, la grille revient après la mort du processus). L'ouvrir ferme le clavier et la page des formes ; le clavier ouvert par-dessus la ferme aussi. Flèche retour, retour arrière, maison, onglet d'écran, début d'édition la ferment (`closePages`) : elle entre dans `BoardUiState.canGoBack` et dans la première branche d'`onBack`, sinon, sur le premier écran, le retour arrière d'Android sortirait de l'appli. Un second appui sur le bouton la ferme. Un appui long parti juste avant l'ouverture ne fait rien (garde d'`onCellLongClick`, comme le clavier).
- **Visibilité du bouton** : fonction pure `isAppsButtonShown(isEditing, isBoardLoaded, hasApps, isPageOpen)`, testée garde par garde.
- **Disposition** : une grille fixe de 3 lignes × 4 colonnes (`APPS_PAGE_ROWS`, `APPS_PAGE_COLUMNS`), remplie dans l'ordre de la liste, ligne par ligne ; d'où `MAX_APPS_PER_PROFILE = 12`. Fixe plutôt qu'à la taille des écrans : une appli garde sa place quel que soit l'écran ouvert (un utilisateur peut avoir des écrans de tailles différentes), et ses tuiles sont au moins aussi grandes que des cases. Une appli ne change de place que si l'adulte modifie la liste.
- **Une tuile** : l'icône de l'appli et son nom (lu sur l'appareil ; le nom du paquet si l'appli manque), dans une carte du style des cases ; marque « indisponible » (icône barrée) comme la case Appli d'avant (`CellFace` garde son paramètre `app`). TalkBack : « YouTube, appli » ou « YouTube, appli indisponible ».
- **Appui** : la décision pure devient `canLaunchApp(availability, isSessionRunning)` (`appTapDecision` et `AppTap` perdent l'édition, qui n'existe plus ici). Lancement par le chemin actuel (`launchApp` d'`ExitLock.kt` : session, service, désépinglage, intent, réépinglage si échec). **Juste avant de lancer, la page se ferme** : au retour, la grille. Appui pendant une session ou sur une appli indisponible : rien (`Log.i` avec la raison, jamais le paquet).

### Pour l'adulte : Réglages > Applis

- Section des grilles de l'utilisateur ouvert (à côté de Voix) : ligne **« Applis »** (icône `ic_apps`), résumé : les noms des applis, ou « Aucune appli ». Elle ouvre la sous-page `SettingsPage.Apps`, titrée du prénom (comme Voix et Écrans).
- **La page** :
  - une explication : « Les applis que {prénom} ouvre avec le bouton Applis de la barre du bas, chacune pour un temps. À la fin du temps, Papotons revient. » ;
  - l'encadré de l'autorisation de superposition, déplacé de l'éditeur tel quel (texte, bouton « Autoriser », repli) quand elle manque ;
  - une carte par appli, dans l'ordre : icône, nom, raison d'indisponibilité (« Cette appli n'est plus installée. », kiosque), puces du temps (5, 10, 15, 20, 30, 45 min, 1 h, les mêmes qu'avant), bouton « Retirer » (sans confirmation : se refait en deux appuis) ;
  - bouton « Ajouter une appli » : la liste du lanceur (`AppPickerDialog`, inchangée), sans les applis déjà choisies ; une appli ajoutée prend 15 min et va en fin de liste. Grisé à 12 applis, avec la phrase « 12 applis au plus. ».
  - écritures par `SettingsWork` (une à la fois, échec affiché : « L'appli n'a pas pu être enregistrée. »), comme Voix.
- **Autorisation depuis les Réglages** : ouvrir la page d'Android fait passer Papotons par `ON_STOP`, qui ferme aujourd'hui les Réglages. L'attente (son heure) passe de `CellEditing` à `BoardViewModel`, et la décision du départ aussi : `ON_STOP` appelle `BoardViewModel.onLeaving(isAwaitingDocument)` (le document reste à `BackupViewModel`), qui termine l'édition sauf attente d'une autre appli (photo, document, impression, superposition), et ferme les Réglages sauf attente de la superposition seule. L'attente ne compte que si `ON_STOP` arrive dans les `OVERLAY_PAGE_START_WINDOW_MS` (5 s) qui suivent la demande : appli épinglée, la page d'Android peut ne pas s'ouvrir sans rien dire, et un vrai départ plus tard doit fermer les Réglages comme aujourd'hui. Au retour (`ON_START`), l'attente se libère ; un retour plus de `PHOTO_REQUEST_TIMEOUT_MS` après la demande ferme les Réglages et termine l'édition (l'adulte est peut-être parti). Le contrôle des adultes en cours se ferme toujours au départ (inchangé).

### La case Appli disparaît

- Éditeur : plus de genre « Appli » (« Mot » et « Dossier »), plus de section Appli ni d'encadré d'autorisation ; `EditorApps` et l'attente de l'autorisation sortent de `CellEditing`.
- Grille : plus de marque d'appli, plus de chemin de lancement par une case ; `onCellClick` et `onCellLongClick` perdent leurs gardes `cell.app`.
- Domaine et données : `Cell.app` et `CellContent.app` disparaissent (`AppLink` reste : l'appli d'un utilisateur et son temps) ; `CellEntity` perd `appPackage` et `appMinutes` ; `BoardDao` perd leurs contrôles et leurs colonnes dans `updateCellContent`.
- Sur un appareil de test en version 7, une case Appli devient, après migration, un mot qui dit son libellé (accepté par Franck).

### Stockage

- Nouvelle table **`profile_apps`** (`ProfileAppEntity`) : `id INTEGER PRIMARY KEY AUTOINCREMENT` (comme toutes les tables : le lecteur des copies abîmées lit par tranches d'`id`), `profile_id INTEGER NOT NULL`, `package_name TEXT NOT NULL`, `minutes INTEGER NOT NULL`, `position INTEGER NOT NULL` ; index unique (`profile_id`, `package_name`) : une appli une fois par utilisateur ; clé étrangère vers `profiles` en **CASCADE** (supprimer un utilisateur ou tout remplacer à la restauration emporte ses applis ; `replaceAll` insère les applis après les utilisateurs ; aucune écriture `REPLACE` sur `profiles`, qui les effacerait).
- Contrôle d'une ligne : `isValidApp(packageName, minutes)` (forme du paquet, 255 caractères au plus, minutes dans `APP_MINUTES_RANGE`), seule règle pour le DAO, la sauvegarde et la récupération (perd son paramètre `linkedBoardId`).
- DAO (`BoardDao`, qui porte déjà les utilisateurs) : `observeApps(profileId)` (par `position`), `addApp` en `@Transaction open fun` bâtie sur des requêtes abstraites (le faux DAO des tests exerce donc la vraie règle) : appli invalide refusée (`InvalidAppException`, gardée), au-delà de 12 refusée (`TooManyAppsException`, une `SQLiteException` comme `TooManyBoardsException`, pour que `SettingsWork` l'attrape), déjà là : rien, sinon `position` = max + 1 ; `setAppMinutes` (même contrôle), `removeApp` ; `snapshot()` et `replaceAll()` portent les applis. Le dépôt observe par `databases.observe { }` (survit au remplacement de la base).
- Dépôt : `observeApps(profileId): Flow<List<AppLink>>`, `addApp`, `setAppMinutes`, `removeApp`, toutes par `write { }` (pastille des changements non sauvegardés, protection de la copie).
- **Room version 10** (8 et 9 sont prises par la branche vitesse et thème), une seule `AutoMigration(from = 7, to = 10, spec = Migration7To10)` sur cette branche : création de `profile_apps`, et `@DeleteColumn` × 2 sur `cells`. Première recréation de table du projet : Room recopie `cells` (ids, positions, dossiers, photos, textes dits), recrée ses deux clés étrangères et ses deux index, puis vérifie les clés ; aucune table ne vise `cells`. Le compteur `AUTOINCREMENT` de `cells` peut redescendre au plus grand id présent : sans effet (seuls des ids de grille sont gardés hors de la base).
- **Ordre d'intégration (bloquant)** : cette branche s'intègre **après** vitesse et thème, sa migration réécrite en `AutoMigration(from = 9, to = 10, spec = …)` derrière 7 → 8 → 9, et `10.json` réexporté ; garder deux chemins depuis 7 laisserait une base sauter les colonnes de 8 et 9. Si elle arrive la première sur `main`, c'est vitesse et thème qui passe en 11 et 12. **Aucun essai hors émulateur avant le build intégré** : une version 10 de branche sur la tablette ne s'ouvrirait plus avec la version 10 intégrée (empreinte différente, aucun repli destructif), seule la désinstallation en sortirait. Sur l'émulateur, `pm clear` entre deux builds de branches. Elle s'intègre aussi après la branche « écouter une case » (`CellEditorDialog.kt` autour d'`EditorApps`).
- **Sauvegarde `.obz`** : sur chaque utilisateur du manifeste, `ext_papotons_apps` : tableau ordonné de `{ "package": …, "minutes": … }` (absent sans appli ; mal formé : refus `Invalid`). `BackupContent` gagne `apps: List<ProfileAppEntity>` (sans valeur par défaut ; `RecoveryChoiceDialog` l'adapte) ; `BackupManifest`, `readManifest` et `backupContent` la portent ; la position vient du rang dans le tableau, à la lecture comme à l'écriture. `validate()` refuse (`Invalid`) une appli invalide, un paquet en double chez un utilisateur, une appli d'un utilisateur absent ; `TooLarge` au-delà de 12 par utilisateur. Format en version 3 (ajout facultatif). Les clés de case `ext_papotons_app_*` d'une sauvegarde d'aujourd'hui sont ignorées : la case revient en mot.
- **Copie abîmée** (`CorruptedCopyReader`, `CorruptedCopyRecovery`) : `RECOVERABLE_SCHEMAS` passe à `1..10` (sinon une copie en 10 est écartée tout entière) ; `profile_apps` n'est lue que pour une copie en 10 ou plus (`FIRST_SCHEMA_WITH_PROFILE_APPS`), dans `CopyTables`. Ce que rend la récupération doit passer `validate()` (sinon toute la copie tombe) : une ligne illisible ou invalide est écartée (`leaveOut`), une ligne d'un utilisateur absent des utilisateurs gardés en fin de parcours aussi, un doublon (utilisateur, paquet) aussi ; au-delà de 12 par utilisateur, les 12 premières par `position` ; puis positions renumérotées. Les colonnes `app_*` d'une copie en 7 sont ignorées (la case revient en mot).

### Invariants

- **1** : rien de nouveau (ni réseau, ni autorisation, ni SDK) ; la liste reste sur l'appareil.
- **2** : parler ne dépend ni de la page ni de l'appli lancée.
- **3** : aucune case ne bouge : la migration recopie `cells` sans toucher aux positions ; le bouton ne change pas l'épaisseur de la barre ; la page Applis n'est pas une grille de l'utilisateur.
- **4** : migration par Room (création de table, retrait de deux colonnes, données recopiées) ; la liste voyage dans l'export, contrôlée par `validate()` ; seule l'appli d'une case Appli de test se perd, accepté par Franck (jamais publiée).
- **5** : inchangé.

### Fichiers touchés

- `domain/Board.kt`, `domain/AppLink.kt` ; `data/board/{CellEntity,BoardWithCells,BoardDao,BoardRepository}.kt`, nouveau `data/profile/ProfileAppEntity.kt`, `data/PapotonsDatabase.kt` (version, entité, migration et sa spec), `app/schemas/…/10.json` ;
- `data/backup/{BackupArchive,BoardBackup,CorruptedCopyReader,CorruptedCopyRecovery}.kt`, `ui/backup/RecoveryChoiceDialog.kt` ;
- `apps/AppTime.kt` (`canLaunchApp`, `isAppsButtonShown`), `apps/InstalledApps.kt` (noms des applis), `ui/board/ExitLock.kt` (commentaires) ;
- `ui/board/AppsViewModel.kt` (liste de l'utilisateur ouvert, écritures), `BoardViewModel.kt`, `BoardUiState.kt`, `BoardScreen.kt`, `BoardAdultBar.kt`, nouveau `ui/board/AppsPage.kt`, `CommunicationGrid.kt`, `CellFace.kt`, `CellEditing.kt` ;
- `ui/edit/CellEditorDialog.kt`, `ui/edit/AppSection.kt` (devient le sélecteur et les puces de temps, partagés avec les Réglages) ;
- `ui/settings/{SettingsPage,SettingsDialog}.kt`, nouveau `ui/settings/AppsSettingsPage.kt` ;
- `res/drawable/ic_apps.xml`, `values/strings_apps.xml` ;
- tests (§ Plan de test), dont les `CellContent(…, app = null)` des tests ;
- `docs/TODO.md` (décision révisée, TODO-68 retiré), `docs/designs/APPLIS.md` (renvoi en tête), `docs/designs/BARRE-BUREAU.md` si « cases Appli » y figure.

Chantiers voisins sur les mêmes fichiers, diffs gardés ciblés : mode accompagnant (`BoardAdultBar.kt`, `BoardScreen.kt`) ; vitesse et thème (`ProfileEntity`, `BoardDao`, `BoardRepository`, `BackupArchive`, `CorruptedCopyRecovery`, `PapotonsDatabase`, `SettingsDialog`, `FakeBoardDao`, `InvariantsTest`) ; écouter une case (`CellEditorDialog.kt`, `BoardScreen.kt`, `BoardViewModel.kt` et leurs tests) ; téléphone couché, dans la copie principale (`CellFace.kt`, `CommunicationGrid.kt`).

**Ordre des étapes**, chacune compile seule : (1) données, migration, sauvegarde, récupération ; (2) Réglages > Applis ; (3) bouton et page ; (4) retrait de la case Appli de l'interface.

## Revue du plan

`socle:plan-reviewer`, une passe (2026-11-30) : deux bloquants (ordre d'intégration et appareils réels ; lecteur des copies abîmées et `RECOVERABLE_SCHEMAS`) et sept importants (récupération qui doit passer `validate()`, propriétaire de l'attente, décision du départ dans le ViewModel, attente orpheline, retour arrière, chantiers voisins, tests qui ne rougiraient pas), tous intégrés ci-dessus. Écartés : ne pas ouvrir la page d'autorisation appli épinglée (la fenêtre de 5 s suffit, et rien ne dit encore que la page est bloquée). Reste à voir sur téléphone : la place des boutons Clavier et Applis dans la barre avec des onglets (avec TODO-69).

## Envisagé et écarté

- **Liste dans une colonne de `profiles`** (texte encodé) : un format à soi dans une colonne, sans contrôle de la base ; une table dit l'unicité et l'ordre.
- **Liste dans DataStore** (comme la disposition du clavier) : hors de l'export `.obz`, la liste se perdrait à la restauration.
- **Page Applis comme grille de l'utilisateur** (cases posées par l'adulte, picto et place choisis) : écartée par Franck au profit des Réglages.
- **Liste ordonnable** (glisser, flèches) : l'ordre d'ajout suffit pour une poignée d'applis ; reporté.
- **Garder les colonnes `app_*` mortes**, **garder les cases Appli existantes** : écartés par Franck.
- **Dessiner la page avec `CommunicationGrid` et des cases fabriquées** : il faudrait garder `Cell.app` pour elles seules ; une grille de tuiles à part, qui réutilise `CellFace` et le style des cases, reste plus simple.
- **Grille à la taille des écrans ou des dossiers** : une appli changerait de place d'un écran à l'autre.
- **Bouton Applis en édition** : rien à y régler, la liste vit dans les Réglages.
- **Confirmation avant de retirer une appli** : se refait en deux appuis.

## Observabilité

- Écriture de la liste refusée ou ratée : `SettingsWork` journalise (`Log.e`, échec et id d'utilisateur) et la page affiche l'échec.
- Appui sur une appli indisponible ou pendant une session : `Log.i` avec la raison, jamais le paquet.
- Lancement : journaux actuels inchangés (`APPLIS.md` § Observabilité).
- Retour tardif de la page d'autorisation : `Log.i`, Réglages fermés et édition terminée.
- `validate()` : refus `Invalid` ou `TooLarge` avec le motif (« App N of profile P »).
- Récupération : chaque ligne d'appli écartée passe par `leaveOut("profile app")`, compté comme les autres.

## Retries et limites

Aucun réseau. `addApp` est idempotent (appli déjà là : rien). Une écriture ratée se refait par un nouvel appui ; `SettingsWork` ignore un second appui pendant une écriture. 12 applis au plus par utilisateur.

## Plan de test

**JVM** :
- `AppTimeTest` : `canLaunchApp` faux pendant une session, faux pour chaque indisponibilité, vrai sinon (rougit si une garde tombe) ; `isAppsButtonShown`, une garde à la fois.
- `BoardViewModelTest` : le bouton ouvre la page et ferme clavier et formes ; un second appui la ferme ; page ouverte sur le premier écran, `canGoBack` est vrai et `onBack` la ferme sans toucher à la pile ; maison, onglet, début d'édition la ferment ; le clavier ouvert la ferme ; `onAppLaunching` la ferme ; en édition, l'ouverture est sans effet ; un appui long ne fait rien page ouverte.
- `BoardViewModelTest`, départ : `onLeaving` sans attente ferme Réglages et édition ; attente de superposition dans la fenêtre : garde les deux ; attente plus vieille que la fenêtre : ferme les deux ; photo ou document en attente : garde l'édition, ferme les Réglages ; retour tardif : ferme Réglages et édition ; retour à temps : les garde.
- `AppsViewModelTest` (nouveau, dépôt simulé) : la liste suit l'utilisateur ouvert ; ajout, temps, retrait appellent le dépôt pour l'utilisateur ouvert ; un échec s'affiche.
- `BoardRepositoryTest` / `FakeBoardDao` (qui imite la CASCADE) : `addApp` ajoute en fin de liste, ignore un doublon, refuse la treizième et une appli invalide ; `removeApp` garde l'ordre des autres ; supprimer un utilisateur emporte ses applis ; chaque écriture lève la pastille des changements.
- `BackupArchiveTest` : aller-retour de deux utilisateurs, l'un avec trois applis dans un ordre non alphabétique (l'ordre revient), l'autre sans ; refus : paquet invalide, minutes 0 et 61, doublon, utilisateur absent, treize applis ; une case portant les anciennes clés `ext_papotons_app_*` se restaure en mot.
- `CorruptedCopyRecoveryTest` : lignes valides gardées dans l'ordre de `position` (données dans le désordre) ; ligne invalide écartée ; doublon écarté ; ligne d'un utilisateur sans grille relue écartée, et le résultat passe `validate()` ; treize lignes : les douze premières ; copie en 7 (colonnes `app_*`, pas de table) : cases gardées en mots, aucune appli.
- `InvariantsTest` : inchangé, doit rester vert.

**Instrumentés** (à lancer par la session d'origine, émulateur seul, `ANDROID_SERIAL=emulator-5554`) :
- `MigrationTest` 7 → 10 (9 → 10 à l'intégration) : cases comptées identiques, ids, positions, dossiers, photos, textes dits identiques ; une case qui avait une appli est un mot ; l'index unique refuse encore deux cases au même endroit ; `profile_apps` vide.
- `CorruptedCopyRecoveryFixturesTest` : une copie en 10 se relit, avec ses applis (borne de `RECOVERABLE_SCHEMAS`).
- `BoardDaoTest` : les tests d'appli sur une case retirés ; `addApp`, `removeApp`, CASCADE à la suppression d'un utilisateur.
- `EditModeLifecycleTest` : l'attente de l'autorisation (désormais dans le ViewModel) garde l'édition et les Réglages au passage par `ON_STOP` ; une demande sans départ suivie d'un vrai départ plus tard ferme les Réglages.
- À recompiler : `BoardBackupTest`, `CellEditorDraftTest`, `EditorAnnouncementsTest` (leurs `CellContent(…, app = …)`).
- Compose : l'éditeur ne propose plus « Appli » ; Réglages > Applis ajoute, change le temps, retire ; le bouton Applis n'apparaît qu'avec une appli et ouvre la page.

**À la main** (émulateur puis tablette) : Réglages > Applis, autorisation depuis les Réglages appli épinglée (la page d'Android s'ouvre-t-elle ? retour dans les Réglages), ajout, bouton visible, lancement, fermeture de la page, retour sur la grille, réépinglage ; mise à jour d'un appareil de test en version 7 portant une case Appli.

## Reprise (2026-11-30, session arrêtée à sa deuxième compaction)

Le commit `chore(applis): travail en cours de TODO-68` porte tout ce qui est fait. **Le module ne compile pas encore** : rien n'a été construit ni testé. Fait : couche de données (table `profile_apps`, version 10, `Migration7To10`, DAO, dépôt), sauvegarde au format 3 et récupération des copies abîmées, `AppTime` (`canLaunchApp`, `isAppsButtonShown`), `InstalledApps.label` et `LocalAppLabels`, `BoardViewModel` (page Applis, `onAppsClick`, `onAppLaunching`, `onLeaving`, `onReturnToForeground`, attente de la superposition), `AppsViewModel` réécrit, `AppsPage.kt`, `CellFace`, `CommunicationGrid`, chaînes, `ic_apps`. La taille de la page (`APPS_PAGE_ROWS`, `APPS_PAGE_COLUMNS`) vit dans `domain/AppLink.kt`, d'où `MAX_APPS_PER_PROFILE` est déduit.

Reste, dans l'ordre :

1. `ui/board/BoardScreen.kt` : dans `BoardRoute`, `onCellClick = viewModel::onCellClick`, retirer `AppTap`, `EditorApps` et sa construction dans `CellEditorDialogs` ; collecter `appsViewModel.uiState` ; `BoardActions` gagne `onAppsClick = viewModel::onAppsClick` et `onAppClick` (`appsViewModel.launchIntent(app)`, puis `viewModel.onAppLaunching()` et `launchApp(activity, intent, app.minutes, appsViewModel.session)`) ; ON_STOP devient `viewModel.onLeaving(backupViewModel.isAwaitingDocument)` hors changement de configuration ; `BoardScreen` passe le bouton Applis selon `isAppsButtonShown(...)` ; `BoardContent` montre `AppsPage` quand `state.isAppsPageOpen` (testTag `APPS_PAGE_TEST_TAG`, `paneTitle` `apps_page_title`) ; aperçus mis à jour ; `BoardSettingsDialog` reçoit l'état et les actions des applis et lance `Settings.ACTION_MANAGE_OVERLAY_PERMISSION` (`viewModel.onOverlayPermissionRequested()` avant, `onOverlayPermissionRequestFailed()` sur `ActivityNotFoundException`).
2. `ui/board/BoardAdultBar.kt` : `onAppsClick: (() -> Unit)? = null`, `isAppsPageOpen`, bouton après le Clavier, du même style (généraliser `KeyboardButton` en un bouton de page privé, icône `ic_apps`, descriptions `apps_open`/`apps_close`). Changement ciblé : la session mode-accompagnant touche ce fichier. **Débordement mesuré par TODO-67** : sur un téléphone de 360 dp avec deux écrans, les onglets prennent 120 à 240 dp, et il reste 96 dp utiles à gauche (de 16 à 112). Clavier (48) + écart (8) + Applis (48) = 104 dp : 8 dp de trop, et le prénom tombe à 0. Il faut trancher avant de coder : par exemple réduire l'écart entre ces deux boutons, ou cacher le prénom quand les deux boutons sont là. C'est lié à TODO-69.
3. Réglages : `SettingsPage.Apps` ; `SettingsDialog` (ligne d'accueil après Voix, résumé des noms ou `settings_apps_none`, titre `settings_apps_of`) ; nouveau `ui/settings/AppsSettingsPage.kt` (explication, encadré d'autorisation, une carte par appli avec puces 5/10/15/20/30/45/60, Retirer, Ajouter désactivé à 12 avec `apps_full`, `FailureText(apps_not_saved)`).
4. `ui/edit/AppSection.kt` : garder seulement `AppPickerDialog`/`AppRow` (à déplacer vers `ui/settings/`), supprimer `AppSection`, `AppSectionActions` et son `DEFAULT_APP_MINUTES` (il est dans le domaine). `ui/edit/CellEditorDialog.kt` : retirer `EditorApps`, `NewCellKind.App`, les états et la section d'appli, l'`AppLink` du `CellContent`. Puis supprimer les `editor_kind_*` de `strings_edit.xml` s'ils ne servent plus.
5. Commentaires périmés : `ExitLock.kt` (cases Appli), `AppTimeService.kt`, `CorruptedCopyReader.kt:27`. Vérifier les imports devenus inutiles (`CommunicationGrid`, `CellEditing`).
6. `bash .claude/scripts/gradle-queue.sh assembleDebug` : génère `app/schemas/.../10.json`, à commiter.
7. Tests JVM à adapter : `AppTimeTest`, `BackupArchiveTest`, `CorruptedCopyRecoveryTest`, `BoardEditingTest` (cas `InvalidAppException` des cases à retirer), `FakeBoardDao` (applis, CASCADE), `BoardRepositoryTest`, `BoardProfilesTest`, `BoardScreensTest`, `ProfilesViewModelTest`, `ScreensViewModelTest`, `ProfileSwitchTest`, `BoardViewModelTest`. Nouveaux : `AppsViewModelTest`, page et départ dans `BoardViewModelTest`. Chaque nouveau test vu rouge.
8. Sources instrumentées à faire compiler (sans les lancer) : `MigrationTest` (7 → 10), `BoardDaoTest`, `BoardBackupTest`, `CorruptedCopyRecoveryFixturesTest`, `EditModeLifecycleTest`, `CellEditorDraftTest`, `EditorAnnouncementsTest`, `BoardScreenLayoutTest`.
9. Docs : `docs/TODO.md` (décision « cases Appli » révisée le 2026-11-30, ligne sur Bureau et les cases Appli, entrée TODO-68 supprimée), renvoi dans `docs/designs/APPLIS.md`, `BARRE-BUREAU.md` si concerné.
10. `socle:review-and-fix` niveau complet, scan mécanique, gates `testDebugUnitTest lintDebug assembleDebug`, commit final avec le trailer `Revue-jour: complet`.

À l'intégration : la version 10 suppose que vitesse-theme a pris 8 et 9 ; la migration devient alors 9 → 10 et `10.json` se régénère.
