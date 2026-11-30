# FIL-ARIANE : savoir où l'on est dans les dossiers

Demande de Franck (2026-11-30) : « ajouter un fil d'ariane lorsqu'on est dans un dossier/sous-dossier, pour ne pas perdre... le fil ».

Choix de Franck (2026-11-30) :
- parmi trois maquettes, **barre des adultes, fil informatif**. Écartés : le même fil touchable (une cible par niveau, près de Bureau et des Réglages, doublon de Retour et Accueil), et un fil touchable dans la barre de l'enfant à la place de Retour et Accueil (la phrase perd de la largeur à chaque niveau, et là où était Retour on toucherait Accueil) ;
- après revue du plan, **prénom puis fil, deux éléments** : le prénom reste à part, car le mode accompagnant (TODO-66) en fait un bouton. Accepté : sur un téléphone à plusieurs écrans, le fil n'a pas de place (sans largeur, il n'est pas lu non plus par TalkBack ; le titre de volet donne toujours le nom de la grille) ;
- **TalkBack annonce toujours la grille par son seul nom** (« Fruits ») : le chemin se lit sur le fil.

## Contrat

En bas à gauche, après le prénom :

```
Tablette :                [⌨] 👤 Léo › Accueil › Manger › Fruits   [Maison][École]   [Bureau][⚙]
Téléphone, un écran :     [⌨] 👤 Léo › …anger › Fruits           [Bureau][⚙]
Téléphone, deux écrans :  [⌨] 👤…  [Maison][École]  [Bureau][⚙]     (fil sans place)
```

