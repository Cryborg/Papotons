# TODO-66 : mode accompagnant

Demande de Franck (2026-11-30, retours d'un testeur) :
- par défaut, le mode utilisateur, comme aujourd'hui ;
- toucher le prénom de l'enfant (barre du bas) affiche la liste des accompagnants et des enfants ; on se connecte de là (accompagnant, puis son code) ;
- on reste en mode accompagnant jusqu'à en sortir explicitement ;
- remplace le calcul (« 29 + 7 ») et le contrôle redemandé à chaque entrée (roue dentée, Bureau, édition) ;
- en mode accompagnant, un indicateur visuel fort (couleur du bandeau, ou équivalent très visible) ;
- en mode accompagnant, chaque écran de la barre du bas propose « Partager » et « Imprimer ».

Niveau de livraison : complet (contrôle des adultes, sortie protégée, accessibilité).

## 0. Questions ouvertes (à trancher par Franck avant le code)

Le plan applique la recommandation de chacune ; une autre réponse change les points marqués **[Qn]**.

Le code applique les sept recommandations ; aucune réponse contraire de Franck n'est consignée.

| # | Question | Recommandation | Pourquoi |
|---|---|---|---|
| Q1 | Sans aucun accompagnant enregistré (premier lancement, appareils d'aujourd'hui) ? | Le calcul reste la porte du mode accompagnant tant qu'aucun accompagnant n'existe ; la liste le dit et propose « Passer en mode accompagnant ». | Sans code, rien d'autre n'arrête l'enfant ; créer un accompagnant sans contrôle donnerait le mode à qui touche le prénom. Le calcul ne sert plus qu'une fois par séance. |
| Q2 | Changer d'enfant depuis la liste demande-t-il d'être accompagnant ? | Oui. En mode utilisateur, toucher un autre enfant ouvre le contrôle, puis change d'enfant en laissant le mode accompagnant ouvert. | La sortie protégée est réglée par enfant : passer à un frère non protégé libèrerait Bureau ; et l'enfant perdrait ses grilles. |
| Q3 | Le mode survit-il à une sortie de l'appli ou à un redémarrage ? | Non : tout vrai départ le termine (écran éteint, autre appli, Bureau, case Appli) ; jamais restauré après la mort du processus. Une appli ouverte par l'adulte (photo, impression, partage, document) n'est pas un départ, dans le délai de la photo (2 min). Pas de sortie après inactivité (reporté). | La tablette rendue éteinte ne se rallume jamais en mode adulte. Limite : en écran partagé, l'autre appli ne fait pas partir Papotons, le mode reste (comme l'édition aujourd'hui). |
| Q4 | « Partager » un écran, c'est partager quoi ? | Un PDF de la page imprimée (titre, grille à ses places, crédit ARASAAC), par le partage d'Android. | Lisible partout ; un `.obz` d'un écran ne se relit nulle part sans tout remplacer (l'import en dossier est IDEE-7). |
| Q5 | L'édition reste-t-elle un mode à part ? | Oui, entrée inchangée (Réglages > Modifier les grilles), sans contrôle ; « Terminer » ramène au mode accompagnant. | En mode accompagnant, l'adulte parle à l'enfant avec la grille (modélisation) : un appui doit dire le mot. |
| Q6 | Où vivent « Partager » et « Imprimer » ? | En tête de l'accueil des Réglages, une section « Cette grille (Maison) » : Partager, Imprimer, sur la grille affichée (écran ou dossier). L'icône Imprimer quitte la barre du bas (aujourd'hui en édition). | La barre n'a pas la place sur un téléphone : deux icônes de plus font tomber les onglets d'écrans à 0 dp à 360 dp de large. En mode accompagnant, la roue ouvre les Réglages d'un appui. |
| Q7 | En mode utilisateur, que font la roue et Bureau (protégé) ? | Ils ouvrent le contrôle comme aujourd'hui ; la roue fait ensuite entrer en mode accompagnant (et ouvre les Réglages), qui reste ouvert après leur fermeture. Bureau, lui, quitte sans ouvrir le mode. | « Remplace le contrôle à chaque entrée » : un contrôle passé vaut pour la séance. L'adulte qui ferme les Réglages voit la barre ambre et sait qu'il doit en sortir. Autre choix : la roue n'ouvre que les Réglages, comme aujourd'hui, et seul le prénom ouvre le mode. |

Tranchés sans question (à contester au besoin) : en mode accompagnant, toucher un autre accompagnant demande son code et le connecte à la place ; le prénom reste touchable en édition (l'édition continue alors sur les grilles de l'autre enfant, comme depuis les Réglages) ; le partage de la phrase (TODO-67, texte) et celui de la grille (PDF) restent deux entrées distinctes.

## 1. Contrat et fichiers touchés

### Comportement

**Deux modes.** Mode utilisateur (défaut, à chaque lancement) ; mode accompagnant, ouvert par le contrôle (code d'un accompagnant, ou calcul sans accompagnant **[Q1]**), jusqu'à « Quitter le mode accompagnant » ou un vrai départ **[Q3]**. L'édition et les Réglages n'existent que dans le mode accompagnant **[Q5]** ; « Terminer » ramène au mode accompagnant ; quitter le mode termine l'édition et ferme les Réglages.

**Le prénom devient un bouton.** Toute la zone du prénom (icône et texte, sur l'épaisseur de la barre) ouvre la modale « Qui utilise Papotons ? » (`PeopleDialog`, `AlertDialog`, `dismissOnClickOutside = false`, défilante, `remember` : fermée par une rotation et par tout départ, jamais rouverte après la mort du processus ; ses boutons relisent le mode courant) :
- « Utilisateurs » : un enfant par ligne (initiale, prénom, coche et « Ouvert » sur l'enfant ouvert), rôle Bouton. En mode accompagnant, toucher un autre enfant l'ouvre et ferme la modale ; en mode utilisateur, la modale se ferme et le contrôle s'ouvre, avec sa liste d'accompagnants ; passé, le mode s'ouvre puis l'enfant change **[Q2]** ;
- « Accompagnants » (masquée tant que la liste n'est pas lue, jamais « aucun » à tort) : un accompagnant par ligne (initiale, prénom, « Mode ouvert avec son code » sur celui de la séance). Toucher une ligne (sauf celle du connecté) ferme la modale et ouvre le contrôle de CET accompagnant : liste masquée, « Code de Marie », champ focalisé, « Code oublié ? » inchangé. Sans accompagnant : l'explication et « Passer en mode accompagnant » (le calcul) **[Q1]** ;
- en mode accompagnant : « Quitter le mode accompagnant » ; toujours « Fermer ».

**Ce que le mode ouvre sans contrôle** : la roue (Réglages), Bureau même protégé, « J'ai compris » et « Restaurer » des grilles perdues, l'édition, le changement d'enfant. En mode utilisateur, la roue et les grilles perdues ouvrent le contrôle, qui ouvre le mode puis l'action **[Q7]** ; Bureau protégé ouvre le contrôle puis quitte, sans ouvrir le mode (une sortie ratée, lanceur absent, ne laisse pas le mode ouvert).

**Réglages en mode accompagnant.** Accueil, en tête : carte « Mode accompagnant », « Ouvert par Marie » (ou « par le calcul »), avec « Quitter le mode accompagnant » (seconde porte de sortie, toujours atteignable même si le prénom est coupé) ; section « Cette grille (Maison) » : « Partager » et « Imprimer » **[Q6]**, sur la grille affichée derrière les Réglages, absente tant qu'elle n'est pas chargée. Imprimer : le dialogue d'Android d'aujourd'hui. Partager : la page en PDF A4 (même orientation que l'impression, marge fixe) dans `cache/shared/`, puis le sélecteur de partage d'Android (`Intent.createChooser`, `ACTION_SEND`, `application/pdf`, lecture accordée par le `FileProvider` existant, sans `FLAG_ACTIVITY_NEW_TASK` : sous épinglage, le sélecteur s'ouvre dans notre tâche). Le PDF est écrit hors du fil principal ; une fois écrit, le sélecteur ne s'ouvre que si l'activité est au premier plan (`RESUMED`) et la séance toujours ouverte, sinon abandon (`Log.i`). `onOtherAppOpened` est appelé juste après `startActivity`, sans suspension entre les deux. Chaque partage a son propre fichier (nom de la grille et heure) ; les fichiers de plus d'une heure sont effacés au partage suivant (une appli peut encore lire le précédent).

**Indicateur.** En mode accompagnant, la barre du bas prend un fond ambre franc avec un contenu foncé, deux couleurs fixes de `ui/theme/` (`CaregiverModeBackground`, `CaregiverModeContent`), lisibles quel que soit le thème (TODO-65), posées explicitement sur chaque teinte de la barre (prénom, icône, Bureau, roue) ; contraste du contenu ≥ 4,5:1, contours des onglets et du Clavier ≥ 3:1 sur l'ambre, vérifiés par `ThemeColorsTest`. Sur l'ambre, la barre prend le schéma clair dans les deux thèmes : le bleu clair des onglets du thème sombre y disparaîtrait. L'icône du prénom passe de la silhouette à une clé (`ic_key`) : la couleur ne porte pas seule l'information. TalkBack : le prénom est un bouton (« Utilisateur ouvert : Léo », action « changer d'utilisateur ou passer en mode accompagnant », ou en mode accompagnant « changer d'utilisateur ou quitter le mode accompagnant ») ; son `stateDescription` dit « Mode accompagnant » ou « Mode utilisateur », et une `liveRegion` polie posée sur ce même bouton l'annonce quand il change (mode ou enfant). Un nœud d'annonce séparé, de taille nulle sous un `clearAndSetSemantics`, n'est pas lu par TalkBack.

**Barre du bas : mise en page inchangée.** Aucun bouton ajouté ; l'icône Imprimer d'édition part dans les Réglages, ce qui rend au prénom sa place d'aujourd'hui hors édition. Pire cas (téléphone de 360 dp, onglets pleins, Clavier) : prénom d'environ 40 dp de large sur 48 de haut ; la roue reste une porte toujours entière. Aucune case ne bouge (invariant 3), les onglets ne bougent pas à l'entrée du mode.

### Code

- `ui/board/BoardViewModel.kt` : `caregiverSession: MutableStateFlow<CaregiverSession?>` (jamais dans `savedState`), `CaregiverSession(caregiverId: Long?)` (`null` : par le calcul ; l'id peut viser un accompagnant supprimé depuis, la séance continue, le repère « Mode ouvert avec son code » disparaît). `onCaregiverSignedIn(caregiverId)`, `onCaregiverSignedOut()`, `onAdultLeft()` (journalise seulement si une séance existait). Garde : `settingsPage != null` et `isEditing` impliquent une séance ; `onOpenSettings` devient privé (appelé par `onSettingsRequested`, vrai en mode accompagnant) ; `onStartEditing`, `onAcknowledgeLostBoards` sans séance : ignorés, `Log.w`. `onPrintOpened`/`isAwaitingPrint` deviennent `onOtherAppOpened`/`isOtherAppOpen` ; revenu trop tard : `onAdultLeft`. `onPhotoTooLate` : `onAdultLeft`.
- `ui/board/BoardUiState.kt` : `caregiverSession`, `isCaregiverMode`.
- `ui/board/BoardScreen.kt` (`BoardRoute`) : `onPassed(caregiverId)` ouvre la séance puis l'action (sauf `LeaveApp`) ; `GatedAction` gagne `SignIn(caregiverId?)` et `SwitchProfile(profileId)`, sauvé comme aujourd'hui par un `Saver` ; roue, Bureau, grilles perdues sans contrôle en mode accompagnant ; `ON_STOP` hors attente et retours de document trop tardifs : `onAdultLeft` ; `PeopleDialog` ; partage.
- `ui/board/BoardAdultBar.kt` : prénom cliquable, couleurs et icône du mode ; `onPrintClick` retiré. Changements ciblés (la session « applis depuis la barre du bas » touche le même fichier).
- `ui/board/PeopleDialog.kt` (nouveau).
- `ui/board/ExitLock.kt` : `needsGateToLeave(isExitLocked, isCaregiverMode)`.
- `ui/board/CellEditing.kt` : la superposition revenue trop tard termine la séance (même rappel que la photo).
- `ui/edit/CaregiverGateDialog.kt` : `AdultGateDialog(preselectedCaregiverId)` (liste masquée, focus sur le code), `onPassed(caregiverId: Long?)`.
- `ui/settings/SettingsDialog.kt` : carte du mode et section « Cette grille » ; textes « un calcul protège les Réglages » devenus « … le mode accompagnant » (`strings_settings.xml`, `strings_caregivers.xml`).
- `ui/theme/Theme.kt` : les deux couleurs du mode ; `ThemeColorsTest`.
- `print/BoardPrinter.kt` : `suspend fun writeSharedPdf(board): Uri` (même décodage que l'impression, factorisé ; page par `PdfDocument` hors du fil principal) ; `print/PrintedPage.kt` : A4 en points, marge du PDF, `sharedPdfFileName(documentName, time)` (pure).
- `ui/board/BoardSharing.kt` (`rememberBoardShare`) : garde contre un second appui pendant l'écriture, sélecteur seulement si `RESUMED` et séance ouverte ; `MainActivity.kt` lui passe `BoardPrinter::writeSharedPdf`.
- `data/photo/CellPhotos.kt` : le suffixe d'autorité du `FileProvider` devient une constante partagée (pas de copie) ; `res/xml/file_paths.xml` (`cache-path` `shared/`) et commentaires du manifeste et de `file_paths.xml`.
- `res/drawable/ic_share.xml`, `ic_key.xml`, `ic_logout.xml` (Material Icons, Apache 2.0) ; `res/values/strings_caregivers.xml`, `strings_print.xml`, `strings_settings.xml`.
- Docs : `docs/TODO.md` (TODO-66 supprimée, décisions révisées ci-dessous), `docs/designs/PROFILS.md`, `BARRE-BUREAU.md`, `REGLAGES-UI.md`, `IMPRESSION.md` (une ligne « révisé par TODO-66 » chacun).

### Décisions actées révisées

- **2026-11-07, bouton Réglages** : « Contrôle dès l'appui » devient « contrôle en mode utilisateur, qui ouvre le mode accompagnant ; rien en mode accompagnant ».
- **2026-11-07, sortie protégée** : « Bureau passe par le contrôle des adultes » devient « hors mode accompagnant ».
- **2026-11-07, profils** : « on en change dans les Réglages » s'étend à la liste du prénom ; « un code pour ouvrir les Réglages » devient « pour passer en mode accompagnant » ; « sans accompagnant, l'addition reste » tient, comme porte du mode **[Q1]**. Les deux copies périmées de cette décision (« code à 4 chiffres »), restées en double, sont retirées.
- **`REGLAGES-UI.md`, écarté** : « Prénom cliquable : il ouvrirait le changement d'utilisateur à l'enfant » tombe (le changement passe par le contrôle).
- **`IMPRESSION.md`** : le bouton de la barre en édition devient une ligne des Réglages, en mode accompagnant.
- Nouvelle décision : **2026-11-30, mode accompagnant** (contrat résumé, réponses Q1 à Q7).
- Inchangé : l'édition se termine à tout vrai départ ; le contrôle se ferme à tout départ ; « Code oublié ? » ; rien de sauvé après la mort du processus.

### Invariants

1. Partage par le sélecteur d'Android, choisi par l'adulte, comme l'impression : l'appli n'envoie rien ; aucune dépendance (icônes en vecteurs locaux).
2. Parler ne dépend ni du mode ni du réseau.
3. Barre d'épaisseur et de disposition inchangées : aucune case, aucun onglet ne bouge à l'entrée ou à la sortie du mode (test de disposition).
4. Lecture seule des grilles ; rien de stocké ne change (mode en mémoire seulement).
5. Le crédit ARASAAC figure sur la page partagée (même dessin que l'impression).

## 2. Envisagé et écarté

- **Mode gardé à travers l'écran éteint ou un redémarrage**, ou sortie après inactivité : la tablette rendue se rallumerait en mode adulte ; l'inactivité est reportée **[Q3]**.
- **Édition confondue avec le mode** : plus de modélisation avec la grille **[Q5]**.
- **Partager et Imprimer dans la barre du bas** (icônes, ou menu par onglet) : onglets à 0 dp sur téléphone ; un menu d'onglet est invisible, absent avec un seul écran, hors de portée du contacteur **[Q6]**.
- **« Imprimer > Enregistrer au format PDF », puis partager depuis Fichiers** : quatre écrans d'Android pour l'adulte, et le fichier reste dans ses Téléchargements ; le partage direct reprend le même dessin pour quelques dizaines de lignes.
- **Partager un `.obz` de l'écran** ou une image PNG : rien ne relit l'un sans tout remplacer, l'autre pixelise le texte **[Q4]**.
- **Nouveau `FileProvider`** : celui des photos sert déjà.
- **Mode dans un ViewModel à part** : l'édition, les Réglages et l'attente des autres applis vivent déjà dans `BoardViewModel`.
- **Type à deux états** : `CaregiverSession?` suffit, `null` étant le mode utilisateur.
- **Retirer le calcul** : sans accompagnant, plus rien n'arrêterait l'enfant **[Q1]**.
- **Ouvrir le mode par Bureau** : la sortie le termine aussitôt, et une sortie ratée le laisserait ouvert.
- **Bandeau du haut coloré** : il porte la phrase ; la barre du bas est celle des adultes et du prénom.

## 3. Observabilité

- Entrée et sortie du mode : `Log.i` (« Caregiver mode on, by code » ou « by calculation » ; « off: signed out », « app left », « Print dialog or share sheet closed too late »), jamais le prénom ni le code. Mauvais code : comme aujourd'hui. Partage abandonné (départ ou rotation pendant l'écriture) : `Log.i`.
- Édition ou grilles perdues demandées sans séance : `Log.w` (un chemin qui y mènerait sans contrôle est un bug). La roue sans séance ouvre le contrôle, chemin normal, sans journal.
- Partage : PDF non écrit → `Log.e` et toast « La grille n'a pas pu être préparée pour le partage. » ; aucune appli (`ActivityNotFoundException`) → `Log.w` et toast ; appli cible refusée par l'épinglage → aucune exception, seul le comportement le montre (à vérifier sur appareil) ; image illisible → la case part sans image, `Log.w` ; départ pendant l'écriture → `Log.i`, rien ne s'ouvre.

## 4. Retries et limites

Aucun réseau. Partage : un appui pendant l'écriture est ignoré ; fichiers de plus d'une heure effacés au partage suivant.

## 5. Plan de test

JVM :
- `BoardViewModelTest` : aide `startEditingAsCaregiver()` pour les appels existants à `onStartEditing` (48 ici, 2 dans `ProfileSwitchTest`) ; sans séance, ni Réglages ni édition ni « J'ai compris » ne s'ouvrent (rougit si la garde saute ; remplace « la roue n'ouvre qu'en édition ») ; avec séance, `onSettingsRequested` ouvre ; « Terminer » garde la séance ; `onCaregiverSignedOut` termine l'édition et ferme les Réglages ; `onAdultLeft` termine tout ; autre appli revenue après le délai termine la séance, avant non (remplace le test `isAwaitingPrint`) ; changer d'enfant garde la séance ; la séance porte l'id 2, pas 1.
- `ExitLockTest` : `needsGateToLeave` avec le mode à la place de l'édition.
- `PrintedPageTest` : `sharedPdfFileName` (caractères interdits remplacés, nom vide, longueur bornée, heure) ; A4 du PDF selon l'orientation.
- `ThemeColorsTest` : contraste des couleurs du mode, contours ≥ 3:1 sur l'ambre.

Instrumentés (compilés ; à lancer à la passe unique de l'émulateur) :
- `BoardScreenLayoutTest` : l'entrée et la sortie du mode ne bougent ni case ni onglet ; à 360 dp avec beaucoup d'écrans, un onglet de 48 dp reste visible ; le prénom est un bouton avec son action ; plus d'icône Imprimer dans la barre (remplace `onlyEditingPrintsAndItPrintsTheDisplayedBoard`).
- `PeopleDialogTest` (nouveau) : accompagnant touché → son contrôle seul ; autre enfant en mode utilisateur → contrôle, pas de changement ; sans accompagnant → bouton du calcul ; liste non lue → pas de « aucun » ; en mode accompagnant, « Quitter » et changement direct ; un appui à côté ne la ferme pas.
- `SettingsDialogTest` : section « Cette grille » et carte du mode.
- `EditEntryTest`, `EditModeLifecycleTest` : contrôle une fois, puis roue sans contrôle ; `ON_STOP` hors rotation termine le mode, la rotation le garde.
- `AdultGateDialogTest`, `CaregiverGateTest` : présélection, `onPassed` reçoit l'id ; calcul : `null`.
- À la main sur appareil : partage vers Gmail et Drive, appli épinglée et non épinglée (le PDF s'ouvre, crédit présent) ; Papotons repasse-t-il par `ON_RESUME` entre le sélecteur et l'appli choisie (sinon le mode se termine pendant que l'adulte écrit son courriel) ; TalkBack annonce l'entrée et la sortie du mode.
