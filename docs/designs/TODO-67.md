# TODO-67 : bouton « ? », puis partage de la phrase

Décisions de Franck (2026-11-30) :
- **bouton « ? »** : il ajoute un point d'interrogation à la fin de la phrase, pour que la voix la dise en question ;
- **partager la phrase faite, en texte seul** : feuille de partage d'Android (`ACTION_SEND`, `text/plain`), pas d'image des pictos.

Après ce plan et sa revue (`socle:plan-reviewer`, une passe), Franck a coupé l'item en deux : **tranche 1, « ? », livrée maintenant** ; **tranche 2, Partager, reportée** après la fusion de TODO-66 (mode accompagnant) et TODO-68 (applis depuis la barre du bas), qui refont la barre du bas où il doit vivre.

## Constats sur le code (vérifiés)

- **Texte de la phrase** : `sentenceText(sentenceTokens(words))` (`domain/Elision.kt`) est le seul texte, pour la voix (`BoardViewModel.onSpeakMessage`) et pour TalkBack (`MessageBar`, `contentDescription` de la carte). Il joint les mots par une espace ordinaire.
- **Espace avant « ? »** : le vocabulaire met déjà une espace insécable U+00A0 (`strings_vocabulary.xml` : `quoi ?`, `où ?`), et `splitWords` la connaît. On s'aligne : U+00A0 entre le dernier mot et le « ? » (pas U+202F : une seule convention dans l'appli).
- **Parole** : `RecoveringSpeaker` et `AndroidSpeechEngine.speak` passent le texte tel quel à `TextToSpeech.speak` (seule une coupe à la longueur maximale) : le « ? » arrive au moteur. La montée de l'intonation est le fait du moteur : **non vérifiable ici** (pas d'émulateur dans cette session), à écouter sur la tablette.
- **Place dans la barre du haut** : au zoom maximal d'un téléphone (320 dp), dossier et alerte : retour, alerte, ⌫, ✕ laissent 80 dp à la phrase ; un bouton de plus lui en laisserait 24, sous la cible de 48 dp. À 360 dp avec l'accueil, 8 dp.

## Tranche 1 : « ? »

### Choix de Franck

- **Barre du haut, entre la phrase et ⌫** : les boutons d'effacement ne bougent pas. Sur téléphone en portrait, un dossier ne montre plus que Retour (seuil de l'accueil 360 → 416 dp) ; sous 360 dp de barre (zoom maximal), « ? » n'est pas affiché. Révise la décision du 2026-11-07 « barre de l'enfant » (`docs/TODO.md`).
- **« ? » ajoute puis dit toute la phrase** en question. Phrase déjà finie par « ? » (y compris un mot comme « quoi ? ») : rien n'est ajouté, la phrase est redite. Phrase vide : grisé, comme ⌫ et ✕.
- **Un mot à part** dans la barre, sans picto : ⌫ l'enlève comme un mot, il passe la mort du processus comme un mot (`SavedWord`, catégorie et image nulles).

### Contrat

