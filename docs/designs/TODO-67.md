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

## Tranche 2 : Partager (reportée)

Choix de Franck : **bouton de l'enfant**, dans la barre du bas à gauche (hors édition, après Clavier), **masquable par utilisateur** (montré par défaut), sans contrôle des adultes ni désépinglage. La feuille de partage, lancée sans `FLAG_ACTIVITY_NEW_TASK`, s'ouvre dans la tâche épinglée (comme l'appareil photo, `BARRE-BUREAU.md`).

À reprendre contre la barre intégrée, avec ce que la revue du plan a établi :
- **Place** : après TODO-66 et TODO-68, la gauche de la barre porte Clavier, Applis, le prénom devenu bouton ; Imprimer part dans les Réglages. Sur 360 dp avec deux écrans, la rangée de gauche a 96 dp utiles (onglets centrés de 120 dp au plus) : Clavier + Applis la dépassent déjà. Partager demande d'abord de redessiner cette rangée (priorités, onglets décentrés, ou autre place). Un test doit borner la largeur du prénom.
- **Base** : option `profiles.is_share_shown` (défaut 1) à la version libre suivante à l'intégration (vitesse 8, thème 9, TODO-68 10), `AutoMigration(N − 1, N)`. Aucune installation sur un appareil réel avant l'intégration (deux `8.json` différents : plantage au lancement). Monter `RECOVERABLE_SCHEMAS` (`CorruptedCopyRecovery.kt`) comme l'avait fait la voix, sinon une copie abîmée au nouveau schéma n'est plus relue ; remettre `isShareShown = true` sur un id répété.
- **Export** : `ext_papotons_share_shown`, relecture tolérante (valeur non booléenne : montré), pour ne pas refuser toute une restauration pour une option de confort.
- **Texte partagé** : fourni par le ViewModel (`message.value`, même source que `onSpeakMessage`), jamais capturé depuis `state` dans `remember(viewModel) { BoardActions(…) }` (il serait celui de la première composition).
- **Réglages** : section « Pour %1$s » ; `ProfileFailure` est dans `ProfilesViewModel.kt` ; `ProfilesPage.kt` filtre les échecs de l'accueil.
- **Icône** : TODO-66 partage aussi la grille (PDF) depuis les Réglages : deux « Partager » à distinguer.
- **Tests** : intent (`text/plain`, `EXTRA_TEXT`, sans nouvelle tâche) construit par une fonction testée ; échec d'écriture de l'option ; `compileDebugAndroidTestKotlin` dans la gate (`Profile` n'a pas de valeurs par défaut).
