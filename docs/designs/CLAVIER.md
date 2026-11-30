# Clavier de l'enfant

Demande de Franck (2026-11-30) : « avoir accès à un clavier virtuel avec les lettres, une ligne de chiffres, et la possibilité de switcher entre AZERTY et ordre alphabétique. Avec appui long pour les accents (et ç,...) ». Puis : « Le bouton de lancement de ce clavier doit être dans la barre en bas ».

Tranché par Franck le 2026-11-30 :
- le choix AZERTY ou alphabétique est **une touche du clavier lui-même**, à portée de l'enfant ; le dernier choix est retenu par utilisateur ;
- une lettre touchée **ne se dit pas** : seul le mot se dit, quand il entre dans la phrase.

## 1. Contrat et fichiers touchés

### Ce que voit l'enfant

- **Bouton Clavier** dans la barre du bas (`BoardAdultBar`), au bout gauche, devant le prénom, loin de Bureau et de la roue dentée (à droite) : une carte au contour visible de 48 dp, comme un onglet d'écran (`ScreenTabs`), icône clavier. Pleine (couleur primaire) quand le clavier est ouvert, avec contour sinon. Un appui ouvre le clavier, un second le referme. Description TalkBack : « Ouvrir le clavier » ou « Fermer le clavier ». Absent en édition et tant que la première grille n'est pas chargée : le bouton Imprimer de la branche impression (`docs/designs/IMPRESSION.md`, en cours) prend la même place devant le prénom, en édition seulement ; les deux ne s'affichent jamais ensemble. Même forme que lui : une `Row` (bouton facultatif, puis prénom en `weight(1f, fill = false)`) comme premier enfant du `Layout`, qui ne change pas ; le prénom se coupe pour leur laisser la place (sur un téléphone de 360 dp avec des onglets, il passe d'environ 96 à 40 dp). Les écrans restent centrés : le côté droit (Bureau, roue dentée) réserve 120 dp de chaque côté, le bouton et son écart n'en prennent que 56.
- **Le clavier prend la place de la grille**, comme la page des formes d'un verbe (`BoardContent`). La barre du haut reste : la phrase, « Effacer le dernier mot », « Tout effacer », et « Retour » (plus « Accueil » si la largeur le permet), puisque `canGoBack` devient vrai clavier ouvert. Aucune case ne bouge (invariant 3) : la grille n'est que cachée, et revient à l'identique.
- **Six rangées de même hauteur, sur dix colonnes de même largeur**, de gauche à droite (forcé, comme la grille) :
  1. le mot en cours, sur toute la largeur (texte seul, pas une cible ; coupé au début s'il est trop long, la fin reste lisible) ;
  2. les chiffres `1 2 3 4 5 6 7 8 9 0`, ou les variantes d'une lettre après un appui long (voir plus bas) ;
  3. à 5. les lettres, en minuscules :
     - AZERTY : `a z e r t y u i o p` / `q s d f g h j k l m` / `w x c v b n ' -` ;
     - alphabétique : `a b c d e f g h i j` / `k l m n o p q r s t` / `u v w x y z ' -` ;
     la troisième rangée de lettres a 8 touches, centrées (une colonne vide de chaque côté) : les deux dispositions ont exactement la même géométrie, seule l'étiquette des touches change ;
  6. la rangée d'action : `ABC` (ou `AZERTY`) sur 2 colonnes, `espace` sur 4, `effacer une lettre` sur 2, `valider` sur 2.
- **Les touches** sont des cartes au contour visible (`BoardCardShape`, `BOARD_CARD_BORDER_WIDTH`), à `CELL_SPACING` l'une de l'autre comme les cases, toute la carte est la cible. Le texte s'adapte à la touche (`CellLabel`, la taille adaptative des cases) : police agrandie, petit écran ou rangée basse, la lettre rapetisse au lieu d'être coupée.
- **Saisie** :
  - une lettre, un chiffre, `'` ou `-` s'ajoute au mot en cours, sans parler ;
  - `effacer une lettre` retire le dernier caractère du mot en cours (désactivée si le mot est vide ; le mot déjà entré dans la phrase s'efface par le bouton de la phrase) ;
  - `espace` : le mot en cours entre dans la phrase (et se dit), le clavier reste ouvert pour le mot suivant ;
  - `valider` : pareil, puis le clavier se referme sur la grille (comme une forme choisie dans la page des formes) ;
  - `espace` et `valider` sont désactivées tant que le mot n'a ni lettre ni chiffre (un `'` ou un `-` seul n'entre pas dans la phrase).
- **Où vit le mot en cours** : dans `BoardViewModel` (`keyboard: KeyboardInput?`, `null` : clavier fermé), la page n'a pas d'état : chaque touche lui arrive comme une transformation du mot (`onKeyboardInput { it.type(key) }`), pour que deux appuis avant la recomposition s'appliquent tous les deux. Gardé à la rotation, vidé à chaque fermeture (`closePages`), perdu avec le processus, jamais écrit dans le `SavedStateHandle` : une entrée de `rememberSaveable` jamais relue survivait à la fermeture et ressortait après la mort du processus, chez un autre utilisateur si on en avait changé.
- **Appui long, accents** : sur une lettre qui en a, il **écrit la lettre** (comme un appui simple) **et** remplace la rangée des chiffres par la lettre puis ses variantes, et une touche « Fermer » au bout. Variantes : `a` : à â æ ; `c` : ç ; `e` : é è ê ë ; `i` : î ï ; `o` : ô œ ; `u` : ù û ü ; `y` : ÿ. Rien à faire glisser ni à tenir : l'enfant touche ensuite une variante, qui **remplace** la lettre écrite et rend les chiffres. Un appui qui dure trop, fréquent au geste imprécis, écrit donc la lettre voulue (la rangée des variantes s'ignore) : une voyelle ne demande jamais deux cibles. Toucher n'importe quelle autre touche, `effacer`, ou « Fermer », rend les chiffres (la touche touchée agit normalement). Une touche sans variante n'a pas d'appui long (comme une case qui n'est pas un verbe) : tenue, elle s'écrit comme un appui simple, et le contacteur l'active sans passer par son menu d'actions. La lettre dont les variantes s'affichent le dit à TalkBack par son état (« accents affichés au-dessus ») : c'est elle qui garde le focus, une rangée qui apparaît ailleurs ne s'annonce pas. Lien avec G7 de `GRAMMAIRE.md` (appui long désactivable par utilisateur) : si l'appui long devient désactivable, les accents perdent leur seul chemin ; à revoir alors.
- **Bascule** `ABC` / `AZERTY` : change l'étiquette des touches, rien d'autre (même géométrie). Le mot en cours reste. Retenue par utilisateur ; un nouvel utilisateur commence en AZERTY.
- **Fermer le clavier** : partout où la page des formes se ferme, plus le bouton Clavier et `valider` : « Retour » (ou retour arrière, même à l'accueil : `canGoBack` compte le clavier), « Accueil », un onglet d'écran (même celui de l'écran affiché), l'entrée en édition, un changement d'utilisateur, des grilles remplacées, et toute pile changée (une grille affichée supprimée depuis les Réglages). Le mot en cours non validé est abandonné.
- **Clavier et page des formes** : jamais ensemble. Ouvrir le clavier ferme la page des formes ; un appui long sur une case, clavier ouvert, ne fait rien (la grille est cachée, mais un appui parti juste avant ne doit pas l'ouvrir dessous).

### Ce que devient un mot tapé

`SentenceWord(label = mot, category = null, picture = null)`, ajouté comme un mot de la grille par le chemin existant (`BoardViewModel.say`) : il se dit tout de suite (`speaker.speak(label, interrupt = false)`, réglages de parole actuels), entre dans la phrase sans image, survit à la mort du processus (`SavedWord`, champs déjà nullables) et se dit avec la phrase. Élisions (`sentenceTokens`) : un « je » tapé s'élide devant un verbe conjugué de la grille (« je » + case « aime » donne « j'aime ») ; un mot tapé n'a pas de catégorie, donc jamais verbe : « je » devant un mot tapé reste tel quel. C'est la règle actuelle pour un mot qui n'est pas un verbe ; l'enfant qui veut « j'aime » tapé peut écrire `j'aime` d'un bloc.

### Accessibilité

- Chaque touche : `Role.Button`, description = son caractère, sauf celles que la voix lit mal ou comme une autre (`'` : « apostrophe », `-` : « trait d'union », « é » : « e accent aigu », « œ » : « e dans l'o »…, chaînes de ressource), action d'appui long nommée « voir les accents » sur une lettre qui en a et sur elle seule (TalkBack : double appui maintenu, ou menu des actions ; contacteur : action d'appui long).
- Touches d'action : « Passer en ABC, ordre alphabétique » / « Passer en AZERTY » (le nom lu contient l'étiquette, pour la commande vocale), « Espace », « Effacer une lettre », « Valider le mot » ; la touche « Fermer » des variantes : « Fermer les accents ».
- Le mot en cours : lu « Mot en cours : … » (ou « Mot en cours : vide »), titre de volet « Clavier » sur la page.

