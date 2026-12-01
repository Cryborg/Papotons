# APPLIS : cases qui lancent une appli, avec un temps d'utilisation

> Révisé le 2026-12-01 par `docs/designs/TODO-68.md` : plus de case Appli, l'enfant lance ses applis depuis l'entrée Applis du menu Plus de la barre du bas, et l'adulte les choisit dans Réglages > Applis. Le décompte, la bulle, le retour et l'épinglage décrits ici restent.
>
> Révisé de nouveau le 2026-12-01 par `docs/designs/BAR-SHORTCUTS.md` : l'entrée Applis quitte le menu Plus pour un bouton Applis à gauche de Clavier, qui ouvre une liste déroulante (icône, nom, temps restant). Le temps réglé devient un **budget par jour**, par enfant et par appli, utilisable en plusieurs fois et rechargé à minuit (`AppUsageStore`) : chaque lancement dure le temps qui reste ce jour-là, réservé en entier au départ, la part non utilisée rendue au retour.

Demande de Franck (2026-11-30) : des boutons personnalisables qui lancent une appli validée par un adulte, idéalement avec un temps d'utilisation ; à la fin du temps, on revient sur Papotons.

Choix déjà faits par Franck (2026-11-30) :
- le bouton **désépingle**, lance l'appli, et Papotons **se réépingle** à son retour ;
- il accepte qu'une tablette protégée par un code **se verrouille** au désépinglage, et qu'Android **redemande la confirmation d'épinglage** à chaque retour.

Ce plan révise la décision du 2026-11-07 « seul Bureau désépingle » et la règle du test d'invariant 1 « aucune autorisation hors réseau » (voir § Décisions et docs touchées). Revu par `socle:plan-reviewer` (une passe, constats intégrés).

## Contrat

### Où vit le bouton : une case « Appli »

Une case d'un troisième genre, à côté de « Mot » et « Dossier » dans l'éditeur de case (`ui/edit/CellEditorDialog.kt`, section « Type de case », proposée pour une nouvelle case seulement : une case existante garde son genre, comme un dossier).

Pourquoi une case et pas un bouton d'une barre : la grille est ce que l'adulte personnalise déjà (place, picto, photo, couleur, dossier), le plan moteur de l'enfant y vit (invariant 3 : une case Appli se pose sur un emplacement libre et ne déplace rien), la sauvegarde `.obz` la transporte avec le reste, une case peut se ranger dans un dossier « Jeux », et chaque utilisateur a les siennes.

**Éditeur, genre « Appli »** :
- bouton « Choisir l'appli » : liste des applis du lanceur (icône et nom, triées par nom, Papotons exclue), en plein écran (`AppPickerDialog`, `DialogProperties(dismissOnClickOutside = false)`) ; chargée hors du fil principal ;
- le choix remplit le libellé s'il est vide (ou s'il valait le nom de l'appli précédente) ; l'adulte peut le changer ;
- **Temps d'utilisation**, puces : « 5 min », « 10 min », « 15 min », « 20 min », « 30 min », « 45 min », « 1 h » (défaut « 15 min »). Toujours un temps (point ouvert 2) : pas de clavier, pas de valeur à valider, cibles de 48 dp ;
- pas de champ « Ce que la case dit » : une case Appli ne parle pas, comme un dossier (point ouvert 3). La catégorie (couleur) reste ;
- l'image : celle de l'adulte (picto, photo, comme toute case) ; sans image, **l'icône de l'appli** ;
- « Enregistrer » sans appli choisie : refusé sur place, comme un libellé vide (« Choisissez une appli. ») ;
- autorisation « Afficher par-dessus les autres applis » absente : un encadré l'explique (« Pour ramener l'enfant sur Papotons à la fin du temps, Android demande d'autoriser Papotons à s'afficher par-dessus les autres applis. Dans la liste qui s'ouvre, choisissez Papotons. ») avec un bouton « Autoriser ». Enregistrer reste possible sans l'autorisation : la case est alors indisponible sur la grille.

L'éditeur est déjà derrière le contrôle des adultes (on n'y entre qu'en édition) : c'est l'écran d'explication demandé, sans écran de plus.

