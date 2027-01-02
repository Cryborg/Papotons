# MVP-16 : historique des phrases

Source : `docs/TODO.md` § Feuille de route, MVP-16 (Franck, 2026-12-03). Tranché : les 10 dernières phrases, une phrase redite remonte en tête (pas de doublon), pas dans la sauvegarde `.obz`.

Choix d'interface pris par défaut (question posée à Franck le 2026-12-03, sans réponse, à confirmer) : grille voilée sous la liste ; liste ouverte, toucher la ligne la ferme seulement ; la phrase choisie remplace celle de la ligne. À trancher aussi, levé par la revue : un enfant qui appuie longtemps sur la ligne pour parler ouvre la liste au lieu de dire la phrase (avant, tout appui la disait), et une phrase choisie ensuite remplace la phrase en cours, jamais dite donc absente de l'historique.

## 1. Contrat et fichiers touchés

**Comportement.** Chaque phrase dite (toucher la ligne de la phrase, ou « ? » ; enregistrée au toucher, même si sa lecture est ensuite coupée) entre en tête de l'historique de l'utilisateur ouvert. Un appui long sur la ligne de la phrase (vide ou non) ouvre, sous la barre du haut, la liste des phrases déjà dites, la plus récente en haut. Toucher une phrase la remet dans la ligne (elle remplace la phrase en cours, sans la dire) et ferme la liste. La croix à droite d'une phrase la retire de l'historique. Historique vide : la liste dit « Aucune phrase dite pour l'instant ».

