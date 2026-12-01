# Barres : accompagnant nommé, raccourcis d'édition, sauvegarde dans les Réglages, menu Applis

Demande de Franck du 2026-12-01, arbitrée le jour même :

1. en mode accompagnant, le nom de l'accompagnant dans le fil d'Ariane : clé, accompagnant, puis enfant ;
2. en mode accompagnant, un raccourci « Modifier » en haut (où « Terminer » apparaît en édition) et un « + » au bout des onglets d'écrans, qui ouvre « Nouvel écran » ;
3. la sauvegarde quitte le bandeau d'édition ; ses actions (enregistrer, restaurer, récupérer) vivent directement dans les Réglages, sans modale qui fait sortir des Réglages ;
4. Applis : un bouton à gauche de Clavier ouvre une liste déroulante (icône, nom, temps restant) ; le temps réglé devient un budget quotidien, rechargé à minuit, utilisable en plusieurs fois. Revient sur la décision « menu Plus » du 2026-12-01 pour l'entrée Applis.

## 1. Contrat et fichiers touchés

### 1.1 Accompagnant nommé (`ui/board/BoardAdultBar.kt`, `BoardScreen.kt`)

- `BoardAdultBar` reçoit `caregiverName: String?`. En mode accompagnant, `ProfileName` écrit « Marie · Léo » (clé, puis accompagnant, puis enfant) ; entré par le calcul, ou accompagnant introuvable (supprimé, liste pas encore lue) : « Accompagnant · Léo ».
- Plafond de largeur propre au mode accompagnant (deux noms) : `CAREGIVER_NAMES_MAX_WIDTH`, multiplié par l'échelle de police comme `PROFILE_NAME_MAX_WIDTH`. Le rétrécissement en icône seule reste celui d'aujourd'hui.
- TalkBack : « Accompagnant : Marie. Utilisateur ouvert : Léo », état et action inchangés.
- Le nom vient de `caregiversState.caregivers` et `state.caregiverSession.caregiverId`, résolu dans `BoardRoute` (même règle que `caregiverModeOpener` des Réglages).

### 1.2 Raccourcis d'édition (`BoardTopBar.kt`, `ScreenTabs.kt`, `BoardAdultBar.kt`, `BoardScreen.kt`, `ScreensViewModel.kt`)