**Ouverture de la page d'Android** (`ACTION_MANAGE_OVERLAY_PERMISSION`) : par `rememberLauncherForActivityResult(StartActivityForResult())`, pour que son retour libère l'attente, sur le modèle de la photo :
- drapeau `isAwaitingOverlayPermission` dans `CellEditing`, compté dans `isAwaitingOtherApp` de `BoardRoute` (sinon le passage par `ON_STOP` termine l'édition et ferme l'éditeur) ;
- remis à faux à chaque `ON_START` et au retour ; un retour plus de `PHOTO_REQUEST_TIMEOUT_MS` après la demande termine l'édition comme une photo tardive (l'adulte est peut-être parti) ;
- l'autorisation se relit au retour et à chaque reprise ;
- appli épinglée : la page s'ouvre-t-elle dans la tâche épinglée ? À vérifier sur l'émulateur. Si elle est bloquée (violation silencieuse de l'épinglage), l'encadré le dit : « Si rien ne s'ouvre, quittez Papotons par le bouton Bureau, puis ouvrez Paramètres > Applis > Accès spécial > Superposition. » `ActivityNotFoundException` : même texte.
- Android 8.0 : `Settings.canDrawOverlays` peut rester faux juste après l'autorisation (bogue connu). À vérifier sur un émulateur API 26 ; repli s'il se confirme : relire par `AppOpsManager.checkOpNoThrow`.

**Sur la grille** :
- une case Appli porte une marque en haut à gauche (icône « ouvrir », comme la marque du dossier) ;
- **indisponible** (voir `appAvailability`) : la marque devient une icône barrée, couleur d'erreur ; un appui ne lance rien. TalkBack : « YouTube, appli » ou « YouTube, appli indisponible ». La raison s'écrit dans l'éditeur (« Cette appli n'est plus installée. », l'encadré de l'autorisation, ou « Un gestionnaire d'appareil verrouille cette tablette : Papotons ne peut pas ouvrir d'autre appli. ») ;
- la disponibilité et l'icône se relisent à chaque reprise de Papotons ; les icônes se chargent hors du fil principal et se gardent en mémoire (`InstalledApps`, comme `PictogramImages` : `LocalAppIcons` et `LocalAppIconLoader`) ;
- appui long : jamais la page des formes (`hasForms` et `onCellLongClick` excluent une case Appli, même en catégorie Verbe), rien.

### Modèle et stockage