### Orientation et tailles d'écran

Les rangées et colonnes se partagent la place de la grille par poids, comme `CommunicationGrid`. Barre du haut 104 dp, barre du bas 48 dp, marge 8 dp, écart 8 dp :
- tablette 10 pouces couchée (1280 × 800 dp) : touches d'environ 119 × 95 dp ;
- tablette debout : environ 72 × 180 dp ;
- téléphone debout (360 dp de large) : environ 27 dp de large (plus étroites que les cases de la grille standard, 42 dp), hautes ;
- téléphone couché : environ 27 dp de haut.
Dix colonnes sont le prix d'AZERTY ; sur téléphone, c'est le compromis de la grille standard en plus étroit. À juger par Franck sur appareil. Police agrandie : `CellLabel` sans marge (la marge de `CellFace` n'est pas reprise) rapetisse la lettre jusqu'à son plancher ; à 200 %, une ligne fait environ 18 dp, qui tient dans 27 dp. Le mot en cours n'utilise pas `CellLabel` (centré, coupé à la fin) : `Text` sur une ligne, `TextOverflow.StartEllipsis`, la dernière lettre tapée reste visible. Sa taille est celle de `headlineMedium`, réduite à la hauteur de sa rangée (téléphone couché, police agrandie) : la taille adaptative ne voit pas un texte trop haut quand il porte une ellipse.

### Fichiers

| Fichier | Changement |
|---|---|
| `domain/Keyboard.kt` (nouveau) | `KeyboardLayout` (AZERTY, ALPHABETICAL) et leurs rangées, `ACCENT_VARIANTS`, `KeyboardInput` (mot en cours, variantes ouvertes) et ses transitions pures |
| `data/keyboard/KeyboardLayoutStore.kt` (nouveau) | La disposition retenue par utilisateur, dans les préférences (`DataStore<Preferences>`, clé `keyboard_layout_<id>`) |
| `ui/board/KeyboardViewModel.kt` (nouveau) | La disposition de l'utilisateur ouvert (`BoardRepository.openProfileId`) et sa bascule |
| `ui/board/KeyboardPage.kt` (nouveau) | Le clavier en Compose, à la place de la grille, sans état : il rend le mot du ViewModel et lui renvoie chaque touche |
| `ui/board/BoardAdultBar.kt` | Le bouton Clavier devant le prénom, hors édition |
| `docs/TODO.md` | Décision actée : le bouton Clavier dans la barre du bas, la bascule sur le clavier |
| `ui/board/BoardUiState.kt` | `keyboard` (le mot en cours, `null` : fermé), `isKeyboardOpen`, `canGoBack` le compte |
| `ui/board/BoardViewModel.kt` | le mot en cours, `onKeyboardClick`, `onKeyboardInput`, `onTypedWord` (lit son propre mot), fermeture aux mêmes endroits que la page des formes |
| `ui/board/BoardScreen.kt` | Actions, branche `BoardContent`, passage de la disposition |
| `res/drawable/ic_keyboard.xml` (nouveau), `res/values/strings_keyboard.xml` (nouveau) | Icône Material (Apache 2.0) et chaînes |
| tests JVM : `domain/KeyboardTest.kt`, `data/keyboard/KeyboardLayoutStoreTest.kt`, `ui/board/KeyboardViewModelTest.kt`, `ui/board/BoardViewModelTest.kt`, `ui/board/ProfileSwitchTest.kt` | Voir § 5 |
| test instrumenté : `ui/board/BoardScreenLayoutTest.kt` | Le clavier ne déplace aucune case, le bouton reste loin des onglets et absent en édition, un mot accentué arrive dans la phrase |

`BoardViewModel.kt`, `BoardScreen.kt` et `BoardViewModelTest.kt` portent aussi le travail non commité d'autres sessions dans la copie principale, et les branches `boutons-applis`, `dossier-partage`, `voix-utilisateur` et `impression-grille` touchent `BoardViewModel.kt`, `BoardScreen.kt`, `BoardAdultBar.kt` ou `BoardScreenLayoutTest.kt` : le diff y reste de quelques lignes, à côté des lignes de la page des formes. Avec `impression-grille`, la `Row` du premier enfant de la barre se fusionne à la main (deux boutons facultatifs exclusifs).

### Invariants

- 1 (zéro réseau) : rien de neuf sur le réseau, aucune dépendance.
- 2 (parler sans réseau) : le mot tapé passe par la même voix locale.
- 3 (une case ne bouge pas) : la grille est cachée, pas redessinée ; la barre du bas garde son épaisseur (le bouton fait 48 dp, l'épaisseur de la barre) ; les écrans restent centrés. Test instrumenté.
- 4 (données) : aucune migration ; la disposition est une préférence, gardée par la sauvegarde Android comme l'utilisateur ouvert, pas dans le `.obz` (ce n'est pas une grille).
- Effets acceptés de la clé par id (`keyboard_layout_<id>`) : après la restauration d'un `.obz`, une base remplacée ou un id d'utilisateur réutilisé, la disposition est celle qu'avait l'id avant ; la clé d'un utilisateur supprimé reste. Pourquoi c'est acceptable : la bascule est une touche visible à portée de l'enfant, qui la remet d'un appui, et aucune grille n'en dépend. Une colonne Room (comme `isExitLocked`) ferait une troisième migration en parallèle des branches voix et applis, et changerait le format de la sauvegarde : à reprendre si Franck veut la disposition dans le `.obz`.

## 2. Envisagé et écarté

- **Le clavier du système (IME)** : petites touches, sans contour, différent d'un appareil à l'autre, propose de la saisie prédictive et un dictionnaire qui apprend (collecte possible par un clavier tiers, invariant 1), et ne se pilote pas pareil au contacteur. Écarté (demande de Franck : clavier de l'appli).
- **Choix de la disposition dans les Réglages, en base** : tranché par Franck pour une touche du clavier. Pas de colonne Room, donc pas de troisième migration en parallèle des branches voix et applis.
- **La disposition sans mémoire (toujours AZERTY à l'ouverture)** : Franck veut le dernier choix retenu par utilisateur.
- **Une page « par-dessus » générique (type scellé formes ou clavier)** : deux pages seulement, et la page des formes est touchée par d'autres sessions ; un drapeau à côté de `verbForms` suffit. À refaire si une troisième page arrive.
- **Variantes dans une bulle au-dessus de la touche (comme les claviers de téléphone, en glissant le doigt)** : demande un geste tenu et précis, une bulle qui couvre des touches et se ferme en touchant à côté. La rangée des chiffres remplacée ne couvre rien et se pilote au contacteur.
- **Majuscules, ponctuation, emoji, prédiction de mots** : reporté (rien de demandé, la voix ne dépend pas de la casse).
- **Lettre dite à chaque appui** : écarté par Franck.
- **Mot en cours affiché dans la phrase (en grisé)** : la phrase se dit au toucher ; un mot provisoire dedans brouille ce qui sera dit. Il reste sur le clavier.
- **Mot en cours gardé à la fermeture** : abandonné, comme une page des formes refermée sans choix. KISS.
- **Longueur maximale du mot** : aucune ; l'affichage montre la fin. Rien d'observé qui la justifie.
- **Double appui sur `valider`** (en bas à droite) : le second appui tombe sur la case du bas à droite, revenue. Même défaut que la page des formes ; relève de l'anti-rebond (IDEE-6), pas de ce plan.
- **Contractions de la grammaire (G1, à venir)** : calculées sur les libellés, elles s'appliqueront aux mots tapés. Voulu.
- **Une rangée d'action de touches à largeur égale** : `espace` plus large est la forme attendue de tout clavier.

## 3. Observabilité

- Lecture de la disposition qui échoue (`IOException` du DataStore) : AZERTY, `Log.e` avec l'exception, et le flux réessaie (même forme que `PreferencesResetRepository.isReset`) ; le clavier marche toujours.
- Écriture de la bascule qui échoue (disque plein) : `Log.e` avec l'exception ; la disposition affichée ne change pas (l'enfant voit que rien n'a basculé, l'adulte trouve la trace). Rien d'autre à signaler : aucune donnée perdue.
- Aucun libellé tapé dans les journaux (ce sont les mots de l'utilisateur, comme `onCellLongClick`).

## 4. Retries et limites

Sans objet : ni réseau ni service externe. Le réessai de la lecture des préférences suit `PreferencesResetRepository` (10 s).

## 5. Plan de test

JVM :
- `KeyboardTest`
  - les deux dispositions ont la même géométrie (mêmes tailles de rangées, mêmes colonnes vides) et contiennent les 26 lettres une fois chacune, plus `'` et `-` : attrape une lettre oubliée ou doublée, et une bascule qui déplacerait une touche d'action ;
  - les trois rangées AZERTY en entier, l'ordre alphabétique, `'` et `-` au bout de la dernière rangée ;
  - `KeyNamesTest` : chaque variante accentuée, `'` et `-` ont un nom lu, et seulement eux ;
  - les variantes couvrent toutes les lettres accentuées du français (à â æ ç é è ê ë î ï ô œ ù û ü ÿ), chaque variante sous sa lettre de base (décomposition Unicode, æ et œ à part), la lettre de base en premier de sa rangée : attrape un `ç` oublié ou un `é` rangé sous `a` ;
  - saisie : `type` ajoute, `deleteLast` retire un seul caractère (« ab » donne « a »), `word` rend le mot sans espaces autour, et rien pour un mot sans lettre ni chiffre ;
  - appui long : il écrit la lettre et ouvre ses variantes ; une variante remplace la lettre ; une lettre sans variante est seulement écrite ; une touche, effacer ou fermer ramène les chiffres.
- `KeyboardLayoutStoreTest` (sur `FakePreferences`) : utilisateur 1 en alphabétique, utilisateur 2 resté en AZERTY (données asymétriques : une clé non indexée par utilisateur échoue) ; lecture en échec : AZERTY, puis la disposition choisie revient au réessai ; écriture en échec : la disposition déjà choisie reste, rien ne lève.
- `KeyboardViewModelTest` : utilisateur 1 en ABC, utilisateur 2 en AZERTY ; changer d'utilisateur fait suivre la disposition ; la bascule écrit pour l'utilisateur ouvert seulement, une cible explicite (deux appuis rapides ne basculent pas deux fois sur un état lu en retard).
- `BoardViewModelTest` :
  - un mot tapé entre dans la phrase sans image ni catégorie, et se dit ; `valider` le fait aussi et ferme le clavier ;
  - « je » tapé puis case verbe « ai » donne « j'ai », mais « je » puis « aime » tapés restent deux mots (élision commune, seulement devant un verbe) ;
  - le bouton ouvre puis ferme ; il ferme la page des formes ; un appui long clavier ouvert n'ouvre rien ;
  - une voie de fermeture par test : retour (à l'accueil `canGoBack` est vrai, depuis un dossier la pile reste), accueil, onglet de l'écran affiché, édition (et en édition le bouton n'ouvre rien), changement d'utilisateur, restauration, grille disparue (dossier supprimé, accueil vidé qui revient avec le même id).

Instrumenté (`BoardScreenLayoutTest`, sur l'émulateur seul) :
- les écrans restent centrés avec le bouton Clavier présent (test existant, inchangé, qui doit rester vert) ;
- ouvrir le clavier puis le refermer : la case « Manger » revient aux mêmes bornes ;
- le bouton Clavier est absent en édition ;
- le bouton Clavier garde 48 dp et reste à un écart de cible du premier onglet, à 360 dp, police ×2, avec beaucoup d'écrans et un long prénom ;
- « c », « a », « f », appui long sur « e » (qui dit « accents affichés »), « e accent aigu » : le mot lu est « café », valider l'envoie une fois en fermant ; la bascule envoie la disposition affichée ; espace envoie le mot sans fermer, vide la saisie et se désactive ; effacer retire une lettre et se désactive sur un mot vide ; fermer les accents ramène les chiffres.

La fin visible d'un long mot (`StartEllipsis`) n'a pas de test : le mot n'expose à TalkBack que sa description, pas sa mise en page. Elle se vérifie à l'essai.

Essai visuel à faire sur la tablette de Franck : taille des touches couchée et debout, appui long pour les accents, police agrandie, la fin d'un long mot visible, TalkBack.
