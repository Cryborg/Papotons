# IDEE-6 (partie voix) : une voix de lecture par utilisateur

Demande de Franck (2026-11-30) : dans les Réglages, derrière le contrôle des adultes, choisir la voix de chaque utilisateur parmi les voix françaises installées, avec un bouton pour l'écouter. Par défaut, la voix automatique d'aujourd'hui. Le reste d'IDEE-6 (anti-rebond, retour à l'accueil, prononciation mot par mot, choix du moteur) n'est pas dans ce plan.

## Contrat et fichiers touchés

**Comportement.**
- Accueil des Réglages, section « Pour Léo » (réglages de l'utilisateur ouvert, comme « Écrans » et « Quitter verrouillé ») : une ligne « Voix », résumé = la voix choisie (« Automatique », ou « Voix 2 »). Elle ouvre la sous-page `SettingsPage.Voice` (titre « Voix (Léo) »). Même forme que « Écrans » : un réglage de l'utilisateur ouvert ; on change d'utilisateur par la carte du haut. La modale de l'utilisateur (nom, suppression) n'est pas touchée.
- Sous-page : une explication, puis un groupe radio dans une carte : « Automatique » (résumé « La voix par défaut de la tablette »), puis une ligne par voix française hors ligne installée : « Voix 1 », « Voix 2 »… avec en résumé le pays (« France », « Canada ») et le genre quand le moteur le donne (« France, voix de femme »). À droite de chaque ligne, un bouton « Écouter » (icône lecture, description « Écouter : Voix 2 ») qui dit une phrase d'essai (« Bonjour, je parle avec cette voix. ») dans cette voix, sans rien choisir. Toucher la ligne choisit la voix (écrit tout de suite, comme le choix d'un utilisateur).
- Aucune voix listée (moteur absent, sans voix française hors ligne, ou pas encore prêt) : seule « Automatique », sans « Écouter » ; une phrase le dit. Une voix choisie n'est alors ni annoncée perdue ni remplacée à l'écran (rien n'est coché pour elle) : la liste n'est pas connue. Le résumé de l'accueil dit « Voix choisie ».
- Voix choisie absente de la liste (désinstallée, moteur changé) : « Automatique » est cochée et une phrase le dit (« La voix choisie n'est plus sur la tablette : la voix automatique la remplace. »). Le choix enregistré reste (si la voix revient, elle resert) jusqu'à un nouveau choix.
- La voix suit l'utilisateur ouvert : ouvrir un autre utilisateur change la voix au mot suivant. Une voix absente au moment de parler retombe sur la voix automatique, sans planter ni couper la parole.

**Numérotation.** Les voix proposées sont françaises seulement (la langue de `speech_language_tag`), hors ligne, sans les alias « legacySetLanguageVoice » du moteur de Google (doublons de sa voix par défaut, nommés « fr-FR-language »). Elles sont triées par pays (le pays de `speech_language_tag` d'abord), puis par nom du moteur : l'ordre ne bouge pas tant que les voix installées ne changent pas. Le nom brut du moteur (« fr-fr-x-frb-local ») n'est jamais affiché. Genre : Android n'a pas d'API pour ça ; on lit les `features` de la voix (un élément « female » ou « male », casse ignorée). Le moteur de Google ne le donne pas : pas de genre affiché chez lui.

**Moteur (`speech/`).**
- `VoiceOption` gagne `gender: VoiceGender?` (`Female`, `Male`).
- Pur (`VoiceSelection.kt`, testé sur la JVM) :
  - `offlineVoicesOf(available, wanted): List<VoiceOption>` : les voix hors ligne de la langue (même règle `suits` que `chooseOfflineVoice`), dans l'ordre de numérotation ;
  - `resolveVoice(preferred: String?, offline: List<VoiceOption>, automatic: String?): String?` : `preferred` s'il est dans `offline`, sinon `automatic` ;
  - `voiceGender(features: Set<String>?): VoiceGender?`.
- `SpeechEngine.configure(): EngineSetup` (au lieu de `Boolean`) : `EngineSetup(hasLocalVoice, voices)`. Après le choix automatique d'aujourd'hui (`ensureOfflineVoice`, ordre du moteur inchangé pour départager), le moteur retient la voix automatique et la liste hors ligne. `voices` est vide sans voix locale. La voix de l'utilisateur est posée ensuite par `useVoice` (un seul chemin).
- `SpeechEngine.useVoice(name: String?)` : applique `resolveVoice` (repli sur l'automatique, `Log.w` avec le nom demandé). Un `RuntimeException` du moteur est attrapé et journalisé : la voix d'avant reste, la parole continue.
- `SpeechEngine.refreshVoices(): List<VoiceOption>` : relit les voix (une voix installée ou retirée pendant que l'appli dormait) et remet la voix voulue. Appelé à chaque `ON_START` par `BoardViewModel.recoverSpeech`.
- `SpeechEngine.preview(text, voiceName)` : `stop()` d'abord (le service charge une voix dans la file de l'appli, qu'un `QUEUE_FLUSH` jetterait), `setVoice(candidate)` (échec : rien n'est dit, journal), `speak(QUEUE_ADD)` sous un id `preview-…`, puis remet la voix de l'utilisateur (échec journalisé). La voix d'un énoncé part avec lui (son nom est dans la requête) : la remettre juste après ne change pas l'essai. L'erreur asynchrone d'un essai est seulement journalisée : elle ne rend pas la parole indisponible. Rend faux si `speak` est refusé.
- `Speaker` gagne `voices: StateFlow<List<VoiceOption>>` (vide hors `Ready`), `useVoice(name)` et `preview(text, voiceName)`.
- `RecoveringSpeaker` : retient la voix voulue (`preferredVoice`), la passe par `engine.useVoice` à chaque moteur prêt (donc à chaque moteur recréé) et dès qu'elle change en `Ready`. Disjoncteur : une erreur d'énoncé en `Ready` avec une voix choisie met la voix automatique jusqu'au prochain moteur ou à la prochaine relecture des voix (`refreshVoices`, à chaque retour dans l'appli) (`Log.w`), au lieu de passer en `Unavailable`, et redit aussitôt, avec elle, le mot raté et ceux pas encore finis ; une seconde erreur sur un mot redit suit le chemin d'aujourd'hui. Une voix choisie qui casse ne fait donc jamais taire l'appli. `voices` prend la liste de chaque `configure` réussi, et redevient vide dès que le statut quitte `Ready`. `preview` : seulement en `Ready` ; ailleurs ignoré (la page ne propose « Écouter » que pour des voix listées, donc vues en `Ready`) ; un refus du moteur passe par le chemin d'un mot refusé (`utter` : recréation, puis `Unavailable`), jamais un silence muet.

**Stockage.**
- `profiles.voice_name TEXT` nullable (`null` = automatique). Room version 6, `AutoMigration(from = 5, to = 6)` : comme les migrations 1 → 2 et 2 → 3, Room écrit un simple `ALTER TABLE profiles ADD COLUMN voice_name TEXT` (aucune table recréée, aucune ligne touchée : invariant 4). Schéma `6.json` exporté.
- `ProfileEntity.voiceName: String? = null` (valeur par défaut comme `isExitLocked`). `domain.Profile.voiceName: String?`, sans défaut.
- `BoardDao.setVoice(profileId, voiceName)` ; `BoardRepository.setVoice` dans `write {}` comme `setExitLocked` : le choix part dans la sauvegarde, la pastille « non sauvegardé » s'allume ; `ProfileNotFoundException` si 0 ligne.
- `.obz` : clé `ext_papotons_voice` sur chaque utilisateur du manifeste, écrite seulement si non nulle, relue à la restauration. Absente (sauvegarde d'avant) : automatique. Une valeur vide ou plus longue que `MAX_VOICE_NAME_LENGTH` se lit `null` (`storableVoiceName`, une seule règle pour l'archive, la copie corrompue et l'écriture du dépôt, qui la refuse par `require`) : une préférence hors bornes ne refuse pas l'archive. Une valeur qui n'est pas du texte est refusée comme toute clé (`stringOrNull`).
- Copie de base corrompue (`CorruptedCopyRecovery.recoverProfiles`) : `voice_name` relu par `readableText` puis `storableVoiceName` (absent d'une copie d'avant la version 6 : `null`) ; `RECOVERABLE_SCHEMAS` va jusqu'à 6 ; un id d'utilisateur relu deux fois retombe sur l'automatique comme il retombe sur le nom de repli.

**ViewModels et UI.**
- `BoardViewModel` (touché au minimum, d'autres sessions y travaillent) : un collecteur dans `init` qui suit la voix de l'utilisateur ouvert (`observeProfiles` × `openProfileId`, utilisateur introuvable ignoré, `distinctUntilChanged`) et appelle `speaker.useVoice` ; `recoverSpeech` relit aussi les voix ; `val voices = speaker.voices` ; `fun onVoicePreview(text, voiceName)` : l'écran lit `voice_sample` et le passe (pas de `Context` dans le ViewModel).
- `ProfilesViewModel.onVoiceChosen(profileId, voiceName)` : `work.run(ProfileFailure.VoiceNotSaved, …)`. Échec affiché sur la page Voix.
- `ui/settings/VoicePage.kt` (nouveau) : la sous-page. `SettingsPage.Voice`, titre dans `pageTitle`, ligne sur l'accueil, `SettingsContent.voices`, `VoiceActions(onChosen, onPreview)`.
- `BoardScreen.BoardSettingsDialog` : branche `voices` et `VoiceActions`.
- Chaînes dans `res/values/strings_voice.xml`, sans tiret cadratin. Pas de modale nouvelle.

**Fichiers.** `speech/{VoiceSelection,SpeechEngine,AndroidSpeechEngine,Speaker,RecoveringSpeaker}.kt`, `domain/Profile.kt`, `data/profile/ProfileEntity.kt`, `data/PapotonsDatabase.kt`, `data/board/{BoardDao,BoardRepository}.kt`, `data/backup/{BackupArchive,CorruptedCopyRecovery}.kt`, `ui/board/{BoardViewModel,BoardScreen}.kt`, `ui/settings/{SettingsPage,SettingsDialog,ProfilesViewModel,ProfilesPage,VoicePage}.kt`, `res/values/…`, `res/drawable/ic_play_arrow.xml` (si absent), `app/schemas/…/6.json`, `docs/TODO.md` (IDEE-6), tests.

**Invariants.**
1. Rien de réseau : la liste ne contient que des voix hors ligne (`isOffline`), aucune dépendance.
2. Parler ne dépend jamais du réseau : une voix choisie n'est appliquée que si elle est dans la liste hors ligne du moment ; sinon voix automatique (elle-même hors ligne d'abord, règle d'aujourd'hui). Une erreur du moteur pendant le choix laisse la voix d'avant et la parole.
3. Rien ne bouge dans les grilles.
4. Migration par ajout de colonne nullable (vérifiée par `MigrationTest` 5 → 6) ; la voix part dans le `.obz` et en revient ; une sauvegarde d'avant se restaure (automatique).
5. Inchangé.

## Envisagé et écarté

- Choix de la voix dans la modale de l'utilisateur (`ProfileDialog`) : elle sert au nom et à la suppression ; une liste de voix avec écoute la surchargerait. Une sous-page de l'utilisateur ouvert imite « Écrans ».
- Un ViewModel de voix avec son propre `Speaker` : un second moteur lié tant que l'activité vit, pour lister les mêmes voix. Le moteur de la grille sert déjà.
- Bouton « Valider » séparé : toucher une ligne choisit, comme partout dans les Réglages ; l'écoute se fait sans choisir.
- Retirer le choix enregistré quand la voix disparaît : une voix revenue (mise à jour du moteur) resservirait ; on garde et on affiche le repli.
- Choix du moteur TTS, débit, hauteur : reportés (reste d'IDEE-6).
- `AutoMigration` plutôt que migration manuelle : l'ajout d'une colonne nullable ne recrée pas la table (contrairement à 3 → 4 et 4 → 5, qui touchaient `boards` avec clé étrangère ou recopiaient des données).
- Nom du moteur affiché en secours : illisible pour un adulte ; « Voix N » suffit avec l'écoute.

## Observabilité

- Voix demandée absente au moment de l'appliquer : `Log.w` « Voice <nom> not installed, automatic voice used ». Pas de signal à l'adulte hors de la page Voix (où le repli est écrit) : l'enfant parle quand même.
- `setVoice` du moteur qui rend une erreur : `Log.w` avec le code ; exception : `Log.w` avec l'exception ; la voix d'avant reste.
- Essai refusé : chemin d'un mot refusé (journal + recréation + statut). Essai en échec asynchrone : `Log.w` seulement.
- Voix choisie qui fait échouer un énoncé : `Log.w` avec le nom et le code d'erreur, voix automatique jusqu'au prochain moteur ou à la prochaine relecture des voix, et le mot raté redit avec elle.
- Écriture du choix ratée : `ProfileFailure.VoiceNotSaved`, message sur la page Voix, `Log.e` par `SettingsWork`.
- Migration 5 → 6 qui échoue : Room lève à l'ouverture, base d'avant intacte (transaction).

## Retries et limites

Aucun réseau, aucun service externe : sans objet. Le moteur local suit les règles de rétablissement existantes (`RecoveringSpeaker`).

## Plan de test

JVM :
- `VoiceSelectionTest` : `offlineVoicesOf` garde les voix hors ligne de la langue, écarte réseau et autre langue, et ordonne pays exact d'abord puis nom (entrée en désordre asymétrique, 3 voix) ; `resolveVoice` rend la voix voulue présente, l'automatique quand la voulue est absente, quand elle est réseau (donc absente de la liste), et quand rien n'est voulu ; `voiceGender` (female, MALE, aucun, `null`). Casse : inverser le tri ou retirer le filtre réseau fait rougir.
- `RecoveringSpeakerTest` : la voix voulue avant l'init va au moteur prêt (et rien avant) ; sans voix de la langue, aucune voix posée ; une erreur avec une voix choisie met l'automatique sans couper la parole, une seconde rend indisponible ; la voix en échec reste écartée pour ce moteur seulement ; `refreshVoices` reprend la liste, rien pendant l'init ; recréée après un refus, le nouveau moteur la reçoit aussi ; `useVoice` en `Ready` va au moteur ; `voices` suit `configure` et se vide en `Unavailable` ; `preview` en `Ready` part au moteur, ignoré en `Initializing` ; un essai refusé recrée le moteur.
- `BoardProfilesTest` : `setVoice` change la voix d'un seul utilisateur, allume « non sauvegardé », `ProfileNotFoundException` sur un id absent.
- `BackupArchiveTest` : aller-retour avec deux utilisateurs dont un seul a une voix (asymétrique) ; manifeste sans clé → `null` ; valeur non texte refusée ; valeur vide ou trop longue → `null` sans toucher à l'autre utilisateur, la plus longue admise passe.
- `CorruptedCopyRecoveryTest` (s'il couvre déjà les colonnes d'utilisateur) : `voice_name` relu.
- `ProfileSwitchTest` : Léo avec une voix, Anna l'automatique ; aller-retour : le speaker reçoit Léo, rien, Léo. `BoardViewModelTest` : `recoverSpeech` relit les voix.
- `ProfilesViewModelTest` : la voix s'enregistre pour un seul utilisateur, une écriture refusée est signalée.

Instrumentés (émulateur `emulator-5554`) :
- `MigrationTest.version5ProfilesGainTheAutomaticVoiceWithoutLosingAnything` : base 5 avec deux utilisateurs, grilles et cases ; migration vers 6 validée ; utilisateurs, grilles et cases comptés identiques ; `voice_name` nul partout.
- `SettingsDialogTest` : choisir et écouter une voix, voix choisie disparue (Automatique cochée, phrase), liste vide (rien à écouter), voix choisie avant la liste (rien coché, rien d'annoncé perdu).

À vérifier sur la tablette (pas automatisable ici) : l'écoute de chaque voix, la voix qui change à l'ouverture d'un autre utilisateur, le repli après désinstallation d'une voix (et sa reprise au retour au premier plan), l'absence des alias de Google dans la liste, le genre affiché selon le moteur, et que le moteur garde bien la voix d'un essai après la remise de la voix de l'utilisateur.