- Le fil part de l'écran (le bas de la pile), passe par chaque dossier ouvert, jusqu'à la grille affichée. Toujours montré, accueil compris (« › Accueil ») : la zone garde la même forme d'un niveau à l'autre, et avec un seul écran (pas d'onglets) elle dit lequel est ouvert. Grille pas encore lue : rien.
- Une ligne, coupée par le début quand elle est trop longue (`TextOverflow.StartEllipsis`, `softWrap = false`, comme `KeyboardPage`) : c'est la grille affichée qu'on cherche. Un saut de ligne dans un nom (sauvegarde importée) devient une espace.
- Le séparateur « › » ouvre le fil quand le prénom est là, sans espace devant (l'écart de la `Row` en tient lieu, ressource à part) ; prénom pas encore lu : le fil commence par l'écran.
- Partage de la largeur : le prénom passe d'abord, jusqu'à `PROFILE_NAME_MAX_WIDTH` (120 dp à police normale, qui grandit avec elle ; au-delà il se coupe à la fin, comme aujourd'hui) ; le fil prend le reste (`weight(1f, fill = false)`). Sans plafond, un prénom long ne laisserait rien au fil ; avec deux poids, un prénom court gaspillerait sa part. Le prénom n'ayant plus de poids, tout bouton de cette `Row` se déclare avant lui (TODO-68 : le bouton Applis aussi), sinon il serait mesuré après lui.
- Rien à toucher : aucune cible ajoutée. La barre garde son épaisseur (`ADULT_BAR_THICKNESS`), les onglets restent centrés sur la barre (leur place ne dépend pas de la zone de gauche, mesurée après eux), les boutons de droite ne bougent pas.
- Pendant le clavier ou la page des formes d'un verbe : le fil de la grille d'en dessous (la pile ne change pas). En édition : même fil ; le bandeau d'édition garde son titre de dossier.
- Un dossier ou un écran renommé : le fil suit, lu en base.
- TalkBack : le prénom garde son arrêt et sa description (« Utilisateur ouvert : Léo ») ; le fil est un second arrêt, « Grille ouverte : Accueil, Manger, Fruits », par `clearAndSetSemantics` : son texte n'est pas un nœud de texte (sinon `onNodeWithText("Accueil")` trouverait le fil en plus de l'onglet). Le titre de volet de la grille ne change pas.
- Admis : au changement d'utilisateur, le prénom (lu à part) peut précéder d'un instant le fil du nouvel utilisateur.

## Fichiers touchés

- `data/board/BoardDao.kt` : `observeBoards(boardIds)`, `Flow<List<BoardEntity>>`, comme `observeScreensOfOwner`.
- `data/board/BoardRepository.kt` : `observeBoardNames(boardIds): Flow<Map<Long, String>>`, par `databases.observe`.
- `ui/board/BoardUiState.kt` : `DisplayedBoard.ancestors: ImmutableList<String>` (noms de la pile sauf la grille affichée, de l'écran au dossier parent), défaut vide, et `path` = `ancestors + name`. Un `copy(name = …)` reste cohérent.
- `ui/board/BoardViewModel.kt` : `displayedBoard` combine aussi les noms des ancêtres (`stack.dropLast(1)` ; `flowOf(emptyMap())` à l'accueil ; `distinctUntilChanged` comme ses voisins), dans la même émission que la grille : jamais une grille sans son fil, jamais un fil d'une autre pile. Supprimer la grille affichée ne change pas cette carte : `display(null, …)` et ses effets (dépilage, éditeur du dossier perdu) ne repassent pas une fois de plus. Un ancêtre introuvable est sauté. Ids dédoublonnés avant la requête : un dossier qui renvoie à l'accueil (`.obz` importé) empile sans fin, et Room lie un paramètre par élément (999 au plus avant l'API 31).
- `ui/board/BoardAdultBar.kt` : paramètre `boardPath`, composable `BoardPath` après `ProfileName` (appel de `ProfileName` : `widthIn(max)` au lieu du poids), fonction pure `singleLine` (un nom sur une ligne, pour le texte affiché comme pour TalkBack).
- `ui/board/BoardScreen.kt` : passe `board?.path` à la barre.
- `res/values/strings_settings.xml` : séparateur affiché (`" › "`, entre guillemets pour garder les espaces), ouverture après le prénom (`"› "`), séparateur lu, description du fil.
- Tests : `FakeBoardDao` (`observeBoards`, `areReadsHeld` respecté), `BoardViewModelTest`, `BoardPathTextTest` (JVM), `BoardDaoTest` et `BoardAdultBarTest` (instrumentés, compilés seulement ici).

Non touchés : `BoardTopBar`, `MessageBar`, `ChildButton`, `CellFace`, `CommunicationGrid`, `VerbFormsGrid`, `BoardScreenLayoutTest` (session « téléphone couché ») ; ses tests du prénom (`adult_bar_profile_description`) et du titre de volet restent verts, rien ne change pour eux. La barre des adultes ne dépend pas de `childBarMetrics()` : 48 dp en fenêtre basse aussi.

Fusions à prévoir : `BoardAdultBar.kt` est aussi modifié par TODO-66 (prénom bouton, icône clé, couleurs) et TODO-68 (bouton Applis dans la même `Row`) ; ici, seul l'appel de `ProfileName` change dans la `Row`, et le fil s'ajoute après lui. `BoardViewModel.kt`, `BoardDao.kt`, `BoardRepository.kt`, `FakeBoardDao.kt` sont modifiés par la session vitesse et thème, dans d'autres zones (imports à fusionner).

## Invariants

- **3** : le fil vit dans une barre d'épaisseur fixe, sur une ligne, sans cible. Ni la barre du haut ni la grille ne changent ; les onglets et les boutons de la barre sont placés sans regarder la zone de gauche.
- **1, 2, 4** : rien de réseau, rien de stocké, aucune migration (une requête de lecture).

## Envisagé et écarté

- Un seul texte « Léo › Accueil › … » : le prénom devient un bouton avec TODO-66, il doit rester un élément à part.
- Noms tirés des cases touchées au lieu de la base : faux après une restauration de pile et pour un écran.
- `observeBoard` par niveau : relirait toutes les cases de chaque grille pour un nom.
- Requête multimap Room (`@MapColumn`) : aucune dans le projet ; une liste d'entités, comme `observeScreensOfOwner`, et `associate` dans le dépôt.
- Titre de volet avec tout le chemin : verbeux à chaque dossier (Franck).
- Fil caché à l'accueil : la zone changerait de forme, et l'écran ouvert ne serait dit nulle part avec un seul écran.

## Observabilité

Lecture en base et rendu : un ancêtre introuvable est sauté et journalisé (`Log.w`, son id et la pile) ; la grille manquante l'est déjà par `display()`.

## Plan de test

- `BoardViewModelTest` (JVM), données à trois noms distincts :
  - accueil → « A » → « B » : `path` = `home, second, third` ; `onBack` : `home, second` ; `onHome` : `home`. Attrape un chemin à l'envers, un niveau oublié, un fil resté à l'ancienne pile.
  - un ancêtre renommé pendant qu'on est dans le sous-dossier : le fil suit. Attrape un fil figé à l'ouverture (renommer la grille affichée ne le prouverait pas : `observeBoard` réémet déjà son nom).
  - chaque grille émise pendant accueil → A → B → retour porte le fil de sa propre pile (enregistrement de chaque `DisplayedBoard`, comme le test des onglets). Attrape un fil calculé dans un flux à part, arrivé avant ou après sa grille.
  - pile restaurée avec un ancêtre introuvable (accueil, 99, 3) : `home, third`. Attrape un `getValue` qui ferait planter le flux.
  - pile restaurée de plus de 999 niveaux (accueil et dossier en boucle) : le fil entier ; le faux DAO refuse plus de 999 ids comme SQLite. Attrape des ids non dédoublonnés.
- `BoardPathTextTest` (JVM) : saut de ligne (`\r\n` compris) remplacé par une espace, nom d'une ligne inchangé.
- `BoardDaoTest` (instrumenté) : `observeBoards` rend les grilles demandées, et seulement elles.
- `BoardAdultBarTest` (instrumenté, neuf ; les onglets et les boutons sont placés sans regarder la zone de gauche, rien à y tester) : sur tablette, avec « Léo » et un fil long, le fil va jusqu'aux onglets (attrape deux poids) ; un prénom long s'arrête à son plafond, à police normale et à 200 % (attrape un plafond qui ne suit pas la police) ; le bouton Clavier reste entier ; la description lue est entière, sans le séparateur affiché ; fil vide : aucun nœud de fil, le prénom reste.
