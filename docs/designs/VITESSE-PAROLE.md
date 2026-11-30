# VITESSE-PAROLE : une vitesse de parole par utilisateur

Retour de test relayé par Franck (2026-11-30) : « par utilisateur, pouvoir régler la vitesse d'élocution ». Suite naturelle de la voix par utilisateur (`IDEE-6-voix.md`), dont ce plan imite la forme.

## Contrat et fichiers touchés

**Comportement.**
- Page « Voix (Léo) » des Réglages (derrière le contrôle des adultes, réglage de l'utilisateur ouvert) : sous la carte des voix, une section « Vitesse » avec une carte de cinq lignes radio : « Très lente », « Lente », « Normale » (résumé « Celle de la tablette »), « Rapide », « Très rapide ». Chaque ligne a son bouton « Écouter » (même forme que les voix : la ligne choisit, le bouton fait entendre sans choisir). Défaut : « Normale ».
- La ligne « Voix » de l'accueil des Réglages résume les deux : « Voix 2 », ou « Voix 2, lente » quand la vitesse n'est pas normale.
- « Écouter » d'une voix fait entendre cette voix à la vitesse de l'utilisateur ; « Écouter » d'une vitesse fait entendre la voix de l'utilisateur à cette vitesse.
- La vitesse suit l'utilisateur ouvert, au mot suivant, comme la voix. Elle vaut aussi sans voix française locale (voix réseau, `LanguageMissing`), contrairement au choix de voix.
- Vitesse = facteur appliqué au débit de la tablette (`Settings.Secure.TTS_DEFAULT_RATE`, réglage d'Android) : « Normale » garde exactement le débit d'aujourd'hui. Facteurs : 0,5 ; 0,75 ; 1 ; 1,25 ; 1,5. Le débit de la tablette est relu à chaque application (et donc à chaque retour au premier plan, par `refreshVoices`).

**Stockage.**
- Domaine : `enum class SpeechRate(val percent: Int)` (`VERY_SLOW(50)`, `SLOW(75)`, `NORMAL(100)`, `FAST(125)`, `VERY_FAST(150)`), `factor`, `fromPercent(Int?)` (inconnu ou `null` : `NORMAL`). `Profile.speechRate`.
- Room : `profiles.speech_rate_percent INTEGER NOT NULL DEFAULT 100`, **version 8, `AutoMigration(7, 8)`** : un `ALTER TABLE ADD COLUMN`, aucune table recréée, aucune ligne touchée (invariants 3 et 4). Schéma `8.json` exporté. On stocke le pourcentage, pas le nom de l'enum : lisible dans un `.obz`, et un nom renommé ne casserait rien.
- `BoardDao.setSpeechRate`, `BoardRepository.setSpeechRate` (écriture de grilles : part dans la sauvegarde), `observeProfiles` mappe la colonne.
- Sauvegarde `.obz` : `ext_papotons_speech_rate` (pourcentage) sur chaque utilisateur, écrit seulement hors `NORMAL`. Relu par `SpeechRate.fromPercent` : jamais refusé sur sa valeur (absent, d'une autre version ou brouillé : normale). Pas de nouveau format de sauvegarde (même choix que la voix).
- Copie de base corrompue : `RECOVERABLE_SCHEMAS` passe à `1..8` (constante `FIRST_SCHEMA_WITH_SPEECH_RATE`) ; la colonne relue par `fromPercent` (absente d'une copie d'avant, ou brouillée : normale) ; un id d'utilisateur relu deux fois remet aussi la vitesse à normale, comme la voix.

**Parole.**
- `SpeechEngine.useSpeechRate(factor)` : retenue, appliquée par `setSpeechRate(débit tablette × facteur)` ; réappliquée à `refreshVoices`. `preview(text, voiceName, rateFactor)` : rate puis voix de l'essai, énoncé, puis remet ceux de l'utilisateur (les paramètres partent avec l'énoncé à l'appel de `speak`, comme la voix).
- `Speaker.useSpeechRate(factor)`, retenue dans `RecoveringSpeaker` et passée à tout moteur configuré (prêt ou sans voix locale) ; `Speaker.preview` reçoit le facteur.
- `BoardViewModel` : le flux de l'utilisateur ouvert alimente `useVoice` et `useSpeechRate` ; `onVoicePreview(text, voiceName, rate)`.

**Réglages.** `VoicePage` (section vitesse, la ligne radio générique sortie de `VoiceRow` pour servir aux deux), `ProfilesViewModel.onSpeechRateChosen` (même garde que la voix : rechoisir ne fait rien), `ProfileFailure.SpeechRateNotSaved`, `SettingsDialog` (résumé), `VoiceActions`, `BoardScreen` (câblage), `strings_voice.xml`.

**Fichiers.** `domain/Profile.kt` (ou `domain/SpeechRate.kt`), `data/profile/ProfileEntity.kt`, `data/PapotonsDatabase.kt`, `app/schemas/.../8.json`, `data/board/BoardDao.kt`, `data/board/BoardRepository.kt`, `data/backup/BackupArchive.kt`, `data/backup/CorruptedCopyRecovery.kt`, `speech/SpeechEngine.kt`, `speech/AndroidSpeechEngine.kt`, `speech/Speaker.kt`, `speech/RecoveringSpeaker.kt`, `ui/board/BoardViewModel.kt`, `ui/board/BoardScreen.kt`, `ui/settings/VoicePage.kt`, `ui/settings/ProfilesViewModel.kt`, `ui/settings/ProfilesPage.kt`, `ui/settings/SettingsDialog.kt`, `res/values/strings_voice.xml`, tests.

**Invariants.** 1 : rien de réseau, rien de collecté. 2 : la vitesse ne touche pas au choix de moteur ni à la voix locale. 3 : aucune case. 4 : migration additive, la vitesse part dans l'export et revient.

## Envisagé et écarté

- Curseur continu : plus fin, mais un adulte ne sait pas quoi viser et TalkBack le règle mal ; cinq crans suffisent (reporté si un orthophoniste le demande).
- Débit absolu (1,0 = vitesse du moteur) : changerait la vitesse d'aujourd'hui pour qui a réglé Android ; le facteur garde « Normale » identique à l'existant.
- Page « Vitesse » à part dans les Réglages : une ligne de plus à l'accueil ; la vitesse est une propriété de la voix, la page Voix la porte.
- Fusionner voix et vitesse dans un seul type passé au moteur : la voix a sa logique d'échec (voix refusée retombant sur l'automatique), la vitesse n'en a pas.

## Observabilité

- `setSpeechRate` rend `ERROR` ou lève : `Log.w` avec le facteur, la parole continue au débit d'avant (jamais de plantage dans le moteur).
- Lecture du débit de la tablette impossible (`SettingNotFoundException` n'existe pas avec la valeur par défaut ; `SecurityException` sur une ROM exotique) : débit 100, `Log.w`.
- Écriture refusée en base : `SpeechRateNotSaved` affiché sous la carte, comme la voix.
- Valeur brouillée à la restauration ou à la récupération : normale, sans refus (la récupération ne la compte pas comme dégradation : la voix non plus).

## Plan de test

- `SpeechRateTest` : `fromPercent` (connu, inconnu, `null`), facteurs. Rougit si un pourcentage change.
- `RecoveringSpeakerTest` : la vitesse voulue est passée au moteur configuré, à un moteur recréé, aussi en `LanguageMissing`, et pas avant l'init ; `preview` passe le facteur.
- `BackupArchiveTest` : aller-retour d'une vitesse lente ; `NORMAL` n'écrit pas la clé ; valeur inconnue relue normale.
- `CorruptedCopyRecoveryTest` : colonne relue ; absente (copie d'avant) ou brouillée : normale.
- `BoardProfilesTest` : `setSpeechRate` écrit et `observeProfiles` relit ; utilisateur inconnu : `ProfileNotFoundException`.
- `ProfilesViewModelTest` : rechoisir la vitesse enregistrée n'écrit rien ; échec : `SpeechRateNotSaved`.
- `ProfileSwitchTest` / `BoardViewModelTest` : changer d'utilisateur passe sa vitesse au moteur.
- `MigrationTest` (instrumenté) : 7 → 8, utilisateurs gardés, vitesse 100.
- `SettingsDialogTest` (instrumenté) : la section vitesse, le choix, le résumé « Voix 2, lente ».

## Revue du plan

Relecture contre le code (niveau complet à cause de la migration et de la synthèse vocale : agent `socle:plan-reviewer` lancé, constats intégrés ci-dessous).
