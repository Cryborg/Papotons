# MVP-15 : phrase effacée après sa lecture

Source : `docs/TODO.md` § Feuille de route, MVP-15 (Franck, 2026-12-03). Livré après MVP-16 : la phrase effacée se retrouve dans l'historique.

## 1. Contrat et fichiers touchés

**Comportement.** Un réglage par utilisateur, éteint par défaut : « Effacer la phrase une fois dite ». Allumé, une phrase dite en entier (toucher sa ligne, ou « ? ») disparaît de la ligne quand sa lecture se termine.

- **Fin de lecture** : la fin réelle de l'énoncé (rappel `onDone` du moteur pour une phrase dite à plat ; fin de lecture du fichier pour une question avec intonation, ou de son repli à plat ; dépassement de la durée de la question, déjà traité comme une fin par `RecoveringSpeaker`).
- **Lecture coupée** (« Tout effacer », autre phrase dite, changement d'utilisateur, « Écouter » d'un adulte, moteur tombé, échec) : rien ne s'efface. La phrase n'a pas été entendue en entier, l'enfant doit pouvoir la redire.
- **Mot touché pendant la lecture** : il va dans la ligne derrière la phrase. À la fin de la lecture, seuls les mots dits partent ; le mot touché reste, en début de ligne.
- **Ligne modifiée autrement pendant la lecture** (dernier mot effacé, « Tout effacer », phrase choisie dans l'historique, changement d'utilisateur) : rien ne s'efface. Règle tenue par un compteur d'éditions du VM, monté par toute mutation de la phrase qui n'est pas un ajout en fin ; le rappel capture le compteur et le nombre de mots dits, et n'efface ces mots que si le compteur n'a pas bougé (une comparaison par valeur effacerait à tort le début d'une phrase de l'historique qui commence pareil).
- **Question qui dépasse sa durée** : `RecoveringSpeaker` la tient pour finie après sa durée plus une marge (le son peut encore jouer) ; la ligne s'efface alors. Accepté : c'est déjà sa règle de fin pour les mots en attente.
- Le réglage est lu au moment de dire la phrase (un adulte qui l'éteint pendant une lecture ne change pas cette lecture).
- Sauvegardé dans le `.obz` avec les autres réglages de l'utilisateur (clé `ext_papotons_clears_sentence`, écrite seulement quand allumé ; absente : éteint).

**Fichiers.**
- `speech/Speaker.kt`, `speech/RecoveringSpeaker.kt` : `speak(text, interrupt, onSpoken: (() -> Unit)? = null)` et `ask(text, onSpoken: (() -> Unit)? = null)`. Le rappel suit l'énoncé (`Utterance`, `ActiveQuestion`) dans la file, à travers un moteur recréé (rejeu d'un refus), `LanguageMissing` et le repli à plat d'une question. `RecoveringSpeaker` garde la table numéro d'énoncé → rappel de l'énoncé accepté, gardée par la génération du moteur (règle existante : un rappel d'un moteur remplacé est ignoré), vidée à toute interruption, `stop`, `preview`, question lancée, recréation et panne ; un rappel est retiré au premier `onDone` (usage unique). Toute la logique est sur la JVM, testée avec `FakeEngine`.
- `speech/SpeechEngine.kt`, `speech/AndroidSpeechEngine.kt` : `speak` rend le numéro de l'énoncé accepté (`Long?`, `null` si refusé) ; `Callbacks.onUtteranceDone(utteranceNumber)` posté sur le fil principal depuis `onDone` (numéro lu comme dans `onError` ; pas d'id ou id étranger : ignoré). Le moteur ne garde aucun rappel.
- `data/profile/ProfileEntity.kt` : colonne `clears_sentence_after_speaking INTEGER NOT NULL DEFAULT 0`, dans la migration 10 → 11 de MVP-16 (même livraison ; aucun commit intermédiaire ne part seul).
- `domain/Profile.kt` : `clearsSentenceAfterSpeaking: Boolean = false`.
- `data/board/BoardDao.kt`, `BoardRepository.kt` : `setClearsSentenceAfterSpeaking`, dans `write {}` (part dans la sauvegarde) ; `observeProfiles` le lit (mappage positionnel : arguments nommés pour qu'un oubli ne compile pas en silence). `FakeBoardDao` : le setter.
- `backup/BackupArchive.kt` : écriture (seulement allumé) et lecture (absente : éteint).
- `backup/CorruptedCopyRecovery.kt` : relu par `row.long(…) == 1L` (colonne absente d'une copie plus ancienne, ou brouillée : éteint ; surtout pas le motif `!= 0L` de la sortie protégée, qui l'allumerait) ; remis à éteint dans la `copy` d'un id relu deux fois (l. 137) et dans l'utilisateur reconstruit (constructeur, défaut éteint).
- `ui/settings/ProfilesViewModel.kt` : `onClearsSentenceChanged`, échec `ProfileFailure.SentenceClearingNotSaved`.
- `ui/settings/ProfilesPage.kt` : `ProfileActions` (nouvelle action), `OPTION_FAILURES` (l'échec ne s'affiche pas en double sur la page des utilisateurs), `message` (chaîne de l'échec).
- `ui/settings/SettingsDialog.kt` : un interrupteur dans la section de l'utilisateur ouvert, sous « Protéger la sortie », son échec dessous ; aperçus.
- `ui/board/BoardScreen.kt` : branchement de l'action (l. 510).
- `androidTest/…/SettingsDialogTest.kt` : construction de `ProfileActions`.
- `ui/board/BoardViewModel.kt` : suit le réglage de l'utilisateur ouvert (comme la voix) et passe `onSpoken` quand il est allumé.
- `res/values/strings_board.xml` ou `strings_settings.xml` : titre, résumé, échec.

**Invariants.** 1 : rien. 2 : la parole ne dépend pas du rappel (un rappel jamais appelé laisse seulement la phrase). 3 : rien. 4 : migration additive automatique avec valeur par défaut, testée ; l'export porte le réglage, un ancien `.obz` se relit (éteint).

## 2. Envisagé et écarté

- **Effacer tout de suite après l'appui** : la phrase disparaîtrait pendant qu'elle se dit, l'enfant perd le support visuel. Contraire à la demande (« à la fin de sa lecture »).
- **Minuterie de la durée estimée** : fausse avec une vitesse lente ou une voix en ligne. Écarté pour les rappels réels du moteur.
- **Flux d'événements `spokenSentences` sur le `Speaker`** : un identifiant à faire correspondre côté VM, plus de code qu'un rappel porté par l'énoncé. Écarté.
- **Rappel gardé par `AndroidSpeechEngine`** : la garde « énoncé coupé » vivrait dans la seule classe sans test et contournerait la règle des générations de `RecoveringSpeaker`. Écarté.
- **Effacer si la ligne commence encore par les mots dits (comparaison par valeur)** : tronque une phrase de l'historique qui commence pareil. Écarté pour le compteur d'éditions.
- **Réglage de l'appareil (DataStore)** : la demande dit « par utilisateur ». Écarté.
- **Ranger l'interrupteur sur la page Voix** : il ne règle pas la voix mais la phrase ; l'accueil des Réglages porte déjà l'autre interrupteur de l'utilisateur. Contestable : un déplacement est une ligne.
- **Effacer aussi quand le son est coupé** : on ne sait pas si l'enfant a entendu ; mais la règle « fin de lecture » est simple et vérifiable. Pas de cas particulier (reporté si un retour le demande).

## 3. Observabilité

- Le rappel ne journalise rien en cas normal (une phrase dite par appui).
- Un `onDone` d'un énoncé inconnu ou coupé est ignoré sans bruit (normal après une interruption). Un moteur qui n'appelle jamais `onDone` laisse la phrase (dégradation sans perte, invisible : on ne journalise pas une absence).
- Les échecs de voix existants restent journalisés tels quels ; un énoncé perdu avec un moteur tombé l'est déjà (`waiting words dropped`).
- Réglage non enregistré : `ProfileFailure.SentenceClearingNotSaved`, affiché sous l'interrupteur, et `SettingsWork` journalise l'exception.
- Accepté : si l'historique refuse d'enregistrer la phrase (base perdue, échec journalisé), la ligne s'efface quand même à la fin de la lecture ; la phrase n'est alors ni dans la ligne ni dans l'historique. Rare, et l'historique est un appoint : la parole, elle, a eu lieu.
- Un moteur qui ne rend jamais l'identifiant de l'énoncé à sa fin rend l'option inerte : `AndroidSpeechEngine` le journalise une fois (`Log.i`).

## 4. Retries et limites

Aucun réseau ajouté (la voix en ligne des questions existe déjà, son rappel de fin passe par le lecteur de fichier). Pas de nouvel essai : le rappel suit les rejeux existants de `RecoveringSpeaker`, il n'en crée pas.

## 5. Plan de test

`RecoveringSpeakerTest` (`FakeEngine` qui rend ses numéros et appelle `onUtteranceDone`) :
- une phrase acceptée puis finie appelle son rappel, une fois (un second `onDone` du même numéro ne rappelle pas) ;
- un `onDone` d'un moteur remplacé est ignoré ;
- une phrase coupée par une autre (`interrupt`) ou par `stop` n'appelle jamais le sien, même si le moteur rapporte `onDone` plus tard pour l'énoncé coupé ;
- un mot dit sans rappel ne rappelle rien ; un mot derrière la phrase n'appelle pas le rappel de la phrase ;
- refus puis rejeu par un moteur recréé : le rappel suit et part à la fin du rejeu ;
- pendant l'init : rappel gardé dans la file, appelé après ;
- question : fin du lecteur → rappel ; repli à plat → rappel à la fin de l'énoncé à plat ; dépassement de durée → rappel ; question abandonnée → aucun.

`BoardViewModelTest` (FakeSpeaker qui garde les rappels) :
- réglage allumé : dire « je veux eau », finir → ligne vide ;
- réglage éteint : la ligne reste ;
- mot touché pendant la lecture : « je veux eau » dit, « gâteau » touché, fin → « gâteau » seul (attrape un effacement total) ;
- mot effacé pendant la lecture → rien ne s'efface ;
- phrase de l'historique qui commence par la phrase dite, choisie pendant la lecture → ligne intacte (attrape la comparaison par valeur) ;
- réglage lu par `repository.observeProfiles` (attrape un mappage oublié).
- « ? » : la question finie efface aussi, « ? » compris.

Sauvegarde (`BackupArchiveTest` JVM s'il existe, sinon instrumenté `BoardBackupTest`) : un utilisateur allumé fait l'aller-retour, un `.obz` sans la clé se relit éteint.
Récupération (`CorruptedCopyRecoveryTest` JVM) : une copie sans la colonne donne éteint.
Instrumenté : `MigrationTest` 10 → 11 (colonne à 0, tout le reste intact).
