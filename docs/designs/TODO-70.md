# TODO-70 : barre du bas avec un menu Plus

> Révisé le 2026-12-01 par `docs/designs/BAR-SHORTCUTS.md` : Applis quitte le menu Plus pour un bouton à gauche de Clavier ; le menu garde Réglages et Bureau.

Décision du 2026-12-01 (`docs/TODO.md` § Décisions actées, « barre du bas : menu Plus ») : sur un téléphone tenu droit, Clavier, prénom, onglets et les deux boutons des adultes ne tiennent pas ensemble (à 360 dp, le second onglet est déjà coupé). Franck a validé la variante D étendue des maquettes (`docs/design/barre-du-bas/`) : Bureau et Réglages passent dans un menu Plus, partout. Le partage de la phrase est écarté ; TODO-68 ajoutera Applis à ce menu.

## Prémisse (2026-12-01, après fusion de TODO-66)

VIVANT. `BoardAdultBar.kt` : à droite `AdultButtons` (Bureau puis Réglages, 104 dp), onglets centrés symétriquement avec `sideWidth = max(104 + 8, 120) + 8 = 128` de chaque côté, donc au plus `W − 256` : 104 dp à 360, alors que « Accueil » + « Maison » en demandent ≈ 168. Aucun `DropdownMenu` ni `Popup` dans le projet.

## Contrat

Pour l'enfant et l'adulte, la barre du bas devient :
- **à gauche** (marge 16) : Clavier (hors édition, grille chargée), puis le prénom-bouton, puis le fil d'Ariane, comme aujourd'hui ;
- **au centre** : les onglets d'écrans (au moins deux écrans), centrés sur la barre quand ils tiennent, sinon calés juste après la réserve de gauche ;
- **à droite** (marge 8) : un seul bouton **Plus** (48 dp, icône trois points verticaux, nue comme l'étaient Bureau et Réglages). TalkBack : « Plus : réglages, bureau, bouton », avec l'état « réduit » ou « développé ».

Le menu Plus (maquette : « grille voilée et inactive, un appui dehors ne ferme rien ») :
- un panneau dessiné dans l'écran, au-dessus de la barre du bas, calé à droite (8 dp du bord, 8 dp au-dessus de la barre), coins 16 dp ; entrées de 48 dp de haut, icône et texte, 8 dp d'écart ; de haut en bas : Réglages (roue dentée, « Réglages »), Bureau (« Quitter Papotons pour le bureau » ; quand la sortie est protégée, icône grisée et état « réservé aux adultes » lu par TalkBack) ;
- tant qu'il est ouvert, **un voile couvre la barre du haut et la grille** (ou le clavier) : il prend tous les appuis sans rien fermer, et ce qu'il couvre est retiré de TalkBack. Le clavier physique n'y entre plus non plus (le focus ne peut pas y entrer). La barre du bas reste active : Plus referme ; Clavier, un onglet ou le prénom ferment le menu puis font leur action (l'adulte n'a pas à refermer d'abord) ;
- à l'ouverture, le focus clavier va sur la première entrée (sans effet au toucher) ;
- une entrée ferme le menu puis fait exactement ce que faisait son bouton (`onSettingsClick`, `onLeaveClick` inchangés : contrôle des adultes, séance du mode accompagnant) ;
- se ferme aussi par le retour arrière (avant tout autre usage du retour : remonter d'un dossier, finir l'édition) et sur un vrai départ (`ON_STOP` hors rotation, comme le contrôle et la liste des personnes) ; il survit à une rotation ;
- est stable : ses entrées ne bougent pas et ne se réordonnent pas selon l'état ; Bureau grisé reste à sa place.

### Point d'accroche de TODO-68

Le bouton Applis de TODO-68 devient **la première entrée du menu Plus**, au-dessus de Réglages, absente quand l'enfant n'a aucune appli. Le panneau est aligné par le bas sur la barre : une entrée ajoutée en haut ne déplace ni Réglages ni Bureau. La description de Plus passe alors à « Plus : applis, réglages, bureau ». Applis est la seule entrée de l'enfant : en haut, elle est loin de Bureau. TODO-68 n'ajoute donc aucun bouton à la barre, et la place des onglets ne change pas. Restent à reporter par la session de TODO-68 dans son plan (`docs/designs/TODO-68.md`, qui n'existe que sur sa branche) :
- le bouton qui restait « quand la page est ouverte, pour pouvoir la fermer » : fermer la page Applis passe par Plus (deux appuis) ou par une sortie propre à la page, à trancher là-bas ;
- le texte d'`editor_app_permission_fallback` (qu'elle déplace en `apps_permission_fallback`) : il dit désormais « Plus, puis Bureau » (modifié ici, à reprendre à la fusion).

