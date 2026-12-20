# ECOUTER-CASE : écouter le mot dans l'éditeur de case

Retour de test relayé par Franck (2026-11-30) : « pouvoir écouter le mot lors de la création d'une case, sans avoir à sortir de la page ».

## Contrat et fichiers touchés

**Comportement.**
- Éditeur d'une case Mot (nouvelle ou existante ; jamais un dossier ni une case Appli, qui ne parlent pas) : un bouton « Écouter » (icône lecture) juste sous le champ « Ce que dit la case ».
- Il fait dire ce que la case dira, tel que saisi : le texte parlé s'il n'est pas vide, sinon le libellé, espaces ramenés comme à l'enregistrement. Rien n'est enregistré, l'éditeur reste ouvert, la phrase de l'enfant ne change pas.
- Grisé tant que ce texte est vide. Cible de 48 dp. TalkBack : « Écouter ce que dit la case ».
- Voix, vitesse et voix de repli : celles de la grille (l'utilisateur ouvert), par le même chemin que les cases.
- Pas muet sans rien dire : sous le bouton, une ligne (région vivante, lue par TalkBack) pour la cause la plus importante : voix en panne (« Voix indisponible »), son des médias coupé, voix française manquante. Restent sans ligne : l'attente d'un moteur qui démarre (jusqu'à 5 s, puis « Voix indisponible ») et une voix choisie qui casse au premier mot (le moteur passe à la voix automatique sans rejouer ce mot, contrat existant du `RecoveringSpeaker`). Imite la page Voix, qui explique sous la carte quand rien n'est à écouter.

**Choix de `speak(text, interrupt = true)` plutôt que `preview`.**
- `preview(text, voiceName)` ne fait rien hors `Ready` (silence sans signal), demande de passer le nom de voix de l'utilisateur jusqu'à l'éditeur, et sa signature change dans la session vitesse (facteur ajouté) : conflit de fusion.
- `speak` prend la voix retenue par `useVoice` (l'utilisateur ouvert) et, après TODO-64, sa vitesse (`useSpeechRate`, appliquée au moteur) ; il attend un moteur en `Initializing`, parle quand même en `LanguageMissing`, relance un moteur `Unavailable` : un appui est une demande de voix, comme sur la grille.
- `interrupt = true` : un second appui remplace le premier au lieu de s'empiler. En édition rien d'autre ne parle (`onStartEditing` a déjà coupé la voix).
- Appel direct au `speaker`, pas `say` : `say` ajoute le mot à la phrase.

**Fichiers.**
- `ui/board/BoardViewModel.kt` : `onEditorListen(text)` (`speaker.speak(text, interrupt = true)` puis `mediaVolume.refresh()`, comme `onSpeakMessage`) ; un texte vide n'arrive pas (bouton grisé).
- `ui/edit/CellEditorDialog.kt` : bouton et ligne d'avertissement ; paramètre `speech: EditorSpeech` (état de la voix, son coupé, action), à la manière d'`EditorApps` ; le texte dit calculé par une fonction pure partagée avec l'enregistrement (`spokenTextOf`, `savedSpokenText`), et la normalisation des espaces de l'éditeur sortie en une fonction (deux copies). L'ordre des avertissements vient de `visibleAlerts` (alerte de la grille) : voix en panne, son coupé, voix française manquante.
- `ui/board/BoardScreen.kt` : câblage.
- `res/values/strings_edit.xml` : libellé, description, trois avertissements.
- Tests.

**Invariants.** 1 : rien de réseau. 2 : la voix locale, comme la grille. 3 et 4 : rien n'est écrit.

## Envisagé et écarté

- État de la voix dans `CellEditorState` ou logique dans `CellEditing` : l'état de la voix vit déjà dans `BoardUiState.speechStatus`, `CellEditing` n'a pas le `speaker`. Les passer à l'éditeur depuis l'écran suffit.
- Bouton en icône dans le champ « Ce que dit la case » : il dit aussi le libellé quand ce champ est vide ; un bouton nommé sous le champ est plus clair pour l'adulte.
- Réutiliser les textes de la modale de panne : trop longs et parlent de « Réessayer », absent ici.
- Ouvrir la modale de panne de la grille depuis l'éditeur : une modale de plus par-dessus l'éditeur ; une ligne suffit.

## Observabilité

- Panne du moteur : `RecoveringSpeaker` la journalise et la publie dans `status` ; l'éditeur l'affiche.
- Son coupé : `mediaVolume.refresh()` à l'appui le relit ; l'éditeur l'affiche.
- Pas de réseau, pas de retry propre (ceux du `RecoveringSpeaker`).

## Plan de test

- `BoardViewModelTest` : `onEditorListen` dit le texte en coupant (`interruptions == [true]`), relit le volume, et la phrase de l'enfant ne change pas (rougit si l'appel passe par `say`, ou avec `interrupt = false`).
- `SpokenTextTest` (JVM) : `spokenTextOf` rend le texte parlé ramené, ou le libellé si vide (données asymétriques) ; `savedSpokenText` rend `null` pour un texte vide ou égal au libellé aux espaces près.
- `EditorSpokenTextTest` (instrumenté) : un texte parlé tapé avant de passer la nouvelle case en Dossier n'est pas gardé.
- Instrumenté (`EditorListenTest`, à lancer après les sessions) : bouton grisé libellé vide, actif après saisie, l'appui transmet le texte parlé, absent pour un dossier et une case Appli ; avertissements annoncés, dans l'ordre de l'alerte de la grille, aucun quand tout va bien.

## Revue du plan

Niveau standard : relecture contre le code, sans agent.
- `speak` en `Unavailable` relance le moteur (`RecoveringSpeaker.speak`, `restart(pending = text)`) : vérifié.
- `preview` ne fait rien hors `Ready` : vérifié (`RecoveringSpeaker.preview`).
- La voix de l'utilisateur ouvert suit `useVoice` depuis `BoardViewModel` (flux des utilisateurs) ; la vitesse suivra le même flux (`VITESSE-PAROLE.md` § Parole) : vérifié dans le plan voisin.
- Appelants de `CellEditorDialog` : `BoardDialogs.CellEditorDialogs` seul, plus les tests instrumentés `ui/edit/` (à adapter).