- `domain/Elision.kt` : constante `QUESTION_MARK = "?"` ; `sentenceText` met U+00A0 devant un mot qui vaut `QUESTION_MARK` (une espace ordinaire ailleurs) ; `fun endsWithQuestion(words: List<SentenceWord>): Boolean` (le dernier libellé, blancs de fin retirés, finit par « ? »).
- `BoardViewModel.onAskQuestion()` : phrase vide, rien ; sinon ajoute `SentenceWord(QUESTION_MARK, category = null, picture = null)` si `!endsWithQuestion`, puis `onSpeakMessage()` (interruption, comme toucher la phrase). Le « ? » n'est jamais dit seul. Un mot tapé au clavier et pas encore envoyé reste au clavier, comme quand on touche la phrase.
- `MessageBar` : paramètres `onAskQuestion` et `hasQuestionButton` ; `ChildIconButton` (`ic_question_mark`, chaîne `message_question` « Poser la question ») entre la carte et ⌫, `enabled = hasWords`. Un appui qui rate le bord droit de la phrase tombe sur « ? », qui la dit aussi (en question) : ⌫ rattrape.
- `BoardTopBar` : `BOTH_NAVIGATION_BUTTONS_MIN_BAR_WIDTH` 360 → 416 dp ; borne `QUESTION_BUTTON_MIN_BAR_WIDTH = 360.dp`, calculée en pixels comme `hasHomeButton` ; le lambda `message` devient `RowScope.(hasQuestionButton: Boolean) -> Unit`. Calcul : à 360 dp, barre utile 344 ; retour, alerte, ?, ⌫, ✕ = 5 × 48 + 5 × 8 = 280 : phrase 64 dp. À 416 dp avec l'accueil : 400 − 336 = 64. Sous 360 sans « ? » : 304 − 224 = 80, comme aujourd'hui. Les deux règles dépendent de la largeur seule, jamais de l'état.
- `BoardActions.onAskQuestion`, câblé dans `BoardRoute` sur `viewModel::onAskQuestion`.
- `res/drawable/ic_question_mark.xml` (Material Symbols, comme les autres icônes), chaîne `message_question`.