- `BoardTopBar(onStartEditing: (() -> Unit)?)` : non nul en mode accompagnant, hors édition, grille chargée. Bouton au bout de la rangée, après la phrase : écrit (crayon + « Modifier ») quand la barre est large (même seuil que les alertes écrites), crayon seul sinon, absent sous le seuil de « ? » (téléphone zoomé : la phrase passerait sous une cible ; les Réglages gardent « Modifier les grilles »). Sa place est retirée de la largeur qui décide des boutons optionnels (maison, « ? », alerte écrite) : la phrase garde la largeur minimale que les seuils lui garantissent. Seul l'adulte, en entrant ou en sortant du mode, change donc la place de « ? » et des boutons d'effacement, jamais un appui de l'enfant.
- `ScreenTabs(onAdd: (() -> Unit)?)` : un « + » (contour, comme un onglet non choisi) au bout de la rangée qui défile, description « Ajouter un écran ». `BoardAdultBar(onAddScreen)` : les onglets se montrent dès deux écrans, ou dès un en mode accompagnant (le « + » a besoin d'eux). Absent à `MAX_SCREENS`.
- `BoardRoute` : le « + » ouvre `ScreenDialog(New(taille affichée))` par-dessus la grille, fermé dès que le mode accompagnant finit. Créé : `ScreensViewModel.onCreate(..., onCreated)` rend l'id, la grille passe au nouvel écran (`onScreenChosen`). Échec hors de la page Écrans des Réglages : toast, comme l'échec du changement d'enfant (`profile_not_switched`).
- En édition, le « + » reste (l'édition est un sous-mode du mode accompagnant).

### 1.3 Sauvegarde dans les Réglages (`backup/`, `ui/settings/SettingsDialog.kt`, `EditBanner.kt`, `BoardScreen.kt`, `GatedAction.kt`, `LostBoardsDialog`, chaînes)

- `EditBanner` perd le bouton Sauvegarde et sa pastille ; le seuil de « Terminer » écrit perd la part de l'icône de sauvegarde.
- Réglages, accueil : la ligne « Sauvegarde » (qui ouvrait l'édition puis la modale) devient une section « Sauvegarde des grilles » : « Enregistrer une sauvegarde » (avec l'état sauvegardé ou non en résumé), « Restaurer une sauvegarde », « Récupérer les grilles abîmées » s'il y a des copies, puis le travail en cours et le message de résultat (régions vivantes), puis l'explication.
- `BackupViewModel` : plus de modale de sauvegarde (seule reste la modale bloquante du travail en cours, `BackupWorkingDialog`). `isDialogOpen`, `onOpen`, `onClose` disparaissent ; `onSettingsOpened()` relit les copies abîmées ; `onEditingEnded()` devient `onSettingsClosed()` (même abandon de la lecture et de la confirmation) et efface le message s'il n'y a pas de travail en cours (un message arrivé Réglages fermés reste jusqu'à la prochaine ouverture, comme avant).
- Les confirmations (`RestoreConfirmDialog`, `RecoveryChoiceDialog`) s'affichent Réglages ouverts, par-dessus eux. `BackupDialog` est supprimé.
- Le cycle de vie suit les Réglages au lieu de l'édition : `LaunchedEffect(state.isSettingsOpen)`. Le départ de l'appli ferme les Réglages (`endCaregiverMode`) donc la sauvegarde ; le sélecteur de document est déjà exclu des départs (`isAwaitingDocument`).
- Grilles perdues : « Restaurer » ouvre les Réglages (`GatedAction.OpenSettings`) ; `GatedAction.RestoreBackup` et `startEditingWithBackup` disparaissent. Textes revus (« Ouvrir les Réglages »).

### 1.4 Menu Applis et budget quotidien (`apps/`, `BoardAdultBar.kt`, `AdultMenu.kt`, `BoardScreen.kt`, `BoardViewModel.kt`, `BoardUiState.kt`, `ExitLock.kt`, chaînes)

- Bouton Applis (dessiné comme Clavier, plein quand la liste est ouverte) à gauche de Clavier, hors édition, grille chargée, au moins une appli, dans les deux modes. La réserve de gauche des onglets le compte dès que l'utilisateur a des applis, même en édition : les onglets ne bougent pas en entrant en édition.
- `AppsMenu` (nouveau, `apps/AppsMenu.kt`) : posé sur la barre, bord gauche sur celui du bouton, avec le voile d'`AdultMenu` (`AdultMenuScrim`, `CoveredByAdultMenu`). Une ligne par appli : icône (`AppIcon`), nom, temps restant (« 12 min ») ; désactivée si indisponible (« indisponible ») ou sans temps (« Fini pour aujourd'hui »). Un appui lance. Un seul menu ouvert à la fois ; retour arrière et départ le ferment.
- Supprimés : `AppsPage.kt`, `isAppsPageOpen`, `onAppsClick`, `onNoApps`, l'entrée Applis du menu Plus (`adult_bar_more_with_apps`, `hasAppsEntry`). `MAX_APPS_PER_PROFILE` reste 12, sans la grille qui le justifiait.
- Budget : `AppUsageStore` (DataStore des préférences, comme `KeyboardLayoutStore`) garde le jour (`LocalDate.toEpochDay`) et, par utilisateur et paquet, les millisecondes consommées ce jour-là. Un autre jour efface tout. Règles pures dans `AppTime.kt` : `remainingMs(minutes, usedMs)`, lancement possible à partir d'une minute restante, affichage arrondi au-dessus comme la bulle.
- Lancement : la durée est le temps restant (`appTimer(nowMs, durationMs)`). Le temps restant entier est réservé au lancement (écriture lancée avant de partir) ; à l'arrêt de la séance (`AppSession.stop`, quel que soit le chemin : reprise de Papotons, service qui abandonne, lancement raté), la part non utilisée est rendue si le jour n'a pas changé. Une mort du processus pendant l'appli garde donc la réserve : l'enfant perd au pire le reste du jour. Il ne gagne pas de temps, sauf dans des cas rares et assumés : le service refusé ou abandonné (la séance s'arrête et rend sa part alors que l'enfant reste dans l'appli), une séance qui chevauche minuit (le rendu est ignoré, mais le nouveau jour commence plein), la date changée à la main, et une réserve dont l'écriture échoue (§ 3).
- `AppSession` porte l'appli lancée (utilisateur, paquet, jour) et appelle le store ; ses écritures passent par une portée à elle sur `Dispatchers.Main.immediate`, qui garde l'ordre réserve puis rendu.
- Réglages > Applis : « Temps par jour » au lieu de « Temps d'utilisation » ; explication revue (bouton Applis de la barre du bas, temps par jour en plusieurs fois, rechargé à minuit).

### Invariants

- 1 (zéro collecte) : rien de réseau, aucune dépendance ; le budget reste local.
- 3 (cases fixes) : la grille ne change pas ; la barre du bas garde son épaisseur, la barre du haut sa hauteur.
- 4 (données) : aucune migration Room ; l'export `.obz` inchangé (le budget n'y entre pas, comme la disposition du clavier).
- 2 (hors ligne) : rien ne dépend du réseau.

## 2. Envisagé et écarté

- Liste déroulante des écrans sur téléphone : Franck garde la rangée qui défile, le « + » la finit.
- Budget dans Room (colonnes de `profile_apps`) : migration et sauvegarde touchées pour une donnée du jour ; une préférence suffit, comme la disposition du clavier.
- Compter l'usage seulement au retour : une mort du processus rendrait le temps consommé ; la réserve au lancement échoue du côté sûr.
- Bouton « Recharger » pour l'adulte : non demandé (rechargement à minuit choisi).
- « + » ouvrant Réglages > Écrans : sortirait de la grille ; la modale existante suffit, et l'adulte arrive sur l'écran créé.
- Garder `BackupDialog` ouvert depuis les Réglages : c'est ce que Franck trouve de trop.

## Revue du plan : points retenus

- Sur un téléphone en portrait, quand les onglets s'affichent, « Marie · Léo » ne tient pas : le nom se réduit à la clé seule, comme le prénom aujourd'hui (TalkBack lit toujours les deux noms). Accepté : le mode reste visible par l'ambre et la clé.
- Le bouton Applis décale les onglets de 56 dp (`CHILD_BUTTON_MIN_WIDTH` + `TARGET_SPACING`) dès que l'utilisateur a des applis, même en édition où le bouton est caché : les onglets ne bougent pas en entrant en édition.
- Tant que la lecture du budget échoue, la liste montre le budget entier (aucun temps consommé) : l'enfant n'est jamais bloqué par une panne de stockage, au prix d'un temps en plus.

## 3. Observabilité

- Budget : lecture en échec (IOException) : journal, le flux réessaie comme `KeyboardLayoutStore` et montre le temps plein en attendant (jamais de blocage) ; écriture en échec : journal `AppUsageStore`, sans nom ni paquet (choix de l'utilisateur). Une réserve perdue donne du temps en plus, dit au journal. Un rendu perdu en retire (la part non utilisée reste comptée jusqu'à minuit), dit au journal aussi : panne de stockage rare, la réserve écrite au lancement ayant réussi juste avant.
- Rendu ignoré parce que le jour a changé : journal informatif.
- Création d'écran depuis la barre : échec en toast (lu par TalkBack) et au journal de `SettingsWork`.
- Sauvegarde : messages de résultat inchangés, désormais dans la section des Réglages.

## 4. Retries et limites

Aucun réseau. Lecture des préférences : nouvel essai toutes les `PREFERENCES_READ_RETRY_DELAY_MS`, comme ailleurs.

## 5. Plan de test

JVM :

- `AppTimeTest` : `remainingMs` (budget 15 min, 4 min utilisées → 11 min ; plus utilisé que le budget → 0), seuil d'une minute, arrondi.
- `AppUsageStoreTest` (DataStore réel en fichier temporaire, comme les tests de préférences) : réserve puis rendu le même jour (asymétrique : 15 min réservées, 6 rendues → 9 consommées) ; changement de jour à la réserve efface les autres applis ; rendu un autre jour ignoré ; deux utilisateurs, même paquet, budgets séparés.
- `AppsViewModelTest` : la séance démarre pour le temps restant, pas pour le temps réglé ; arrêtée tôt, le reste revient.
- `BackupViewModelTest` : `onSettingsClosed` reprend les cas d'`onEditingEnded` ; message effacé à la fermeture sauf travail en cours.
- `BoardViewModelTest` : retrait des cas de la page des applis.

Instrumentés (passe unique sur l'émulateur à la fin) :

- `AppsMenuTest` remplace `AdultMenuAppsTest` : bouton absent sans appli et en édition, liste avec temps restant, appli sans temps désactivée.
- `BoardAdultBarTest` : nom de l'accompagnant affiché et lu ; « + » présent en mode accompagnant seulement.
- `BoardScreenLayoutTest`, `EditModeLifecycleTest`, `EditEntryTest`, `CaregiverGateTest` : adaptés (bouton Sauvegarde retiré, restaurer ouvre les Réglages).

## Vérifié dans le code avant de coder

- `createScreen` rend l'id du nouvel écran (`BoardRepository.kt:357`) ; `onScreenChosen` remplace la pile par cet id.
- `AppSession.stop` est appelé par `AppsViewModel.onResume`, `AppTimeService` (refus du premier plan, abandon après dix essais) et les échecs de `launchApp` : le rendu dans `stop` couvre tous les chemins.
- `endCaregiverMode` ferme les Réglages ; `isAwaitingDocument` empêche déjà qu'un sélecteur de document soit pris pour un départ.
- `AppIcon` (`CellFace.kt:182`) est `internal` au module : réutilisable depuis `apps/`.