- Domaine : `data class AppLink(val packageName: String, val minutes: Int)`. `Cell.app: AppLink?` et `CellContent.app: AppLink?` (sans valeur par défaut dans `CellContent`, comme `photoFile`). `Picture` ne change pas : `CellFace` dessine l'icône de l'appli quand la case n'a ni picto ni photo ; la phrase, la sauvegarde des mots et l'impression ne voient jamais d'icône d'appli.
- Une case n'est jamais à la fois dossier et appli : refus dans le DAO (`insertWord`, `updateCellContentAndFolderName` : appli sur une case à `linked_board_id` non nul, ou nouvelle appli sur un dossier) et dans `validate()` de la sauvegarde.
- Room : `cells.app_package TEXT` et `cells.app_minutes INTEGER`, nullables (valeur par défaut `null` dans `CellEntity`, le vocabulaire de base n'en a pas). **Version 7, `AutoMigration(from = 6, to = 7)`** : deux `ALTER TABLE cells ADD COLUMN`, aucune table recréée, aucune ligne ni position touchée (invariants 3 et 4). Schéma `7.json` exporté. `toDomain` : paquet sans minutes, ou minutes hors bornes, impossible par les gardes ; s'il arrive quand même, la case n'est pas une appli (`Log.w`).
- **Collision avec la branche voix** (`docs/designs/IDEE-6-voix.md`, qui a pris la version 6 par `AutoMigration(5, 6)` sur `profiles`) : réglée au merge du 2026-11-30, les applis passent en version 7 (`AutoMigration(6, 7)`, `7.json`), `MigrationTest` couvre 5 → 6 puis 6 → 7, et `RECOVERABLE_SCHEMAS` va jusqu'à 7.
- `BoardDao.updateCellContent` et `updateCellContentAndFolderName` écrivent aussi `app_package` et `app_minutes` (contenu, jamais la position).
- **Sauvegarde `.obz`** : `ext_papotons_app_package` et `ext_papotons_app_minutes` sur le bouton ; `readBoard` lit seulement. Les contrôles vivent dans `validate()` (export et restauration, une sauvegarde de Papotons se restaure toujours) : forme du nom de paquet (`APP_PACKAGE_NAME`, regex des noms de paquet Android, 255 caractères au plus), minutes dans `APP_MINUTES_RANGE` (1 à 60, une seule constante partagée par l'éditeur, la sauvegarde et la récupération), minutes sans paquet ou paquet sans minutes, paquet sur un dossier : refusé (`RefusalReason.Invalid`). Absents : un mot ou un dossier, comme avant. Le format reste en version 3 (ajout facultatif, comme `ext_papotons_exit_locked`). Restaurée sur une tablette où l'appli manque, la case est indisponible. L'icône ne part pas dans l'archive.
- **Copie de base corrompue** (`CorruptedCopyRecovery`, qui relit par `SELECT *`) : une case dont l'appli est brouillée (paquet de forme invalide, minutes hors bornes, l'un sans l'autre, appli sur un dossier) est **écartée entière** (`leaveOut("cell app")`), comme une case au lien de dossier brouillé (décision du 2026-11-30 : pas de case qui ne fait plus ce qu'elle promettait). Copie d'avant la version 7 : colonnes absentes, `null`.

### Le parcours

**La décision d'un appui** est une fonction pure, testée : `appTapDecision(isEditing, isBoardLoading, availability, isSessionRunning) : AppTap` → `OpenEditor`, `Ignore` (grille en chargement, session déjà en cours, case indisponible), ou `Launch`. `availability = appAvailability(isInstalled, canDrawOverlays, lockTaskMode)` → `Available`, `NotInstalled`, `ReturnNotAllowed` (pas d'autorisation), `KioskLocked` (`LOCK_TASK_MODE_LOCKED`, posé par un gestionnaire d'appareil : rien ne peut sortir).

**La session** : `AppSession`, singleton Hilt, tient l'échéance (`StateFlow<Long?>`, en `elapsedRealtime`). Elle est posée **de façon synchrone à l'appui** (un double appui dans la même image ne lance pas deux fois) et arrêtée par un seul `LifecycleResumeEffect` dans `BoardRoute`, à côté d'`ExitLockEffect` (pas dans `MainActivity`).

Pour l'enfant, hors édition, appui sur une case disponible (`Launch`) :

1. **Résoudre l'intent** : `packageManager.getLaunchIntentForPackage(paquet)`. Nul (désinstallée depuis la dernière reprise) : `Log.w`, rien d'autre, Papotons reste épinglée.
2. **Démarrer la session** : `AppSession.start(launch, durationMs, nowMs)`, pour le temps qui reste aujourd'hui (réservé en entier dans `AppUsageStore` avant de partir), puis `AppTimeService` (service au premier plan, type `specialUse`) par `ContextCompat.startForegroundService`, pendant que Papotons est au premier plan (permis : l'appli est visible [S5]). Le service appelle `startForeground` dès `onStartCommand`, pose la notification (dont l'appui ramène Papotons) et la **bulle** (fenêtre `TYPE_APPLICATION_OVERLAY`). `ForegroundServiceStartNotAllowedException` au démarrage : `Log.w`, session arrêtée, rien ne se lance.
3. **Désépingler** : `unpin(activity)` rend désormais un booléen (vrai si l'appli n'est plus épinglée). Faux (`SecurityException`, épinglage d'un autre) : `Log.w`, session arrêtée, rien ne se lance, Papotons reste épinglée. Tablette avec un code : Android verrouille ; le temps court déjà (accepté : quelques secondes).
4. **Lancer** l'intent. `ActivityNotFoundException` ou `SecurityException` : `Log.w`, session arrêtée et **réépinglage immédiat** (`pin(activity)` : Papotons est encore au premier plan, et `hasRequested` de `ExitLockEffect` vaut déjà vrai, il ne redemanderait pas seul).
5. **Pendant** : la bulle, ronde, 56 dp, en haut à droite, fixe (point ouvert 4), porte l'icône de Papotons et un anneau qui se vide ; un appui ramène Papotons. TalkBack : « Revenir à Papotons, il reste 4 minutes ». Elle laisse passer les appuis autour d'elle (`FLAG_NOT_FOCUSABLE`, `FLAG_NOT_TOUCH_MODAL`). L'échéance se vérifie chaque seconde par un `Handler` du service, **bulle ou pas** (une bulle refusée n'arrête pas le décompte).
6. **Fin du temps** : le service ouvre Papotons par `Intent(context, MainActivity::class.java)` avec `FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_REORDER_TO_FRONT` (ramène l'activité existante sans en créer une seconde, qui perdrait la phrase : à vérifier sur l'émulateur, lancé depuis le lanceur et depuis Android Studio). **La bulle reste**, passée à l'état « temps fini » (anneau vide), tant que Papotons n'a pas repris : si Android ou une surcouche bloque le retour, l'enfant a encore un bouton pour revenir, et l'appli garde une fenêtre visible. Le service relance le retour toutes les 30 s ; au bout de 5 min sans reprise, il s'arrête (`Log.w`) et retire la bulle. L'appli lancée reste en arrière-plan (Android ne laisse pas une appli en fermer une autre).
7. **Retour**, par quelque chemin que ce soit (bulle, échéance, notification, applis récentes, retour arrière) : la reprise de `BoardRoute` arrête la session (la séance est finie dès que l'enfant est revenu, point ouvert 6 ; la part non utilisée revient au budget du jour, qu'il peut reprendre plus tard), le service retire la bulle et s'arrête. `ExitLockEffect` redemande l'épinglage (`hasRequested` remis à faux au départ) : Android montre sa confirmation, que l'enfant peut refuser (accepté par Franck).

Ce que la reprise ne doit pas arrêter : rien. La page d'autorisation et l'appli photo ne s'ouvrent qu'en édition, où aucune session ne tourne (un appui y ouvre l'éditeur).

**Sorties et pannes** :

| Situation | Ce qui se passe |
|---|---|
| L'enfant appuie sur Accueil, ouvre une autre appli | La bulle reste par-dessus (sauf l'écran de verrouillage et quelques écrans système), le temps court ; à l'échéance, Papotons revient. |
| L'enfant revient par les applis récentes ou le retour arrière | Papotons reprend : session arrêtée, bulle retirée, épinglage redemandé. |
| L'appli lancée plante | L'enfant tombe sur le bureau (bulle présente, l'échéance ramène Papotons) ou sur Papotons (session arrêtée). |
| Écran éteint pendant la session | Le décompte suit `elapsedRealtime` ; au rallumage, une échéance dépassée ramène Papotons tout de suite (derrière l'écran de verrouillage). |
| Retour bloqué par Android ou une surcouche (MIUI et ses « fenêtres pop-up en arrière-plan ») | Bulle « temps fini » toujours là, nouvel essai toutes les 30 s, arrêt au bout de 5 min. `Log.w`. L'enfant reste dans l'appli si personne n'appuie sur la bulle. |
| Processus de Papotons tué | Rare avec le service. `START_NOT_STICKY` : pas de relance (Android 15 la refuserait sans bulle visible [S2]). Plus de bulle ni de retour ; limite assumée. |
| L'enfant arrête Papotons par le gestionnaire des tâches (Android 13+) | Même effet. Trou connu. |
| Autorisation retirée pendant la session | Android retire la bulle ; le retour est bloqué (comme plus haut, sans bulle). `addView` qui lève (`BadTokenException`, `SecurityException`) : `Log.w`, le décompte continue sans bulle. À la reprise, la case passe indisponible. |
| `startForeground` qui lève dans le service (`SecurityException`, type refusé) | `Log.w`, `stopSelf`, session arrêtée ; si l'appli est déjà lancée, pas de retour automatique. |
| Appli désinstallée | Case indisponible ; appui sans effet ; l'éditeur le dit. |
| Mode kiosque d'un gestionnaire d'appareil | Toutes les cases Appli indisponibles ; l'éditeur le dit. |
| Mise à jour Play de Papotons pendant la session | Le processus redémarre : comme un processus tué. |

### Permissions

| Quoi | Pour quoi | Obtention |
|---|---|---|
| `<queries>` sur `MAIN` + `LAUNCHER` | lister les applis du lanceur et lancer celle choisie, sans `QUERY_ALL_PACKAGES` | aucune ; pas de déclaration Play documentée pour `<queries>` [S9] |
| `SYSTEM_ALERT_WINDOW` | le retour à l'échéance (lancement d'activité depuis l'arrière-plan [S1]) et la bulle | accordée par l'adulte dans la page d'Android, depuis l'éditeur de case |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` | garder le processus vivant et non gelé pendant le décompte [S7] | normales, accordées à l'installation ; déclaration dans la Play Console [S10] |

Pas de `POST_NOTIFICATIONS` : le service tourne sans (la notification n'est alors visible que dans le gestionnaire des tâches) ; demander l'autorisation ferait une boîte de plus devant l'enfant.

**Ce que dit la doc Android** (lue le 2026-11-30 par un agent à travers un résumé de page : citations à recontrôler avant la publication) :
- [S1] Lancement depuis l'arrière-plan (Android 10+) : parmi les exemptions, « l'appli a l'autorisation `SYSTEM_ALERT_WINDOW` accordée par l'utilisateur », **sans** condition de fenêtre visible, ni en 15, ni en 16, ni en 17. <https://developer.android.com/guide/components/activities/background-starts>
- [S2] Android 15 : la condition « fenêtre `TYPE_APPLICATION_OVERLAY` visible » vise le **démarrage d'un service au premier plan depuis l'arrière-plan** par une appli qui a `SYSTEM_ALERT_WINDOW`, pas le lancement d'activité ; nous démarrons le service au premier plan. Même page : « Block non-visible windows from being considered for background activity launches » (exemption « fenêtre visible »). <https://developer.android.com/about/versions/15/behavior-changes-15>
- [S3] Android 16 et 17 : rien sur les fenêtres par-dessus, les services au premier plan ou l'épinglage ; Android 17 durcit `PendingIntent` et `IntentSender` (le retour est un `startActivity` direct du service ; la notification passe par un `PendingIntent` que l'utilisateur touche, cas permis) et propose une protection contre le détournement de tâche (`allowCrossUidActivitySwitchFromBelow`), à activer volontairement, que nous n'activons pas. Android 16 : `StrictMode.detectBlockedBackgroundActivityLaunch()`. <https://developer.android.com/about/versions/17/behavior-changes-all>
- [S4] Type `specialUse` : permission `FOREGROUND_SERVICE_SPECIAL_USE`, propriété `PROPERTY_SPECIAL_USE_FGS_SUBTYPE`, valeurs relues par Play. `shortService` : environ 3 minutes, puis `onTimeout()` et ANR. <https://developer.android.com/develop/background-work/services/fgs/service-types>
- [S5] Un service au premier plan peut démarrer quand l'appli est visible. <https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start>
- [S6] `ACTION_MANAGE_OVERLAY_PERMISSION` : l'URI du paquet n'est prise en compte qu'avant Android 11 ; une activité peut manquer. <https://developer.android.com/reference/android/provider/Settings#ACTION_MANAGE_OVERLAY_PERMISSION>
- [S7] Gel des processus en cache (Android 14+, 10 s après l'entrée en cache) ; un service au premier plan rend le processus visible ; rien ne dit qu'une fenêtre par-dessus seule en protège. <https://source.android.com/docs/core/perf/cached-apps-freezer>, <https://developer.android.com/guide/components/activities/process-lifecycle>
- [S8] Épinglage : `stopLockTask` n'agit que depuis l'activité qui a épinglé (la nôtre, au premier plan au moment de l'appui). <https://developer.android.com/work/dpc/dedicated-devices/lock-task-mode>
- Non confirmé par une source officielle : Android Go refuserait `SYSTEM_ALERT_WINDOW` (les cases Appli y restent indisponibles) ; les « paramètres restreints » d'Android 13+ ne viseraient que les applis installées hors d'un magasin (à vérifier sur la tablette de Franck, installée par adb).

**Ce que disent les règles Play** :
- [S10] Services au premier plan : chaque type se déclare dans « Contenu de l'appli », **avec une vidéo** ; `specialUse` « seulement dans des cas limités », quand aucun autre type ne convient ; la fonction doit être lancée ou perçue par l'utilisateur, arrêtable par lui, et ne durer que le temps nécessaire. <https://support.google.com/googleplay/android-developer/answer/13392821>, <https://support.google.com/googleplay/android-developer/answer/9888379>
- [S11] `SYSTEM_ALERT_WINDOW` : pas de déclaration ; envoyer l'utilisateur à la page d'Android. <https://support.google.com/googleplay/android-developer/answer/9888170>
- [S12] Familles : aucune règle trouvée sur le lancement d'autres applis ; ici l'adulte choisit l'appli derrière le contrôle. <https://support.google.com/googleplay/android-developer/answer/9893335>
- [S9] Visibilité des paquets : `<queries>` suffit. <https://developer.android.com/training/package-visibility/declaring>
- Écartés pour leurs règles : `USE_EXACT_ALARM` (applis d'alarme et d'agenda), `USE_FULL_SCREEN_INTENT` (appels et alarmes). <https://developer.android.com/develop/background-work/services/alarms/schedule>

**Publication** (par Franck, au prochain `/deploy`) : déclaration `specialUse` dans la Play Console avec la vidéo du parcours. Un refus de Google bloque **toute** mise à jour tant que le service est dans le manifeste : passer d'abord par la piste de test fermé (point ouvert 1). « Sécurité des données » inchangée (la liste des applis est lue sur l'appareil, rien ne sort : invariant 1) ; la page de confidentialité gagne une phrase : « Papotons lit la liste des applis installées pour que l'adulte en choisisse une ; elle ne quitte jamais l'appareil. »

### Décisions et docs touchées

- `docs/TODO.md` § Décisions actées :
  - entrée du 2026-11-07 « sortie protégée par utilisateur » : « Seul Bureau désépingle » devient « Bureau et les cases Appli désépinglent (révisé le 2026-11-30, `docs/designs/APPLIS.md`) » ;
  - nouvelle décision du 2026-11-30, cases Appli : troisième genre de case, toujours un temps d'utilisation, retour par un service au premier plan et l'autorisation de s'afficher par-dessus, verrouillage et confirmation d'épinglage acceptés, et **trois autorisations de plus que le réseau** (`SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`), qui ne collectent rien et ne coûtent rien (invariant 1 tenu).
- `InvariantsTest` (`allowedPermissions`) : ces trois autorisations exactes, avec la raison en une ligne. Le test reste rouge pour toute autre.
- `docs/designs/BARRE-BUREAU.md`, § Épinglage : « seul le bouton Bureau désépingle » devient « le bouton Bureau et les cases Appli désépinglent (`docs/designs/APPLIS.md`) » ; le reste est inchangé. Le commentaire d'`ExitLockEffect` suit.

### Fichiers touchés

- `domain/Board.kt` (`AppLink`, `Cell.app`, `CellContent.app`) ;
- `data/board/{CellEntity,BoardWithCells,BoardDao,BoardRepository}.kt`, `data/PapotonsDatabase.kt`, `app/schemas/…/7.json` ;
- `backup/{BackupArchive,CorruptedCopyRecovery}.kt` ;
- nouveau paquet `apps/` : `InstalledApps.kt` (liste du lanceur, icônes en cache, intent de lancement, singleton Hilt), `AppSession.kt` (échéance, singleton), `AppTime.kt` (logique pure : temps restant, part de l'anneau, `appAvailability`, `appTapDecision`), `AppTimeService.kt` (service, notification, bulle, retour), `ReturnBubble.kt` (une `View` dessinée à la main : Compose dans une fenêtre de service demande de fabriquer un cycle de vie, pour un rond et un arc) ;
- `ui/board/ExitLock.kt` (`unpin` rend un booléen, `pin` partagé, `launchApp` à côté de `leaveToHomeScreen`), `BoardScreen.kt` (`BoardRoute` : appui d'une case Appli, reprise qui arrête la session, attente de la page d'autorisation), `CellFace.kt` et `CommunicationGrid.kt` (marque, icône, appui long), `BoardViewModel.kt` (`onCellClick` et `onCellLongClick` ignorent une case Appli hors édition), `CellEditing.kt` (genre de la nouvelle case, attente de l'autorisation) ;
- `ui/edit/CellEditorDialog.kt` (`onSave(CellContent, CellKind)` à la place de `asFolder`, section appli, `Saver` du brouillon de l'appli), nouveau `ui/edit/AppPickerDialog.kt` ;
- `AndroidManifest.xml` (`<queries>`, autorisations, `<service>` et sa propriété) ;
- ressources : `values/strings_apps.xml`, icônes `ic_open_in_new` et `ic_block`, canal de notification ;
- tests : `InvariantsTest`, `FakeBoardDao` (surcharge de `updateCellContent`), les quelque 70 appels à `CellContent(` des tests (champ `app = null`), `EditModeLifecycleTest`, et les tests du plan ;
- `docs/TODO.md`, `docs/designs/BARRE-BUREAU.md`, `docs/confidentialite.html`.

**Branches voisines** : `impression-grille` touche aussi `CellFace.kt`, `CommunicationGrid.kt`, `BoardScreen.kt` (conflits de texte à la fusion ; `Picture` inchangé, son `when` reste exhaustif ; une case Appli sans image s'imprime en texte seul) ; `voix-utilisateur` touche `PapotonsDatabase.kt`, `BackupArchive.kt`, `CorruptedCopyRecovery.kt`, `BoardDao.kt`, `BoardRepository.kt`, `MigrationTest.kt` (voir la collision de version).

### Invariants

- **1** : aucun réseau, aucun SDK ; la liste des applis reste sur l'appareil ; trois autorisations locales de plus, actées et gardées par `InvariantsTest`.
- **2** : parler ne dépend ni du réseau ni de l'appli lancée.
- **3** : une case Appli se pose sur un emplacement libre et ne bouge que par l'adulte ; marque et disponibilité ne changent pas sa taille ; la migration ne touche aucune position.
- **4** : migration par ajout de colonnes nullables ; l'export garde l'appli et son temps, ses contrôles sont ceux de la restauration (`validate()`) ; une sauvegarde d'avant se restaure telle quelle.
- **5** : inchangé.

## Envisagé et écarté

- **Retour par une alarme exacte, sans service ni bulle** (`SCHEDULE_EXACT_ALARM` + `SYSTEM_ALERT_WINDOW`) : pas de déclaration Play, mais deux autorisations spéciales, rien pour revenir plus tôt, rien qui montre le temps qui passe. Repli si Google refuse `specialUse`. Une alarme inexacte peut arriver plusieurs minutes en retard.
- **Bulle sans service** : rien ne dit qu'une fenêtre par-dessus protège du gel [S7].
- **`shortService`** : 3 minutes au plus [S4].
- **Lancer l'appli dans la tâche épinglée, sans désépingler** : la plupart des applis ouvrent leur propre tâche, que l'épinglage bloque sans rien dire. Écarté par Franck.
- **« Sans limite »** : sans échéance ni bulle, c'est une sortie libre et définitive pour un utilisateur protégé (la décision « sortie protégée » tomberait par une case). Le garder demanderait soit de l'interdire aux utilisateurs protégés (une case qui dépend d'une option qui change après coup), soit une bulle sans fin. Point ouvert 2.
- **Livrer en deux temps** (« Sans limite » d'abord, sans service ni déclaration) : tombe avec « Sans limite ».
- **Bouton dans une barre** : hors du plan moteur, pas sauvegardé avec les grilles, barres d'épaisseur fixe.
- **`Picture.AppIcon`** : chaque `when` sur `Picture` (phrase, mots gardés, éditeur, impression) devrait traiter un cas qui n'y arrive jamais.
- **Type scellé `CellAction` (mot, dossier, appli)** : plus juste, mais réécrit tout ce qui lit `linkedBoardId` pour un troisième cas ; l'exclusion est tenue par le DAO et `validate()`, et testée.
- **Garder la case abîmée comme un mot** à la récupération : contraire à la décision du 2026-11-30.
- **Champ libre pour les minutes**, **bulle déplaçable** (V2 si elle gêne une appli), **fermer l'appli lancée** (impossible sans autorisation système), **`POST_NOTIFICATIONS`**, **garder l'activité plutôt que le paquet** (une mise à jour de l'appli la casserait), **écran des autorisations dans les Réglages** (mécanisme parallèle à l'éditeur), **format de sauvegarde en version 4** (seule une version d'avant y gagnerait), **arrêter la session dans `MainActivity`** (la reprise de `BoardRoute` suffit, à côté de l'épinglage).

## Observabilité

- Appui sur une case indisponible : `Log.i` avec l'id de la case et la raison (`NotInstalled`, `ReturnNotAllowed`, `KioskLocked`), jamais le nom de l'appli ni le libellé.
- Intent nul, `ActivityNotFoundException`, `SecurityException` au lancement, désépinglage refusé : `Log.w` avec la classe de l'exception ; session arrêtée, Papotons épinglée.
- Service : démarrage refusé, `startForeground` qui lève, bulle refusée : `Log.w`.
- Retour : `Log.i` « return requested » avec le retard sur l'échéance ; nouvel essai : `Log.i` avec son rang ; abandon après 5 min : `Log.w`. Un retour bloqué ne lève pas : en build de debug, `StrictMode.detectBlockedBackgroundActivityLaunch()` (Android 16+) le signale.
- L'adulte voit les pannes durables sur la grille (case indisponible) et leur raison dans l'éditeur.

## Retries et limites

Aucun réseau. Un lancement raté se refait par un nouvel appui (la session est arrêtée sur tout échec, l'appui suivant n'est jamais ignoré à tort). Le retour à l'échéance se retente toutes les 30 s, 10 fois au plus (`startActivity` vers notre propre activité : idempotent). Le décompte tourne chaque seconde, seulement pendant une session.

## Plan de test

**JVM** (chaque test dit ce qu'il attrape) :
- `AppTimeTest`, temps : échéance exacte (finie), une milliseconde avant (pas finie : rougit avec `>` au lieu de `>=`), échéance dépassée (retard mesuré) ; minutes affichées arrondies au-dessus (4 min 1 s → 5) ; part de l'anneau asymétrique (3 min restantes sur 10 → 0,3 : rougit si inversée) ; nouvel essai du retour au rang 10 puis abandon.
- `AppTimeTest`, `appAvailability` : désinstallée (prime sur l'autorisation et le kiosque), kiosque, sans autorisation, tout bon.
- `AppTimeTest`, `appTapDecision` : en édition → éditeur (même indisponible), grille en chargement → rien, session en cours → rien, indisponible → rien, sinon → lancement. Rougit si l'on retire n'importe laquelle des gardes.
- `BackupArchiveTest` : aller-retour d'une case Appli à côté d'un mot et d'un dossier, et un export qui contient une case Appli passe `validate()` ; refus dans `validate()` : paquet invalide, minutes 0 et 61, minutes sans paquet, paquet sans minutes, paquet sur un dossier, valeur non textuelle ; absents : mot.
- `CorruptedCopyRecoveryTest` : appli brouillée → case écartée (et sa place libre) ; copie d'avant la version 7 → mot.
- `BoardRepositoryTest` / `BoardEditingTest` : `addWord` d'une case Appli écrit paquet et minutes ; `updateCell` change appli et temps, jamais la position ; appli sur un dossier refusée (ajout et modification).
- `BoardViewModelTest` : hors édition, un appui sur une case Appli ne dit rien et n'ouvre rien ; un appui long sur une case Appli en catégorie Verbe n'ouvre pas les formes ; en édition, l'appui ouvre l'éditeur.
- `InvariantsTest` : rouge pour une autorisation hors de la liste.

**Instrumentés** (émulateur seul, `ANDROID_SERIAL=emulator-5554`) :
- `MigrationTest` 5 → 6 : cases comptées identiques, positions, photos, textes dits et dossiers identiques, `app_package` nul partout.
- `BoardDaoTest` : `updateCellContent` écrit l'appli d'une case seulement ; appli sur un dossier refusée.
- `EditModeLifecycleTest` : l'attente de la page d'autorisation garde l'édition au passage par `ON_STOP`, un retour tardif la termine, un `ON_START` libère l'attente.
- Compose : « Appli » proposé pour une nouvelle case seulement ; le choix remplit le libellé vide ; « Enregistrer » sans appli refusé ; une case Appli et sa marque indisponible ne bougent aucune voisine.

**À la main sur l'émulateur (API 37, et API 26 pour `canDrawOverlays`)** : liste des applis ; case sans autorisation (marquée, appui sans effet) ; page d'autorisation depuis l'éditeur, appli épinglée ; appui : désépinglage, lancement, bulle ; retour par la bulle, par la notification ; échéance (1 min, réglée par un test) ; Accueil pendant la session puis échéance ; écran éteint à l'échéance ; réépinglage et sa confirmation ; code posé : verrouillage au départ, l'appli lancée devant au déverrouillage ; retour qui ne recrée pas l'activité (phrase gardée), lancé depuis le lanceur et depuis Android Studio.

**Reste pour la tablette de Franck** : verrouillage par code, confirmation d'épinglage au retour devant l'enfant, retour automatique d'une vraie appli (YouTube Kids, un jeu), bulle par-dessus une appli plein écran, écran éteint longtemps, « paramètres restreints » pour une appli installée par adb, surcouche du constructeur.

## Points tranchés par Franck le 2026-11-30

Toutes les recommandations retenues : service au premier plan `specialUse` et bulle, première publication sur la piste de test fermé ; toujours un temps ; une case Appli ne parle pas ; bulle en haut à droite, fixe ; durées 5, 10, 15, 20, 30, 45 min et 1 h, 15 min par défaut ; tout retour termine le temps ; trois autorisations de plus, compatibles avec l'invariant 1.

## Écarts de l'implémentation au plan

- **Pas de `CellKind`** : l'éditeur garde `onSave(CellContent, asFolder)`. Une case Appli s'écrit comme un mot (`addWord`), son appli voyage dans `CellContent.app` ; un troisième genre ne changeait rien à l'écriture et touchait tous les tests d'édition. Le genre de la nouvelle case reste local à l'éditeur (`NewCellKind`).
- **Attente de la page d'autorisation libérée à `ON_START`**, pas par un `StartActivityForResult` : la page d'Android peut s'ouvrir dans sa propre tâche et rendre un résultat avant même le passage de Papotons par `ON_STOP`. Le retard se mesure au retour (`CellEditing.onReturnToForeground`).
- **Disponibilité, icônes et liste** fournies par `MainActivity` (`LocalAppAvailability`, `LocalAppIcons`, `LocalAppIconLoader`), comme les pictos et les photos ; `AppsViewModel` porte la session, l'intent de lancement et la relecture à la reprise.
- **Notification fixe** (« Touchez pour revenir à Papotons. ») : le temps restant se lit sur la bulle.