**Invariants** : 1 et 2 (rien de neuf : ni réseau, ni dépendance) ; 3 (hauteur de la barre inchangée, présence des boutons fonction de la largeur seule, aucune case ne bouge) ; 4 (rien de stocké hors de l'état sauvé existant) ; 5 inchangé.

**Fichiers** : `domain/Elision.kt`, `ui/board/{BoardViewModel,BoardScreen,BoardTopBar,MessageBar}.kt`, `res/drawable/ic_question_mark.xml`, chaînes, `docs/TODO.md` (entrée réduite au partage, décision du 2026-11-07 révisée), tests.

### Envisagé et écarté

- Un état « question » de la phrase au lieu d'un mot « ? » : un mot réutilise ⌫, l'état sauvé et l'affichage.
- U+202F (espace fine insécable) : correcte typographiquement, mais le vocabulaire utilise U+00A0.
- Généraliser à « ! », « : », « ; » : pas demandé.
- Envoyer d'abord le mot en cours de frappe : « toucher la phrase » ne le fait pas non plus ; une seule règle.

### Observabilité

- Rien de neuf qui puisse échouer : le texte passe par `speak` comme la phrase touchée (ses pannes ont déjà leur alerte).
- Intonation du moteur : aucun signal, écoute à la main.

### Plan de test

JVM :
- `ElisionTest` : `sentenceText` met U+00A0 devant « ? » et une espace ordinaire entre les autres mots ; `endsWithQuestion` : vide, « manger », mot « ? », « quoi ? » (U+00A0), libellé suivi de blancs.
- `BoardViewModelTest` : « ? » ajoute un mot et dit `"veux je ?"` en interrompant ; deux fois : un seul « ? », phrase redite ; phrase finie par « quoi ? » : rien ajouté, redite ; phrase vide : rien dit, rien ajouté ; ⌫ enlève le « ? » ; le « ? » passe la mort du processus.

Instrumentés (`BoardScreenLayoutTest`, à lancer après les sessions, émulateur seul ; compilés par `compileDebugAndroidTestKotlin` dans la gate) :
- tests existants qui changent : `aPhoneWithoutZoomKeepsBothNavigationButtonsAndATouchableSentence` (à 360 dp, l'accueil n'est plus là : vérifier Retour, « ? » et la phrase ; nouvelle borne 416 dp avec accueil et « ? ») ; `assertFolderTitleKeepsATarget` (prend `board_home` comme bord gauche à 360 dp) ; les tests qui mesurent `deleteLast.left − alert.right` (« ? » est désormais entre les deux) ;
- nouveaux : au zoom maximal, pas de « ? », phrase ≥ 48 dp ; « ? » appelle sa propre action, grisé sans phrase.

À la main : intonation de « ? » sur la tablette ; TalkBack sur « ? » et sur une phrase finie par « ? ».

## Tranche 2 : Partager la phrase (écartée le 2026-12-01)

**Décision de Franck (2026-12-01)** : pas de partage pour l'instant, trop complexe et trop risqué (voir `docs/TODO.md` § Décisions actées). Même avec des destinataires choisis par l'adulte et sous épinglage, l'appli de messages ouverte laisse l'enfant aller dans d'autres conversations ; Papotons ne peut pas envoyer seul. Le travail sur la barre du bas qui suit (mesures, règles de placement) sert à TODO-70, barre du bas avec menu Plus, décidée le même jour.

Choix de Franck : **bouton de l'enfant**, dans la barre du bas à gauche (hors édition, après Clavier), **masquable par utilisateur** (montré par défaut), sans contrôle des adultes ni désépinglage. La feuille de partage, lancée sans `FLAG_ACTIVITY_NEW_TASK`, s'ouvre dans la tâche épinglée (comme l'appareil photo, `BARRE-BUREAU.md`).

Se code **après la fusion de TODO-66 dans `main`** (pas besoin d'attendre TODO-68), contre la barre intégrée (prénom devenu bouton, Imprimer parti dans les Réglages). TODO-68 appliquera ensuite la mise en page retenue à son bouton Applis.

### Prémisse (2026-12-01)

- `main` (6e4953c) : schéma Room **9** (vitesse 8, thème 9). TODO-66 (`claude/mode-accompagnant-fin-d64422`, en cours de fusion de `main`) ne touche pas la base. TODO-68 (`claude/applis-barre-du-bas-216113`, inachevé, ne compile pas) prend la 10 sur sa branche. Le partage prend **la suivante libre sur `main` au moment du code** : 10 si TODO-68 n'est pas fusionné, 11 sinon. Dans le premier cas, TODO-68 passe à 11, y compris `FIRST_SCHEMA_WITH_PROFILE_APPS` (sinon une copie abîmée en version 10 chercherait `profile_apps`) : à écrire dans l'entrée TODO-68 de `docs/TODO.md` dans le commit du partage.
- `BoardAdultBar.kt` (`main`) : `Layout` à trois enfants (rangée de gauche, onglets, boutons des adultes). Les onglets sont centrés et prennent au plus `largeur − 2 × 120` (120 = Bureau 48 + 8 + Réglages 48 + marge 8 + écart 8). La rangée de gauche commence à 16 dp ; quand les onglets remplissent leur place, elle finit à 112 dp : **96 dp, quelle que soit la largeur de la fenêtre** (téléphone dès 2 écrans aux noms longs, tablette dès 3 ou 4 écrans). Sur `main`, elle porte Clavier (48), le prénom (plafonné à 120 dp × échelle de police) puis le fil d'Ariane (ce qui reste).
- TODO-66 : le prénom devient un `clickable` sur toute la hauteur, `weight(1f, fill = false)`, **sans largeur minimale** : sa cible peut tomber sous 48 dp (40 dp aujourd'hui à 360 dp avec deux écrans) et jusqu'à 0. Son `BoardSharing.kt` partage la grille en PDF (`ic_share`, « Partager la grille »), lance le sélecteur sans nouvelle tâche et appelle `onOtherAppOpened` pour que l'`ON_STOP` ne compte pas comme un départ.
- La barre du bas garde 48 dp d'épaisseur partout (`ADULT_BAR_THICKNESS`) ; les 64 dp du téléphone couché sont ceux de la barre du HAUT (`ChildBarMetrics` compacte), pas de celle-ci.

### Place dans la barre du bas : mesures

Notations : `W` largeur de la barre (fenêtre moins la découpe d'écran, déjà retirée par la `Column` de `BoardScreen` : le seuil se calcule dans la barre, jamais depuis la fenêtre), `k` nombre de boutons de l'enfant (Clavier, Applis, Partager), `G = 56 k + 48` la rangée de gauche au plus serré (chaque bouton 48 + écart 8, puis le prénom-bouton à sa cible minimale de 48). Place des onglets entre la rangée de gauche et les boutons des adultes : `W − 16 − G − 8 − 8 − 104 − 8 = W − 144 − G`.

Un onglet ne rétrécit jamais à 48 dp : `ScreenTabs` est dans un `horizontalScroll` (largeur infinie), chaque onglet prend sa largeur naturelle (`labelLarge` + 2 × 16 dp, entre 48 et 200). « Maison » ≈ 78 dp, « École » ≈ 70, « Accueil » ≈ 82 : **deux onglets ≈ 156 dp**, davantage à police agrandie.

| place des onglets (dp) | 320 (zoom max) | 360 | 384 | 412 | 600 (téléphone couché, le plus étroit) |
|---|---|---|---|---|---|
| aujourd'hui (`main`, centrés) | 80 | 120 | 144 | 172 | 360 |
| k = 1 (Clavier) | 72 | 112 | 136 | 164 | 352 |
| k = 2 (+ Applis) | 16 | 56 | 80 | 108 | 296 |
| k = 3 (+ Partager) | −40 | 0 | 24 | 52 | 240 |

Deux onglets entiers (Maison + École, police normale) : 404 dp avec k = 1, 460 avec k = 2, 516 avec k = 3. **Aujourd'hui déjà, à 360 dp, le second onglet est coupé** (≈ 34 dp visibles). Sans onglets (un seul écran), il faut `W ≥ G + 136` : 352 dp pour k = 3.

Avec la mise en page centrée, la rangée de gauche reste à 96 dp dès que les onglets la remplissent, à toute largeur : Clavier + Applis (104) la dépassent, le prénom tombe à 0, et Partager en plus serait écrasé par la `Row` **même sur une tablette** à beaucoup d'écrans.

Conclusion : (1) le centrage strict doit céder, sinon rien ne tient nulle part ; (2) sur un téléphone tenu droit, les trois boutons, le prénom et les onglets ne tiennent pas ensemble : à 360 dp il ne reste rien, pas même la place d'un déroulant des écrans.

### Mise en page (question à Franck, maquettes en cours)

Variantes dessinées dans un canevas Claude Design (sujet `barre-du-bas`, brief `docs/design/briefs/barre-du-bas.md`) : A (seuils de largeur), B (écrans repliés derrière un déroulant, piste de Franck), C (boutons de l'enfant regroupés), D (B + C). La décision remplacera cette section.

Règles qui valent pour toute variante (revue du plan) :
- **Place calculée, jamais mesurée** : le début des onglets se calcule à partir de `k` (boutons prévus par la largeur et les réglages) : `leftEnd = 16 + 56 k + 48`. Jamais la largeur mesurée ou intrinsèque du prénom ou du fil d'Ariane (qui change à chaque dossier ouvert). La rangée de gauche se mesure APRÈS, avec `maxWidth = début des onglets − 8 − 16`.
- **Borne des deux côtés** : `start = max(leftEnd + 8, min((W − T) / 2, W − 120 − T))` ; sans elle, en édition (k = 0), des onglets centrés passent sous Bureau.
- **Même place en édition qu'en usage** : l'édition réserve le `k` de l'usage pour placer les onglets (ils ne sautent pas en entrant en édition).
- **Apparition dans la même image** : les boutons de l'enfant n'apparaissent qu'une fois la grille ET l'utilisateur lus (sinon Partager arrive une image après et les onglets glissent de 56 dp).
- **Partager avant Applis** : Applis dépend d'un état (l'enfant a au moins une appli) ; placé après, il ne déplace pas Partager.
- **Bornes extrêmes** : sous `G + 136` (écran partagé très étroit), la rangée de gauche est bornée à `W − 120 − 16`, elle ne chevauche jamais Bureau.
- **Ce que la mise à jour déplace** (coût de planification motrice, une fois) : le prénom à 48 dp minimum décale les onglets de 8 dp sur un téléphone ; Partager montré décale de 56 dp les onglets décalés d'une tablette à beaucoup d'écrans. À dire à Franck.

### Contrat

- **Bouton Partager** (`BoardAdultBar`) : après Clavier (et après Applis quand TODO-68 arrivera), dessiné comme Clavier (carte au contour, `CHILD_BUTTON_MIN_WIDTH`, rôle bouton), icône **`ic_send`** (Material Symbols « send », l'avion en papier ; le PDF garde `ic_share`), TalkBack « Partager la phrase ». Présent si : hors édition, grille chargée, option de l'utilisateur ouvert, `W ≥ SHARE_BUTTON_MIN_BAR_WIDTH` (464 dp, calculée en pixels comme les seuils de `BoardTopBar`). Grisé quand la phrase est vide (comme ⌫ et ✕) : sa présence ne dépend pas de la phrase, rien ne bouge quand elle se remplit. Place et seuil : selon la variante retenue (section précédente).
- **Texte partagé** : `BoardViewModel.sharedSentence(): String?`, `sentenceText(sentenceTokens(message.value))`, `null` si la phrase est vide ; même source que `onSpeakMessage` (le « ? » de la tranche 1 garde son U+00A0). Le mot tapé au clavier et pas encore envoyé n'y est pas, comme pour la voix. Jamais lu depuis `state` capturé dans `remember(viewModel) { BoardActions(…) }`.
- **Feuille de partage** : `sentenceShareIntent(text, chooserTitle): Intent` (fonction pure, `ACTION_SEND`, `text/plain`, `EXTRA_TEXT`, enveloppée dans `Intent.createChooser`, sans `FLAG_ACTIVITY_NEW_TASK`), lancée par une seule fonction partagée avec le PDF de TODO-66 (le « sélecteur, puis `onOtherAppOpened`, toast si `ActivityNotFoundException` » de `BoardSharing.kt` est extrait, pas recopié) ; `onOtherAppOpened` : l'`ON_STOP` qui suit n'est pas un départ (KDoc à élargir : il ne sert plus qu'à l'adulte). Aucune appli : toast (texte à part, la phrase et non la grille). Pas de contrôle des adultes, pas de désépinglage. **Appuis répétés** : un appui est ignoré tant que l'appli n'est pas revenue à `RESUMED` après un lancement (garde dans le ViewModel, testée), sinon deux sélecteurs s'empilent.
- **Option par utilisateur** : `profiles.is_share_shown INTEGER NOT NULL DEFAULT 1` (défaut en attente de la question B3 ci-dessous), version N (voir Prémisse), `AutoMigration(N − 1, N)`, `N.json` exporté. `Profile.isShareShown` et `ProfileEntity.isShareShown` en dernier paramètre avec la valeur Kotlin par défaut `true` (en plus de `defaultValue = "1"`, pour ne pas toucher chaque `Profile(…)` des tests et aperçus), `BoardDao.setShareShown`, `BoardRepository.setShareShown` (même forme que `setExitLocked`, compte de lignes vérifié), mapping de `observeProfiles`.
- **Export `.obz`** : `ext_papotons_share_shown`, toujours écrite (comme `ext_papotons_exit_locked`) ; relecture tolérante : `profile.opt(KEY) as? Boolean ?: true` (PAS `booleanOrNull`, qui refuse une valeur non booléenne) : une option de confort ne fait pas refuser toute une restauration.
- **Copie abîmée** : `LATEST_SCHEMA = N` (donc `RECOVERABLE_SCHEMAS`) ; colonne lue par son nom, comme `is_exit_locked` (absente avant N : montré) ; `isShareShown = true` sur un id répété, comme les autres options.
- **Réglages** : dans la section de l'utilisateur ouvert, entre « Thème » et l'interrupteur de sortie (les options de l'enfant avant celle de l'adulte) : interrupteur « Bouton Partager la phrase » (la ligne « Partager » du PDF existe aussi), résumé « Envoie la phrase vers une autre appli (message, mail). Pas sur un téléphone tenu droit : la place manque. » `ProfileFailure.ShareShownNotSaved`, affiché sur l'accueil comme `ExitLockNotSaved`, ajouté à `OPTION_FAILURES` de `ProfilesPage.kt` et à `ProfileFailure.message`.
- **Prénom** : `widthIn(min = CHILD_BUTTON_MIN_WIDTH)` sur le prénom-bouton de TODO-66 (sa cible ne tombe plus sous 48 dp).

**Invariants** : 1 (aucun réseau, aucune dépendance : l'intent part vers une appli choisie par l'utilisateur, rien n'est collecté) ; 2 (parler n'en dépend pas) ; 3 (épaisseur de la barre du bas inchangée ; aucune case ne bouge ; les boutons dépendent de la largeur et des réglages ; les onglets se décalent une fois à la mise à jour, jamais ensuite) ; 4 (migration additive avec défaut, export et récupération à jour, relecture tolérante) ; 5 inchangé.

**Fichiers** : `ui/board/{BoardAdultBar,BoardScreen,BoardViewModel}.kt`, `ui/board/SentenceShare.kt` (intent et lanceur), `domain/Profile.kt`, `data/profile/ProfileEntity.kt`, `data/PapotonsDatabase.kt`, `app/schemas/…/N.json`, `data/board/{BoardDao,BoardRepository}.kt`, `data/backup/{BackupArchive,CorruptedCopyRecovery}.kt`, `ui/settings/{SettingsDialog,ProfilesPage,ProfilesViewModel}.kt` (`ProfileActions` et son câblage dans `BoardScreen`), `ui/board/BoardSharing.kt` (lancement extrait), `res/values/strings_screens.xml` (`settings_screens_explanation` dit « au centre de la barre du bas »), `res/drawable/ic_send.xml`, chaînes, aperçus et faux (`FakeBoardDao`, `Profile(…)` des tests), `docs/TODO.md` (entrée supprimée, décision de la barre du bas), `docs/en-cours.json` (TODO-67 terminé), tests.

Tests existants à réécrire : `BoardScreenLayoutTest.theScreensAreCenteredOnTheBottomBar` (TODO-66) à une largeur fixée où ils restent centrés, plus un cas décalé ; KDoc de `BoardAdultBar` (« Les écrans sont centrés »).

### Envisagé et écarté

- **Option en DataStore** (comme la disposition du clavier) : pas de migration, mais l'option ne suivrait ni l'export ni la restauration, au contraire de « Bloquer la sortie », son voisin dans les Réglages.
- **Présence selon la phrase** (Partager absent tant qu'elle est vide) : un bouton qui apparaît décale le prénom et peut décaler les onglets.
- **Image des pictos** : Franck a choisi le texte seul.
- **Partage depuis le menu des Réglages** (comme le PDF) : Franck veut un bouton de l'enfant.
- **Seuil dépendant du nombre d'écrans** (Partager sur un 360 dp à un seul écran, où il tient) : deux critères au lieu d'un ; la largeur seule suit la règle de « ? ».

### Observabilité

- Aucune appli pour recevoir le texte : `ActivityNotFoundException` attrapée, toast, `Log.w`.
- Écriture de l'option : `ProfileFailure.ShareShownNotSaved` affiché sous l'interrupteur ; l'interrupteur reste sur la valeur lue (source : la base).
- Restauration d'une valeur invalide : montré, sans erreur (option de confort).
- Ce que l'appli choisie fait du texte, et l'épinglage qui la bloquerait : aucun signal, à vérifier à la main.

### Retries et limites

Sans objet : pas de réseau ; un appui de plus rouvre le sélecteur.

### Plan de test

JVM :
- `BoardViewModelTest` : `sharedSentence` rend la phrase (« je veux manger », avec la contraction de l'élision) ; `null` sur une phrase vide ; « ? » avec U+00A0 ; un mot en cours au clavier n'y est pas ; un second appui avant le retour à `RESUMED` est ignoré, accepté après.
- `BackupArchiveTest` : aller-retour avec `false` (deux utilisateurs, un `true` un `false` : une inversion se voit) ; clé absente → montré ; valeur texte → montré.
- `CorruptedCopyRecoveryTest` : colonne lue au schéma N ; schéma N − 1 → montré ; id répété dont la PREMIÈRE ligne est à faux → montré.
- `BoardProfilesTest` : `setShareShown` écrit et `observeProfiles` le rend ; profil inconnu → échec.
- `ProfilesViewModelTest` : échec d'écriture → `ShareShownNotSaved`.
- Placement de la barre : fonction pure `screensStart(barWidth, childButtonCount, screensWidth)` (`max(leftEnd + 8, min((W − T) / 2, W − 120 − T))`), testée avec des largeurs asymétriques, k = 0 et T proche du maximum ; casser chaque borne fait rougir.

Instrumentés (compilés par `compileDebugAndroidTestKotlin`, lancés plus tard sur l'émulateur) :
- `MigrationTest` : N − 1 → N garde tout, avec un utilisateur à `is_exit_locked = 0` qui le garde et `is_share_shown = 1`.
- `BoardAdultBarTest` : de part et d'autre du seuil retenu (absent / présent) ; 360 dp, deux écrans, Clavier : prénom ≥ 48 dp, onglet ouvert entier, aucun chevauchement, rangée défilable ; bornes des onglets identiques avant et après un long fil d'Ariane, une phrase qui se remplit, le clavier ouvert, et entre édition et usage ; tablette à six écrans : Clavier et Partager entiers ; option décochée : absent ; phrase vide : grisé ; édition : absent.
- `SentenceShareTest` : `ACTION_CHOOSER` qui enveloppe un `ACTION_SEND` `text/plain` avec `EXTRA_TEXT`, sans `FLAG_ACTIVITY_NEW_TASK`.
- `SettingsDialogTest` : l'interrupteur reflète l'option et appelle l'action avec l'id du bon utilisateur.

À la main, **seulement avec un build de `main` après fusion** (une version N de branche rattrapée par une autre N sur `main` ne s'ouvre plus, seule la désinstallation en sort : perte des grilles), tablette épinglée et non épinglée : partage vers Messages, Gmail, WhatsApp (une appli qui s'ouvre dans sa propre tâche est-elle bloquée par l'épinglage ?) ; retour dans Papotons ; TalkBack sur le bouton grisé et actif.

### Revue du plan (2026-12-01)

`socle:plan-reviewer`, une passe : verdict « à réviser », trois bloquants et six importants, tous intégrés ci-dessus sauf ceux qui attendent Franck.
- B1 (onglets supposés à 48 dp) : tableau refait avec des largeurs réelles ; la « garantie deux onglets dès 360 dp » était fausse, elle a disparu.
- B2 (onglets qui bougeraient à chaque dossier ouvert) : place calculée d'après `k`, jamais mesurée.
- **B3, question à Franck** : Partager montré par défaut ouvre, sous épinglage et sans contrôle, Messages, Gmail ou WhatsApp à un enfant dont la sortie est protégée (cochée par défaut, et la décision « applis » dit qu'une appli ne s'ouvre que choisie par l'adulte et pour un temps). La rangée de partage direct propose les contacts de l'adulte : un appui imprécis envoie la phrase à quelqu'un. Pistes : (a) caché par défaut pour les utilisateurs existants, montré pour les nouveaux ; (b) absent quand la sortie est protégée ; (c) accepté tel quel, écrit dans les Décisions actées.
- I1 à I6 : borne de droite, même place en édition, apparition dans la même image, Partager avant Applis, ordre d'intégration et schéma de TODO-68, essai sur appareil après fusion seulement, garde contre les appuis répétés.
- Mineurs : relecture tolérante de l'export, test de copie abîmée asymétrique, valeur Kotlin par défaut, lancement extrait de `BoardSharing.kt`, libellé « Bouton Partager la phrase ».
