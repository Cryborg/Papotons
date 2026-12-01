# Intonation des questions

Demande de Franck (2026-12-01) : une phrase qui finit par « ? » doit se dire comme une question.

## Mesures (émulateur API 37, moteur Google)

- Les cinq voix françaises locales (`fr-fr-x-{fra,frb,frc,frd,vlf}-local`, `vlf` étant l'alias `fr-FR-language`) font descendre « tu veux manger ? » comme « tu veux manger. ». Les écritures du « ? » (espace, espace insécable, fine, collé) donnent un fichier identique à l'octet.
- SSML : compris (`<prosody rate>` agit), mais `pitch` (`%`, `st`, `Hz`, `x-high`) et `contour` sont ignorés. `setPitch` décale toute la phrase sans changer sa forme. `??`, `?!`, `… ?` : sans effet.
- La voix réseau (`fr-fr-x-frc-network`) monte : 210 Hz à 316 Hz sur la dernière syllabe (rapport 1,5). `synthesizeToFile` marche avec elle (0,7 s). Sans réseau (mode avion), aucune erreur : Google se rabat sur la voix locale, sans montée, en 40 ms.
- `addSpeech(texte, fichier)` puis `speak` ne joue rien : le service du moteur ne lit pas les fichiers privés de l'appli. Le son retravaillé se joue donc dans l'appli (`AudioTrack`).
- Montée PSOLA en Kotlin sur la sortie locale : 182 Hz à 245 Hz sur « -ger », 40 ms de calcul sur le poste.

Choix de Franck : les deux, voix en ligne en option ; questions seulement ; un réglage pour toute la tablette ; avec la voix « Automatique », montée faite par l'appli.

## Contrat

**Qui pose une question.** `BoardViewModel.onSpeakMessage` (bouton Parler, et bouton « ? » qui l'appelle) appelle `speaker.ask(text)` quand `endsWithQuestion(words)`, sinon `speak(text, interrupt = true)` comme aujourd'hui. Rien d'autre ne change : un mot touché ou tapé au clavier (`interrupt = false`), « Écouter » de l'éditeur (dit comme la case le dira, donc à plat), les essais de voix.

**Ce que fait `ask`.** Elle coupe ce qui se dit (comme une interruption), puis :
1. le moteur synthétise la phrase dans un fichier : avec la jumelle réseau de la voix choisie quand l'option est active et qu'elle existe (voix numérotée, nom `…-local` → `…-network` listé par le moteur), sinon avec la voix de l'utilisateur ; vitesse et coupe à la longueur maximale comme `say` (préparation commune) ;
2. un fil de travail lit le fichier ; si la dernière syllabe voisée ne monte pas déjà (cas de la voix locale, et de la jumelle retombée en silence sur la voix locale), elle monte (PSOLA, rapport 1,5, durée gardée) ;
3. l'appli joue le son (`AudioTrack`, attributs de la voix).

**Ce qui ne se perd jamais.** Tout échec (synthèse refusée ou en erreur, délai de garde dépassé, fichier illisible, `AudioTrack` refusé) dit la phrase comme aujourd'hui (`utter(text, interrupt = true)`), par le chemin dont les refus recréent le moteur. Aucune syllabe voisée trouvée : le son est joué tel quel.

**Les mots touchés pendant une question** attendent sa fin (lecture finie, repli dit, ou délai dépassé), puis partent dans l'ordre. Une interruption (`speak(…, true)`, une autre question), `stop()`, un essai de voix, une recréation du moteur ou `shutdown` abandonnent la question en cours (lecture coupée, résultat tardif jeté) et, sauf l'interruption qui les remplace, oublient les mots en attente.

**Rejeu.** Une question demandée pendant l'init, ou refusée et rejouée, reste une question : la file d'attente de `RecoveringSpeaker` garde des énoncés (`texte`, `est une question`), plus des chaînes.

### Répartition

- `RecoveringSpeaker` orchestre : file d'énoncés, question en cours (numéro, texte, mots retenus), deux délais de garde sur le `MainThreadScheduler` (synthèse `QUESTION_SYNTHESIS_TIMEOUT_MS` = 5 s ; lecture : durée du son + `QUESTION_PLAYBACK_MARGIN_MS` = 1 s), repli, rejeu. Il a déjà la logique de refus et de recréation, et ses tests JVM avec un faux moteur.
- `SpeechEngine.synthesizeQuestion(text, questionId: Long, allowOnlineVoice): Boolean` (faux = refus, comme `speak`) et les rappels `Callbacks.onQuestionSynthesized(questionId, file)` et `onQuestionSynthesisFailed(questionId, errorCode: Int?, withOnlineVoice)`. L'option passe avec chaque question : le moteur n'a pas à la retenir, ni le moteur recréé à la recevoir. L'id de l'énoncé (`question-N`) est propre au moteur, qui le relie à l'id de la question.
- `QuestionPlayer` (interface, couture de test) : `play(file, listener)`, `stop()`, `release()` ; `listener.onStarted(durationMs)`, `onFinished()`, `onFailed()`, toujours sur le thread principal. `AndroidQuestionPlayer` : un exécuteur à un fil (lecture du fichier, suppression, montée), un jeton revérifié sur le thread principal avant de créer l'`AudioTrack` (`MODE_STATIC`, marqueur de fin), libéré à `stop`, à la fin et à `release` ; un par `RecoveringSpeaker` (non scopé, comme lui).
- `speech/QuestionIntonation.kt` (pur) : `riseFinalSyllable` (`null` : aucune syllabe voisée, ou déjà montante), `networkTwinName`. `speech/WavPcm.kt` (pur). `domain/Elision.kt` : `isQuestion(text)`, dont `endsWithQuestion(words)` dépend (une seule règle).
- `data/speech/OnlineQuestionsStore.kt` : le réglage dans le DataStore de l'appli, éteint par défaut, éteint tant que le fichier est illisible.
- Réglages : un interrupteur sur la page Voix (`VoicePage`, `SettingsDialog`, `BoardScreen`, `BoardViewModel`), qui dit l'envoi à Google, la voix numérotée nécessaire et le repli hors ligne.

### Ids d'énoncé dans `AndroidSpeechEngine`

| Préfixe | Erreur comptée ? | Rappel |
|---|---|---|
| `papotons-N` (mots, phrases, repli d'une question) | oui, comme aujourd'hui | `onUtteranceError` |
| `preview-N` | non (journal) | aucun |
| `question-N` | non : `onQuestionSynthesisFailed`, qui mène au repli | `onDone` → fichier ; `onError`, `onStop` → échec |
| aucun id (moteur qui ne le donne pas) | oui, comme aujourd'hui (panne) | le délai de garde de la synthèse mène au repli |

### Invariants

- **1** : amendé. Nouveau réseau permis : la voix en ligne du moteur de synthèse du système, pour les seules phrases dites en question par Parler ou « ? », si un adulte l'active (éteinte par défaut). Aucune adresse ni aucune dépendance dans le code de l'appli : le moteur du système synthétise. Le texte de l'invariant porte ces bornes. À mettre à jour : `CLAUDE.md`, `docs/regles/INVARIANTS.md` (pourquoi et garde du 1, garde du 2), `docs/confidentialite.html`, `docs/DEPENDANCES.md`, `README.md`, commentaire du manifeste, commentaire de `InvariantsTest`, `docs/TODO.md` § Décisions actées. Fiche Play « Sécurité des données » : à trancher par Franck (l'appli confie le texte au moteur du système, qui l'envoie à son éditeur ; la page de confidentialité le dit déjà pour la voix sans langue installée). La sauvegarde Android restaure l'accord sur une nouvelle tablette : assumé, dit dans la décision.
- **2** : tenu. La voix en ligne n'est qu'une source du fichier : sans réseau, Google retombe sur la voix locale et l'appli monte la fin ; tout échec retombe sur la parole d'aujourd'hui ; aucune permission réseau ajoutée.
- 3, 4 : non touchés.

## Envisagé et écarté

- **SSML, `setPitch`, ponctuation** : mesurés sans effet.
- **`addSpeech`** : mesuré, ne joue rien (fichier privé illisible par le service).
- **Voix en ligne dite par la file du moteur, test du réseau avant** (premier plan) : Google retombe en silence sur la voix locale (question plate, rien ne le signale), et il fallait `ACCESS_NETWORK_STATE`. Passer par le fichier donne un seul chemin de lecture et rattrape la retombée.
- **Machine à états dans `AndroidSpeechEngine`** (premier plan) : un échec après le retour de `speak` échappait au rétablissement, et rien ne se testait sur la JVM.
- **Montée aussi sur les mots touchés seuls** (« quoi ? ») : délai à chaque appui, et `synthesizeToFile` finit avant la lecture des mots en file du moteur (l'ordre se perdrait). Reporté.
- **Montée sur « Écouter » de l'éditeur** : il doit dire la case comme la grille la dira.
- **Rééchantillonnage simple, découpe en deux énoncés** : syllabe raccourcie ou marche d'escalier.
- **`MODE_STREAM`** : fin de lecture plus sûre, mais un fil qui écrit et une file à piloter ; `MODE_STATIC` et le délai de garde suffisent (une phrase de 10 s pèse 480 Ko).
- **Réglage par personne, voix en ligne pour tout** : écartés par Franck.

## Observabilité

| Étape | Échec | Signal |
|---|---|---|
| Synthèse | refus synchrone | `onRefused` : recréation et rejeu de la question (journal `e` existant) |
| Synthèse | `onError` / `onStop` | `Log.w` avec le code, repli dit |
| Synthèse | rien en 5 s | `Log.w`, repli dit, résultat tardif jeté (fichier supprimé) |
| Fichier | E/S, format | `Log.w` (canaux, bits lus), `onFailed`, repli dit |
| Montée | aucune syllabe voisée, ou déjà montante | `Log.i`, son joué tel quel |
| Lecture | `AudioTrack` refusé | `Log.w`, `onFailed`, repli dit |
| Lecture | fin jamais signalée | `Log.w` au délai, lecture coupée, mots retenus libérés |
| Repli | refus de `speak` | chemin existant : recréation, rejeu ; puis `Unavailable` et l'alerte |

## Retries et limites

La voix en ligne : un essai par question, borné par le délai de garde de 5 s (le délai réseau de Google n'est pas mesuré) ; repli immédiat ensuite. Aucun coût.

## Plan de test

JVM, chacun doit rougir sans sa garde :
- `QuestionIntonationTest` (fait) : montée mesurée par l'intervalle entre impulsions (rougit si la montée s'inverse), longueur et début gardés, bruit, silence et syllabe trop courte → `null`, jumelle. À ajouter : une syllabe qui monte déjà → `null`.
- `WavPcmTest` (fait). `ElisionTest` : `isQuestion` sur la phrase dite avec l'espace insécable (fait).
- `OnlineQuestionsStoreTest` (fait) : éteint par défaut, éteint tant que le fichier est illisible, écriture ratée dite.
- `RecoveringSpeakerTest` avec un faux moteur et un faux lecteur : question jouée ; mot pendant la question → dit après, dans l'ordre ; Effacer (stop) pendant la synthèse → rien de joué, mots oubliés ; deux questions → seule la dernière ; erreur de synthèse → repli puis mots ; délai de synthèse → repli, résultat tardif jeté ; délai de lecture → mots libérés ; lecteur en échec → repli ; repli refusé → recréation et rejeu ; question pendant l'init → rejouée en question ; `shutdown` pendant la lecture → lecteur libéré ; l'option arrive au moteur configuré et au moteur recréé.
- `BoardViewModelTest` : Parler sur une phrase en « ? » → `ask`, sinon `speak` ; le réglage arrive à la voix. `FakeSpeaker` et les 13 constructions de `BoardViewModel` suivent.

Émulateur : question locale (montée mesurée sur le son joué), question avec l'option et une voix numérotée, mode avion avec l'option, mot touché pendant une question, Effacer pendant une question ; délai entre l'appui et le son. Tablette de Franck : essai à l'oreille par `adb install -r`.

## Précisions après la seconde revue

- **Une seule file.** `pending` (énoncés : texte, question ou non) sert pendant l'init et pendant une question : une question en cours bloque son vidage, qui reprend à sa fin. Une question rencontrée en vidant la file démarre et arrête le vidage.
- **Un seul délai de préparation** (`QUESTION_PREPARATION_TIMEOUT_MS` = 5 s), de `ask` jusqu'à `onStarted` (synthèse et travail du fil). Le fil rattrape toute exception (`Throwable`) et appelle `onFailed`. Le délai de lecture (durée + 1 s) libère les mots sans couper le son ; un `onFinished` tardif est ignoré.
- **Budget de refus.** Une synthèse acceptée ne réarme pas `hasRecreatedAfterError` ; un son démarré ou un repli accepté le réarment. Une synthèse refusée est rejouée en question ; un repli refusé est rejoué à plat, devant les mots retenus (déjà dans `pending`). Deux refus de suite : `Unavailable`, comme aujourd'hui.
- **Erreur de synthèse.** `onQuestionSynthesisFailed(questionId, errorCode: Int?, withOnlineVoice)` : `errorCode` nul pour un arrêt (`onStop`). Une erreur avec la voix choisie de l'utilisateur (pas la jumelle) en `Ready` pose `failedVoice` et la voix automatique avant le repli, comme `onEngineUtteranceError`. Une erreur de la jumelle : repli dans la voix de l'utilisateur.
- **Fichiers.** Dans `cacheDir/questions/` : le moteur supprime le fichier sur `onError`/`onStop`, `RecoveringSpeaker` supprime celui d'un rappel périmé, le lecteur celui qu'il a lu, et `configure()` balaie le dossier (appli tuée, moteur éteint en pleine synthèse).
- **Jumelle.** Cherchée dans `voicesByName` (qui garde les voix réseau) depuis `wantedVoice` seulement quand celle-ci est en place (`resolveVoice` la rend telle quelle) ; `stop()`, `setVoice(jumelle)`, `synthesizeToFile`, puis la voix de l'utilisateur remise.
- **`LanguageMissing`** : `ask` dit la phrase à plat (`utter`), sans synthèse. **`Unavailable` pendant une question** (erreur d'un moteur sans id) : la question et la file sont abandonnées, l'alerte s'affiche, le prochain appui relance.
- La sonde `androidTest/.../probe/` est supprimée avant le commit.

## Reste de la revue de code (passe 1, 2026-12-01)

Déjà corrigé : tests instrumentés qui ne compilaient plus, voix de l'utilisateur non remise après la jumelle (la question est refusée, le moteur recréé). À faire, puis repasse `socle:code-reviewer` sur les hunks corrigés :

- `RecoveringSpeaker` : un second `onInit` du même moteur pendant une question vide la file avant elle (garde `question == null` dans `speakPendingUtterances`, ou repli à plat) ; `ERROR_OUTPUT` (et `ERROR_INVALID_REQUEST`) ne marquent pas la voix choisie cassée ; un seul `ActiveQuestion(id, text)` au lieu de `question` + `questionId` ; double ligne vide.
- Échec d'écriture de l'interrupteur muet : état `isNotSaved` dans `BoardViewModel`, `FailureText` sous l'interrupteur comme pour la vitesse, chaîne « Le réglage n'a pas pu être enregistré. Réessayez. » ; préciser dans le résumé que le réglage vaut pour toute la tablette ; commentaire sur `enabled = true`.
- `AndroidSpeechEngine.shutdown` supprime les fichiers de `pendingQuestions` ; `createTempFile` attrape aussi `SecurityException` ; renommer `prepare` ; `String?.isQuestionId()`.
- `AndroidQuestionPlayer.start` : `play()` dans le `try`, avec `releaseTrack()` et `onFailed()`.
- `networkTwinName` et son test vers `VoiceSelection` ; `riseFinalSyllable` découpé (`overlapAdd`, `crossfade`), `period / 4` nommé, analyse bornée aux ~500 dernières ms ; `QUESTION_RISE_RATIO` privé.
- Une seule constante de délai de relecture DataStore dans `data/` (aujourd'hui `KeyboardLayoutStore`, `BoardRepository`, `PreferencesResetRepository`, importée par `OnlineQuestionsStore`).
- Commentaires : KDoc de `RecoveringSpeaker` (file hors `Initializing`, refus rejoué puis `Unavailable`, budget réarmé par un repli accepté), `speakPendingUtterances` et `createEngine` en anglais, `Speaker.ask` (dite à plat si ça échoue), `PitchAnalysis`, `riseFinalSyllable` (`null` si trop court, dernier bloc voisé).
- Ce document : Contrat aligné sur le refus, un seul délai de préparation, la recréation garde les mots, ligne « sans id », `Log.e`, `RecoveringSpeakerQuestionTest` cité, Observabilité « lecture coupée » contredit les Précisions ; manifeste (connexions ouvertes par l'appli) ; décision de `TODO.md` (la sauvegarde Android restaure l'accord, entrée mal placée) ; `README.md:7` ; `INVARIANTS.md` § 1 (garde réelle, fiche Play à revoir) et « À trancher » de `DEPENDANCES.md`.
- Tests : coupure du son (`stopCount`) sur interruption, stop, essai, `shutdown`, délai ; question en file à l'init suivie d'un mot ; `LanguageMissing` avec question en file ; délai de préparation pendant la lecture ; écouteur et échec périmés ; `failLast(errorCode = null)` avec voix choisie ; `ask` en `Ready` vide la file ; second `onInit` ; réglage passé au moteur recréé ; `OnlineQuestionsStoreTest` (écrire `false`, panne `true` vers `false`) ; `BoardViewModelTest` (« quoi ? » tapé, « j'ai ») ; test de l'interrupteur dans `SettingsDialogTest`.
