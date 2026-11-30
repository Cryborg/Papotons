# VITESSE-PAROLE : une vitesse de parole par utilisateur

Retour de test relayé par Franck (2026-11-30) : « par utilisateur, pouvoir régler la vitesse d'élocution ». Suite naturelle de la voix par utilisateur (`IDEE-6-voix.md`), dont ce plan imite la forme.

## Contrat et fichiers touchés

**Comportement.**
- Page « Voix (Léo) » des Réglages (derrière le contrôle des adultes, réglage de l'utilisateur ouvert) : sous la carte des voix, une section « Vitesse » avec une carte de cinq lignes radio : « Très lente », « Lente », « Normale » (résumé « Celle de la tablette »), « Rapide », « Très rapide ». Chaque ligne a son bouton « Écouter » (même forme que les voix : la ligne choisit, le bouton fait entendre sans choisir). Défaut : « Normale ».
- La ligne « Voix » de l'accueil des Réglages résume les deux : « Voix 2 », ou « Voix 2, lente » quand la vitesse n'est pas normale.
- « Écouter » d'une voix fait entendre cette voix à la vitesse de l'utilisateur ; « Écouter » d'une vitesse fait entendre la voix de l'utilisateur à cette vitesse.
- La vitesse suit l'utilisateur ouvert, au mot suivant, comme la voix. Elle vaut aussi sans voix française locale (voix réseau, `LanguageMissing`), contrairement au choix de voix.
- Vitesse = facteur appliqué au débit de la tablette (`Settings.Secure.TTS_DEFAULT_RATE`, réglage d'Android) : « Normale » garde exactement le débit d'aujourd'hui. Facteurs : 0,5 ; 0,75 ; 1 ; 1,25 ; 1,5. Le débit de la tablette est relu à chaque énoncé.

**Stockage.**
- Domaine : `enum class SpeechRate(val percent: Int)` (`VERY_SLOW(50)`, `SLOW(75)`, `NORMAL(100)`, `FAST(125)`, `VERY_FAST(150)`), `fromPercent(Int?)` (inconnu ou `null` : `NORMAL`). `Profile.speechRate`, sans valeur par défaut (le compilateur liste chaque construction).
- Room : `profiles.speech_rate_percent INTEGER NOT NULL DEFAULT 100` (`@ColumnInfo(defaultValue = …)`, une seule constante pour les « 100 » du domaine et de la colonne). L'entité garde l'entier ; `observeProfiles` le normalise par `fromPercent` : une valeur brouillée en base (9999) n'est jamais réexportée telle quelle, **version 8, `AutoMigration(7, 8)`** : un `ALTER TABLE ADD COLUMN`, aucune table recréée, aucune ligne touchée (invariants 3 et 4). Schéma `8.json` exporté. On stocke le pourcentage, pas le nom de l'enum : lisible dans un `.obz`, et un nom renommé ne casserait rien.
- `BoardDao.setSpeechRate`, `BoardRepository.setSpeechRate` (écriture de grilles : part dans la sauvegarde), `observeProfiles` mappe la colonne.
- Sauvegarde `.obz` : `ext_papotons_speech_rate` (pourcentage) sur chaque utilisateur, écrit seulement hors `NORMAL`. Relu sans jamais refuser : tout ce qui n'est pas un nombre d'un cran connu (texte, décimal d'une autre version, booléen, nombre énorme, absent) revient à normale. Pas de `intOrNull` ici : il refuserait toute la sauvegarde pour un réglage de confort (invariant 4). Pas de nouveau format de sauvegarde (même choix que la voix).
- Copie de base corrompue : `RECOVERABLE_SCHEMAS` passe à `1..8` (`FIRST_SCHEMA_WITH_APPS`, qui ne servait qu'à cela, devient `LATEST_SCHEMA` : nommé par son rôle, la prochaine version ne fera que le monter) ; la colonne relue par `fromPercent` (absente d'une copie d'avant, ou brouillée : normale) ; un id d'utilisateur relu deux fois remet aussi la vitesse à normale, comme la voix.

**Parole.**
- `SpeechEngine.useSpeechRate(rate: SpeechRate)` : le moteur ne fait que la retenir (`wantedRate`). `say()` appelle `setSpeechRate(engineSpeechRate(débit tablette, vitesse))` juste avant chaque `speak` (le débit est un paramètre de la requête, lu au `speak`) : rien à remettre après un essai, rien à réappliquer à `refreshVoices`, débit de la tablette toujours frais. `preview(text, voiceName, rate)` passe sa vitesse à `say`.
- `engineSpeechRate(tabletPercent: Int, rate: SpeechRate): Float`, fonction pure : pourcentage entier arrondi, puis `(percent + 0,5) / 100` (`setSpeechRate` tronque `(int)(rate × 100)` : sans le demi, 53 % deviendrait 52 %). Débit de la tablette par défaut : constante à soi, `ANDROID_DEFAULT_SPEECH_RATE_PERCENT` = 100 (`Engine.DEFAULT_RATE` n'est pas public) ; un débit de tablette nul ou négatif (réglage cassé) compte pour ce défaut, et le calcul se fait en `Long`.
- `Speaker.useSpeechRate(rate)`, retenue dans `RecoveringSpeaker`, passée à tout moteur juste après `configure()` (voix locale ou non, avant les mots en attente) et, ensuite, en `Ready` comme en `LanguageMissing`. `Speaker.preview` reçoit la vitesse.
- `BoardViewModel` : deux collecteurs indépendants sur l'utilisateur ouvert (`voiceName` vers `useVoice`, `speechRate` vers `useSpeechRate`), chacun `distinctUntilChanged` ; `onVoicePreview(text, voiceName, rate)`.
- « Écouter » une vitesse : même règle que la voix, bouton caché tant qu'aucune voix n'est listée (sans voix locale, `preview` ne fait rien).

**Réglages.** `VoicePage` (section vitesse avec son explication et sa phrase d'essai à elle, la ligne radio générique sortie de `VoiceRow` pour servir aux deux), `ProfilesViewModel.onSpeechRateChosen` (même garde que la voix : rechoisir ne fait rien), `ProfileFailure.SpeechRateNotSaved` (exclu du bas de `ProfilesPage`, message associé), `SettingsDialog` (résumé : nom de vitesse en minuscules par des chaînes à part, pas de `lowercase()`), `VoiceActions`, `BoardScreen` (câblage), `strings_voice.xml`.

**Fichiers.** `domain/Profile.kt` (ou `domain/SpeechRate.kt`), `data/profile/ProfileEntity.kt`, `data/PapotonsDatabase.kt`, `app/schemas/.../8.json`, `data/board/BoardDao.kt`, `data/board/BoardRepository.kt`, `data/backup/BackupArchive.kt`, `data/backup/CorruptedCopyRecovery.kt`, `speech/SpeechEngine.kt`, `speech/AndroidSpeechEngine.kt`, `speech/Speaker.kt`, `speech/RecoveringSpeaker.kt`, `ui/board/BoardViewModel.kt`, `ui/board/BoardScreen.kt`, `ui/settings/VoicePage.kt`, `ui/settings/ProfilesViewModel.kt`, `ui/settings/ProfilesPage.kt`, `ui/settings/SettingsDialog.kt`, `res/values/strings_voice.xml`, tests (`FakeBoardDao`, `FakeSpeaker`, faux moteur de `RecoveringSpeakerTest`, `SettingsDialogTest` et `MigrationTest` instrumentés).

**Invariants.** 1 : rien de réseau, rien de collecté. 2 : la vitesse ne touche pas au choix de moteur ni à la voix locale. 3 : aucune case. 4 : migration additive, la vitesse part dans l'export et revient.

## Envisagé et écarté

- Curseur continu : plus fin, mais un adulte ne sait pas quoi viser et TalkBack le règle mal ; cinq crans suffisent (reporté si un orthophoniste le demande).
- Débit absolu (1,0 = vitesse du moteur) : changerait la vitesse d'aujourd'hui pour qui a réglé Android ; le facteur garde « Normale » identique à l'existant.
- Page « Vitesse » à part dans les Réglages : une ligne de plus à l'accueil ; la vitesse est une propriété de la voix, la page Voix la porte.
- Débit absolu, pour qu'une vitesse restaurée sonne pareil sur une autre tablette (« Lente » sur une tablette réglée à 150 % donne 112 %) : le facteur garde « Normale » identique à l'existant, et l'adulte règle la vitesse pour la tablette de l'enfant.
- Fusionner voix et vitesse dans un seul type passé au moteur : la voix a sa logique d'échec (voix refusée retombant sur l'automatique), la vitesse n'en a pas.

## Observabilité

- `setSpeechRate` ne rend `ERROR` que pour un débit ≤ 0 et ne lève pas : une seule vérification de la valeur rendue, `Log.w` avec le débit.
- Lecture du débit de la tablette impossible (`SecurityException` sur une ROM exotique ; la valeur par défaut évite `SettingNotFoundException`) : débit 100, `Log.w`.
- Écriture refusée en base : `SpeechRateNotSaved` affiché sous la carte, comme la voix.
- Valeur brouillée à la restauration ou à la récupération : normale, sans refus (la récupération ne la compte pas comme dégradation : la voix non plus).

## Plan de test

- `SpeechRateTest` : `fromPercent` (connu, inconnu, `null` rend `NORMAL` et pas la première entrée). `EngineSpeechRateTest` : `engineSpeechRate` sur les débits 10 à 600 × cinq crans : le pourcentage tronqué par Android est le pourcentage voulu. Rougit si un pourcentage change ou si le demi disparaît.
- `RecoveringSpeakerTest` : journal ordonné du faux moteur, « vitesse puis mot en attente » ; vitesse passée à un moteur recréé, aussi en `LanguageMissing` ; `preview` passe sa vitesse.
- `BackupArchiveTest` : aller-retour d'une vitesse lente ; `NORMAL` n'écrit pas la clé ; 60, `"lente"`, 1.5, `true`, 1e20 relus normaux, sans refus.
- `InvariantsTest` (JVM) : `RECOVERABLE_SCHEMAS.last` vaut la version de `PapotonsDatabase` (seul un test instrumenté le gardait).
- `CorruptedCopyRecoveryTest` : colonne relue ; absente (copie d'avant) ou brouillée : normale ; id relu deux fois : normale.
- `BoardProfilesTest` : `setSpeechRate` écrit et `observeProfiles` relit ; utilisateur inconnu : `ProfileNotFoundException`.
- `ProfilesViewModelTest` : rechoisir la vitesse enregistrée n'écrit rien ; échec : `SpeechRateNotSaved`.
- `ProfileSwitchTest` / `BoardViewModelTest` : changer d'utilisateur passe sa vitesse au moteur.
- `MigrationTest` (instrumenté) : 7 → 8, deux utilisateurs asymétriques (l'un avec une voix et sans verrou, l'autre par défaut) gardés tels quels, vitesse 100 pour les deux.
- `SettingsDialogTest` (instrumenté) : la section vitesse, le choix, le résumé « Voix 2, lente ».

## Revue du plan

Niveau complet (migration et synthèse vocale) : agent `socle:plan-reviewer`, une passe, verdict « à réviser ». Constats vérifiés contre le code et intégrés ci-dessus : vitesse posée à chaque `say` au lieu d'être retenue par le moteur (un essai refusé l'aurait laissée aux mots de l'enfant), vitesse posée avant les mots en attente et sans voix locale, « Écouter » caché sans voix listée, lecture du `.obz` alignée sur la voix, arrondi de `setSpeechRate`, constante de schéma remplacée, collecteurs séparés, chaînes à part. Gate finale : `compileDebugAndroidTestKotlin` ajouté (les sources instrumentées construisent `Profile` et `VoiceActions`). À vérifier sur tablette : moteurs (Samsung) qui ont leur propre débit.

Seconde revue (agent de cette session, même passe) : lecture tolérante du `.obz`, garde JVM de `RECOVERABLE_SCHEMAS`, fixture de migration asymétrique. Version Room : les quatre branches parallèles partent de `main` en version 7 ; si une autre monte aussi la version, celle qui est intégrée en second renumérote (schéma régénéré par le build, `AutoMigration`, test de migration, `FIRST_SCHEMA_WITH_*`). Aucun build de cette branche sur un appareil réel avant l'intégration : une version 8 qui voudrait dire autre chose ferait planter l'appli au lancement.