### Place des onglets (invariant 3)

Règles de `docs/designs/TODO-67.md` § Mise en page, avec `k = 1` et un seul bouton à droite :
- réserve gauche **calculée** `L = 16 + 48 + 8 + 48 + 8 = 128` (marge, Clavier, écart, prénom à sa cible minimale, écart), Clavier compté même absent : les onglets ne bougent pas en entrant en édition ;
- réserve droite `R = 8 + largeur de Plus + 8 = 64` (Plus est mesuré, comme l'étaient Bureau et Réglages ; sa largeur ne dépend d'aucun état) ;
- les onglets se mesurent avec `maxWidth = W − L − R` (`W − 192` : 168 dp à 360) ;
- début `start = max(L, (W − T) / 2)` : centrés tant qu'ils tiennent, sinon à `L`. Comme `T ≤ W − L − R` et `L > R`, ils ne passent jamais sous Plus : la borne droite de TODO-67 ne sert pas ici ;
- jamais la largeur mesurée du prénom ou du fil d'Ariane (qui change à chaque dossier ouvert) : la rangée de gauche se mesure après, jusqu'à `start − 8`, ou `W − R` sans onglets.

Calcul en pixels entiers, comme aujourd'hui, dans deux fonctions pures (`screenTabsRoom`, `screenTabsStart`) testées en JVM.

Ce que la mise à jour déplace, une fois : sur une tablette, les onglets restent centrés au même endroit (rien ne bouge tant que `T ≤ W − 256`) ; sur un téléphone, le premier onglet garde son début à 128 dp et le second gagne 64 dp. Bureau et Réglages quittent la barre pour le menu : c'est le prix de la décision.

**Limite à dire à Franck** : à 360 dp et police normale, « Accueil » (premier écran par défaut, ≈ 82 dp) + « Maison » (≈ 78) font ≈ 168 dp, exactement la place. Un second nom plus long, un troisième écran ou une police agrandie font encore défiler la rangée (comme aujourd'hui, l'écran ouvert reste en vue). Le déroulant des écrans de la variante D reste la piste si cela gêne.

### Prénom réduit à son icône

À 360 dp avec des onglets, il reste au prénom ses 48 dp : l'icône (18 + 6) et 24 dp de texte, soit « L… ». Le prénom-bouton n'affiche son texte que s'il lui reste au moins `PROFILE_NAME_TEXT_MIN_WIDTH = 32 dp` après l'icône ; sinon l'icône seule, centrée dans sa cible de 48 dp (maquette D : « tenu droit : icône seule »). TalkBack lit toujours le prénom (la sémantique ne dépend pas de ce qui est affiché). La règle se décide à la mesure, d'après la place donnée, dans le `Layout` du prénom (une comparaison : pas de fonction à part ; le texte, sous `clearAndSetSemantics`, ne se voit pas des tests, d'où un essai à l'écran). Cette place dépend de la largeur, des onglets, de la police et, comme aujourd'hui, de la présence du Clavier (absent en édition et pendant le chargement : le prénom y glisse de 56 dp et peut réafficher son texte). Réserver la place du Clavier absent dans la rangée de gauche est hors sujet ici.

## Fichiers touchés