- Par utilisateur ; changer d'utilisateur montre le sien.
- Au plus 10 phrases ; la 11e fait tomber la plus ancienne. Une phrase égale (égalité de `List<SentenceWord>` : libellé, catégorie, image, forme conjuguée) à une phrase de l'historique la remplace en tête.
- Gardé dans la base de l'appareil, pas dans les grilles du `.obz` (après une base abîmée, sa copie de secours, jointe au `.obz`, peut contenir des phrases). La base part dans la sauvegarde Android complète (décision actée, `InvariantsTest`), comme les grilles : c'est le compte Google de la famille, pas un serveur de l'appli. Une restauration `.obz`, une base remplacée ou une copie corrompue récupérée repartent d'un historique vide (volontaire : l'historique est accessoire).
- La liste se ferme par : une phrase choisie, un appui (simple ou long) sur la ligne (sans rien dire), le retour arrière, toute autre action de la barre du haut (Retour, Accueil, « ? », effacer, alertes, Modifier), l'entrée en édition, l'ouverture d'un menu de la barre du bas. Un voile couvre la grille seulement (la barre du haut reste active) et avale les appuis : un appui à côté ne ferme rien (règle des menus et des modales).
- Mode édition : pas de ligne de phrase (bandeau d'édition), donc pas d'historique.

**Stockage (base 10 → 11, `AutoMigration`, migration commune aux trois livraisons du 2026-12-03).**
- `sentence_history(id INTEGER PK auto, profile_id INTEGER NOT NULL → profiles(id) ON DELETE CASCADE, index profile_id)`.
- `sentence_history_words(sentence_id → sentence_history(id) ON DELETE CASCADE, position INTEGER, label TEXT NOT NULL, word_category TEXT, pictogram_id INTEGER, photo_file TEXT, is_conjugated INTEGER NOT NULL, PK(sentence_id, position))`.
- Ordre : `id` décroissant (une phrase redite est supprimée puis réinsérée). Pas d'horodatage.
- Cascade active sur toutes les suppressions d'utilisateur (`deleteProfileRow`, `deleteAllProfiles` de `replaceAll`, `deleteProfilesWithoutBoards`) : Room pose `PRAGMA foreign_keys = ON`.
- `CorruptedCopyRecovery.LATEST_SCHEMA` passe à 11 (sinon une copie de schéma 11 n'est plus récupérable) ; les tables d'historique ne sont pas lues d'une copie.

**Images.** Une photo ou un picto téléchargé que vise une phrase de l'historique doit survivre, la base faisant autorité (aucun miroir en mémoire) :
- au ménage du lancement : `referencedPictogramIds` et `referencedPhotoFiles` lisent aussi `sentence_history_words` (`UNION`), tous utilisateurs ;
- aux suppressions de l'usage (case supprimée, photo remplacée, écran supprimé, utilisateur supprimé : `BoardRepository` l. 338, 387, 472, 484) : un seul filtre du dépôt, `photosToDelete(photos)`, retire celles de la phrase (`isInSentence`, inchangé) et celles que vise l'historique (requête `historyPhotoFiles()`). Tous utilisateurs, aucune fenêtre au démarrage ni après une bascule.

**Fichiers.**
- `data/history/SentenceHistoryEntity.kt`, `data/history/SentenceHistoryWordEntity.kt` (nouveaux), conversion `SentenceWord` ↔ ligne à un seul endroit.
- `data/PapotonsDatabase.kt` : entités, version 11, `AutoMigration(10, 11)` ; `app/schemas/…/11.json`.
- `data/board/BoardDao.kt` : `observeSentenceHistory(profileId)`, `recordSentence(profileId, words)` (`@Transaction` : retire l'égale, insère, élague au-delà de 10), `removeHistorySentence(profileId, sentenceId)`, `historyPhotoFiles()`, requêtes d'images étendues.
- `data/board/BoardRepository.kt` : `observeSentenceHistory`, `recordSentence`, `removeHistorySentence` hors de `write {}` (pas dans la sauvegarde, pas de pastille) ; échecs (`RuntimeException`, `CancellationException` relancée) journalisés et avalés ; `photosToDelete`.
- `backup/CorruptedCopyRecovery.kt` : `LATEST_SCHEMA = 11`.
- `ui/board/BoardViewModel.kt` : enregistre à `onSpeakMessage` (après `speaker.speak`), observe l'historique de l'utilisateur ouvert, `onHistorySentenceChosen(id)`, `onHistorySentenceRemoved(id)`.
- `ui/board/BoardUiState.kt` : `sentenceHistory: ImmutableList<SaidSentence>` (`SaidSentence(id, tokens)`, mis en forme une fois par changement de l'historique).
- `ui/board/MessageBar.kt` : pas de `clickable` (il proposerait sur une ligne vide un appui simple qui ne fait rien) : actions TalkBack posées en sémantique (« Dire la phrase » seulement si la ligne a des mots, « Ouvrir les phrases déjà dites » liste fermée, état « ouvertes » liste ouverte), gestes au toucher par `detectTapGestures`, touches d'activation (Entrée, centre du pavé, espace) gérées par la ligne focusable, un appui long de touche ouvrant la liste. La liste reste claire en thème sombre (pictos sur fond clair, comme les cases), sa croix est une cible à part, à `TARGET_SPACING` de la phrase.
- `ui/board/SentenceHistoryMenu.kt` (nouveau) : la liste, sur le modèle visuel de `BarMenu` (`paneTitle`, focus sur la première entrée ; état vide focusable ; après un retrait, focus sur l'entrée suivante, sinon la précédente, sinon l'état vide).
- `ui/board/BoardScreen.kt` : état d'ouverture de la liste, à part de `BarMenuKind` (son voile ne couvre que la grille), fermé par les actions listées ci-dessus et un `LaunchedEffect(state.isEditing)`.
- `res/values/strings_board.xml`, `test/…/FakeBoardDao.kt` (tables en mémoire, cascade imitée comme `removeAppsOfMissingProfiles`), `androidTest` : `MigrationTest`, `BoardDaoTest`, test de la barre.

**Invariants.** 1 : aucune connexion. 2 : parler ne dépend pas de l'historique (enregistrement après `speak`, échecs avalés). 3 : aucune case ne bouge. 4 : migration additive automatique testée ; aucune image visée effacée ; `.obz` inchangé.

## 2. Envisagé et écarté

- **DataStore par utilisateur (JSON)** : une restauration réutilise les ids d'utilisateur (l'historique d'un enfant apparaîtrait chez un autre) ; la cascade de Room fait tout seule. Écarté.
- **Une table, mots en JSON** : le ménage ne lit plus les images en SQL. Écarté.
- **DAO à part** : `PapotonsDatabases` ne sert qu'un DAO ; `BoardDao` porte déjà profils et applis.
- **Publier les images de l'historique en mémoire (`keepSentencePictures`)** : fenêtre au démarrage (le ménage part avant la première lecture) et après une bascule. Écarté pour le filtre du dépôt adossé à la base.
- **Dire la phrase choisie** : non demandé. Reporté si le test fermé le demande.
- **Horodatage, regroupement, recherche** : V2.
- **Fermer la liste d'un appui à côté** : contraire à la règle des menus et des modales.
- **Réutiliser `BarMenuKind`** : son voile et `CoveredByBarMenu` couvrent aussi la barre du haut, la ligne deviendrait inatteignable.

## 3. Observabilité

- Enregistrement, retrait : `Log.e(TAG, "Sentence could not be added to history", e)` / `"… removed from history"`, sans les mots de l'enfant. Rien d'affiché.
- Lecture : `databases.observe` gère la base perdue puis remplacée.
- Ménage : journal existant (pictos et photos effacés).

## 4. Retries et limites

Aucun réseau, aucun nouvel essai. 10 phrases par utilisateur, 100 utilisateurs au plus.

## 5. Plan de test

JVM :
- dire une phrase l'ajoute en tête ; deux phrases : la plus récente d'abord ;
- redire A parmi A, B, C donne A, C, B ;
- 11 phrases distinctes : la première tombe, 10 restent ;
- même texte, image différente : deux entrées ;
- choisir une phrase la met dans la ligne à la place de la phrase en cours, sans parler ;
- retirer une phrase, les autres restent dans l'ordre ;
- par utilisateur : une phrase dite chez A absente chez B ;
- un DAO qui lève `android.database.SQLException` à l'enregistrement : pas de plantage, la phrase a été dite ;
- suppression de la case d'une photo visée par l'historique (pas par la phrase) : la photo n'est pas rendue à effacer ; non visée : rendue ;
- ménage : photo visée seulement par l'historique gardée (dépôt sur `FakeBoardDao`) ; la preuve SQL est le test instrumenté.

Instrumentés :
- `MigrationTest` 10 → 11 : tables créées, tout le reste intact ;
- `BoardDaoTest` : cascade à la suppression d'un utilisateur et à `replaceAll`, `recordSentence` (dédoublonnage, borne), références d'images (`UNION`) ;
- barre : appui long et action TalkBack ouvrent la liste, même vide ; entrée choisie ; croix ; focus après la croix.