- `ui/board/BoardAdultBar.kt` : `AdultButtons` remplacé par `MoreButton` (ouvert ou fermé, `onMoreClick`) ; la barre ne reçoit plus `isLeaveGated`, `onLeaveClick`, `onSettingsClick` mais `isAdultMenuOpen` et `onMoreClick` ; placement des onglets par `screenTabsRoom` et `screenTabsStart` ; `ProfileName` avec la règle de l'icône seule ; KDoc réécrite.
- `ui/board/AdultMenu.kt` (nouveau) : le voile et le panneau (Réglages, Bureau). Fichier à part : `BoardScreen.kt` est déjà long, et TODO-68 y ajoutera Applis.
- `ui/board/BoardScreen.kt` : tout l'état du menu vit dans `BoardScreen` (les tests de mise en page le pilotent par Plus) : `isAdultMenuOpen` (`rememberSaveable`), le `BackHandler` qui le ferme (composé après ceux de `BoardRoute`, donc prioritaire), un `LifecycleEventEffect(ON_STOP)` qui le ferme hors rotation ; la barre du haut et le contenu passent dans une `Box` (`weight(1f)`, colonne intérieure en `fillMaxSize`, voile en `matchParentSize`, même géométrie) ; Clavier, un onglet ou le prénom ferment le menu.
- `res/drawable/ic_more_vert.xml` : Material Icons (more_vert), Apache 2.0, comme `ic_settings.xml`.
- `res/values/strings_settings.xml` : `adult_bar_more` (« Plus : réglages, bureau »), `adult_bar_more_collapsed` / `adult_bar_more_expanded` (« réduit », « développé »), `adult_bar_leave_gated_state` (« réservé aux adultes ») à la place de `adult_bar_leave_gated` ; commentaire de `settings_open` mis à jour.
- `res/values/strings_apps.xml` : `editor_app_permission_fallback` (« quittez Papotons par Plus, puis Bureau »).
- Tests : `test/.../ui/board/AdultBarLayoutTest.kt` (nouveau, JVM) ; `androidTest` : `BoardAdultBarTest`, `BoardScreenLayoutTest`, `CaregiverGateTest`, `EditEntryTest` (ouvrir Plus avant Réglages, par `clickAdultMenuEntry` de `AdultMenuTestActions.kt`, qui ne rouvre pas un menu resté ouvert par un essai précédent), `AdultMenuBackTest` (nouveau, sur `MainActivity`).
- `docs/TODO.md` : entrée TODO-70 supprimée, et les restes de la fusion de `main` (TODO-67 écarté, TODO-68 en double) ; `docs/en-cours.json` : ce plan.

## Invariants

- **3** : la barre garde ses 48 dp, la grille ne bouge pas (la `Box` ajoutée a la même place que la colonne qu'elle remplace) ; les onglets se placent par calcul ; le menu ne s'ouvre que par Plus, et pendant qu'il est ouvert la grille est voilée et inactive : aucune entrée du menu ne se trouve sous le doigt à l'endroit d'une case qui répondrait.
- **2, 1, 4, 5** : non touchés (aucun réseau, aucune donnée). Le crédit ARASAAC reste derrière Réglages, désormais dans le menu.
- Règle des modales : un appui sur le voile ne ferme rien.

## Envisagé et écarté

- **`DropdownMenu` de Material** (fenêtre popup) : modal (`focusable = true`, défaut), il avale tous les appuis, Plus compris, et seul le retour arrière fermerait ; non modal (`focusable = false`), la grille reste active sous un menu qui couvre ses cases (un appui à la place d'une case habituelle quitterait l'appli si la sortie n'est pas protégée), sa fenêtre ne prend pas le focus clavier (clavier, contacteurs), et ses coordonnées de test sont celles de la popup. Retenu : un panneau dans la fenêtre de l'appli, sur le modèle de la maquette.
- **Déroulant des écrans** (variante D d'origine) : deux onglets courts tiennent à 360 dp une fois Bureau et Réglages partis ; voir la limite plus haut.
- **Garder Réglages dans la barre, Bureau seul dans Plus** : ne libère que 56 dp, et Franck a voulu les deux dans Plus.
- **Seuil de largeur** (Plus seulement sur téléphone) : deux mises en page pour la même personne qui change d'appareil ; la décision dit « partout ».
- **Fermer le menu par un appui sur le voile** : règle de Franck (un appui dehors ne ferme pas).
- **Mesurer le prénom pour placer les onglets** : les onglets sauteraient à chaque dossier ouvert.
- **Menu rouvert après la mort du processus sur Android 8 et 8.1** : l'état est sauvé avant `ON_STOP`, qui le referme trop tard. Le menu revient ouvert, grille voilée, ses entrées toujours derrière le contrôle ; Plus le referme. Un `remember` le fermerait aussi à chaque rotation : accepté.
- **Rendre le focus clavier à Plus à la fermeture** : à essayer d'abord au clavier sur l'émulateur ; reporté.
- **Cacher les onglets sous 48 dp de place** (fenêtre de moins de 240 dp) : cas d'un écran partagé extrême, déjà présent aujourd'hui ; reporté.

## Observabilité

Pur affichage, aucun échec à l'exécution à remonter : pas de réseau, pas de stockage. Ce qui peut casser se voit dans les tests (placement, ouverture, voile, fermeture, actions des entrées, retour arrière) et à l'écran sur l'émulateur.

## Plan de test

JVM (`AdultBarLayoutTest`, tourne dans les gates) :
- `screenTabsRoom(360 dp)` vaut 168 dp avec les réserves de 128 et 64 (rougit si la réserve droite garde deux boutons ; la soustraction est symétrique, c'est `screenTabsStart` qui garde la réserve gauche comme plancher) ;
- `screenTabsStart` : des onglets courts sur une tablette (1280, 156) sont centrés ; des onglets qui ne tiennent pas centrés (360, 168) commencent à 128 (rougit sur un centrage sans plancher, ou un plancher à 64) ;

Instrumentés (`compileDebugAndroidTestKotlin` dans les gates ; ils tournent sur l'émulateur après l'intégration) :
- `BoardAdultBarTest` : fixture à marge (« Maison », « École ») ; à 360 dp les deux onglets sont entiers (`getUnclippedBoundsInRoot() == getBoundsInRoot()`) et le dernier finit à 8 dp au moins de Plus  ; le défilement de la rangée (`ScreenTabs`) ne change pas, pas de test neuf pour lui ; Plus annonce « réduit » puis « développé » et appelle `onMoreClick`.
- `BoardScreenLayoutTest` (sur `BoardScreen`, état du menu interne) : ouvrir puis refermer le menu ne déplace aucune case ; Plus ouvre Réglages et Bureau, au-dessus de Plus avec un écart de cible ; un appui à la place d'une case, menu ouvert, ne fait rien et laisse le menu ouvert ; un onglet, Clavier et une entrée ferment le menu et font leur action ; Bureau grisé, entrée toujours touchable, état « réservé aux adultes » ; les tests de bornes (écran partagé, place réservée, onglets loin de Plus) visent Plus.
- `CaregiverGateTest`, `EditEntryTest` : ouvrent Plus, puis Réglages par son texte.
- `AdultMenuBackTest` (sur `MainActivity` comme `VerbFormsBackTest`) : dossier ouvert, Plus ouvert, retour : le menu se ferme, le dossier reste et l'activité reste au premier plan ; second retour : on remonte. Départ (`moveToState(CREATED)` puis `RESUMED`) : le menu est fermé.

À essayer sur l'émulateur après intégration : téléphone 360 dp tenu droit et couché (prénom en icône seule), tablette, police agrandie, rotation menu ouvert, TalkBack (le panneau est lu avant la barre du bas, puisqu'il est dessiné au-dessus d'elle ; grille muette sous le voile), clavier physique (focus sur Réglages à l'ouverture, rien sous le voile), mode accompagnant, sortie protégée, écran partagé bas (panneau d'environ 128 dp : rogné sous cette hauteur, limite notée avec celle des onglets sous 48 dp).

## Revue du plan (2026-12-01)

`socle:plan-reviewer`, première passe : « à réviser ». B1 (menu non modal par-dessus des cases actives, contraire à la maquette) a changé le design : panneau dans la fenêtre de l'appli sur un voile. Intégrés : départ qui ferme (I1), test du retour sur `MainActivity` (I2), état et focus clavier du menu (I3, levés par le panneau dans la fenêtre), piège du `Layout` à trois enfants (I4, levé : Plus reste un seul enfant), fixture des onglets et limite à dire (I5), règle du prénom en fonction pure et phrase sur l'état corrigée (I6), chaîne « bouton Bureau » (I7), sélecteurs et coordonnées des tests (I8, levé pour les coordonnées), borne droite morte retirée (M1), pixels entiers (M2), Plus mesuré (M5), texte de Bureau précisé (M6), point d'accroche complété (M7), `docs/TODO.md` nettoyé (M8). M3 (position du `DropdownMenu`) tombe avec lui ; M4 reporté.

Seconde passe (sur les parties changées) : aucun bloquant. Intégrés : Clavier qui ferme le menu (I1), focus clavier interdit sous le voile (I2), focus sur la première entrée (I3 ; l'ordre de TalkBack reste à voir sur l'appareil), tout l'état dans `BoardScreen` et test du départ (I4), limite de hauteur du panneau (M1), rotation à l'essai (M2).
