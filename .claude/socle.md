# Socle : réglages de Papotons

Lu par les skills et agents du plugin `socle` (review-and-fix, lessons, push-own, plan-reviewer, invariants-checker) et de `socle-android`. Les règles de code restent dans le CLAUDE.md : ce fichier ne dit que COMMENT l'outillage s'applique ici. Il n'est pas chargé à chaque session, seulement quand une skill le lit.

## Projet

- Stack : Kotlin 2.4.20, Jetpack Compose (Material 3), Hilt, DataStore, Room. Aucun Firebase.
- Langue du code : anglais. Langue des textes affichés : français seulement (`values/`)
- Branche : `main`
- Base du diff par défaut : travail du jour sur `main` (parent du premier commit depuis minuit) et l'arbre non commité

## Gates

Toutes les tâches d'une gate dans UN seul appel Gradle (un tour de file et une configuration au lieu de trois), une fois, à la fin. Pendant le travail, seulement les tests du code touché (`bash .claude/scripts/gradle-queue.sh testDebugUnitTest --tests '<motif>'`).

- toujours, à la fin : `bash .claude/scripts/gradle-queue.sh testDebugUnitTest lintDebug` (les tests compilent déjà le code : pas de `compileDebugKotlin` à part ; `MissingTranslation` en erreur, aucune baseline)
- si ressources, manifeste ou catalogue de versions : ajouter `assembleDebug` au même appel
- si code instrumenté touché : `bash .claude/scripts/gradle-queue.sh connectedAndroidTest`

## Revue

- Checklist de stack : skill `socle-android:kotlin-compose`
- Checklist du projet : aucune pour l'instant
- Scan mécanique : `bash tools/audit/mechanical-scan.sh --pretty` (règles communes de l'atelier)
- Vérificateur d'invariants : `socle:invariants-checker`
- Sujets sensibles (déclenchent la boucle complète) : perte des grilles de l'utilisateur (stockage, migration, import, export, sauvegarde), toute dépendance ou appel réseau (invariant 1), position des cases (invariant 3), synthèse vocale, accessibilité

| Segment | Fichiers | Agents en plus de `socle:code-reviewer` |
|---|---|---|
| ui-compose | Composables, thème, `Modifier` | `socle-android:accessibility-auditor`, `socle-android:performance-deep` |
| données | stockage des grilles (`data/`, `app/schemas/`), import et export, sauvegarde | `socle:silent-failure-hunter` |
| dépendances | `gradle/libs.versions.toml`, `app/build.gradle.kts`, manifeste | `socle-android:security-auditor` (invariant 1 : rien qui collecte ou coûte) |
| gros changements | plus de 4 fichiers ou nouvelles abstractions | `socle-android:code-maintainability-guardian` |
| tests | `src/test/`, `src/androidTest/` | `socle:test-analyzer` |
| comments | KDoc ou commentaires ajoutés ou modifiés | `socle:comment-analyzer` |

## Faux positifs connus

- Fond `Color.Black` en dur dans `ui/splash/StudioSplashScreen.kt` : carton de l'éditeur, identique d'une appli à l'autre (brique `splash`).
- R15 du scan mécanique sur `speech/SpeechUnavailableDialog.kt`, `ui/board/LostBoardsDialog.kt`, `speech/VolumeLockedDialog.kt`, `ui/board/ScreenTabs.kt`, `ui/board/EditBanner.kt`, `caregiver/ParentalGateDialog.kt`, `ui/edit/FolderChoiceSection.kt`, `ui/about/AboutDialog.kt`, `backup/RestoreConfirmDialog.kt`, `backup/RecoveryChoiceDialog.kt`, `ui/settings/SettingsDialog.kt`, `ui/settings/ProfileDialog.kt`, `caregiver/CaregiverDialog.kt`, `ui/settings/ScreenDialog.kt` et `ui/settings/BoardSizeChoice.kt` : leurs boutons portent un texte (dans `FolderChoiceSection`, chaque puce porte le nom du dossier ; dans `BoardSizeChoice`, la ligne `selectable` fusionne titre et description ; dans `ScreenTabs`, l'onglet porte le nom de l'écran), qui leur sert de description.
- R9 du scan mécanique sur `data/photo/CellPhotos.kt` et `data/pictogram/PictogramImages.kt` : ensembles concurrents d'un singleton (photos absentes déjà signalées, photos illisibles, images attendues par une case), jamais un état Compose.
- R12 du scan mécanique sur `data/pictogram/ArasaacClient.kt` : le `launch` est le gardien qui ferme la connexion à l'annulation, enfant structuré du `withContext` qui l'attend.
- R10 du scan mécanique sur `caregiver/ParentalGateDialog.kt` et `caregiver/CaregiverGateDialog.kt` : le toast « Réponse incorrecte » (ou « Code incorrect ») est voulu, TalkBack le lit et il survit à la fermeture du contrôle (une snackbar disparaîtrait avec lui).
- R10 du scan mécanique sur `backup/BackupSection.kt` : la sauvegarde ou la restauration revenue trop tard se dit par un toast, parce que les Réglages se ferment avec le mode accompagnant et leur message avec eux.
- R10 du scan mécanique sur `ui/board/BoardSharing.kt` et `ui/board/BoardRoute.kt` (échec du changement d'enfant ou de la création d'un écran) : le partage raté, sans appli de partage, le changement d'enfant raté depuis la liste des personnes ou l'écran pas créé depuis le « + » de la barre se disent par un toast, lu par TalkBack, qui passe au-dessus des Réglages ou de la grille (aucune snackbar n'y est posée).
- Un seul accompagnant illisible fait mettre toute la liste de côté (`parseCaregivers`, ex-TODO-80) : limite acceptée par le chantier du PC le 2026-12-19. La liste est un seul texte que l'appli écrit en entier (`toJson`), donc un enregistrement abîmé seul dans un JSON resté valide demande une altération du disque à l'intérieur du fichier ; le texte d'origine est gardé (`caregivers_corrupted`), les Réglages le signalent, et un adulte garde l'accès par la question parentale.
- La recherche de pictos (`ui/edit/PictogramSearchDialog.kt`, `rememberSaveable` de `query` sans `key` d'ouverture) peut reprendre, après un processus tué pendant qu'elle était ouverte, le texte tapé pour une autre case : rien ne part sans « Chercher » et aucune case ne change. Il faut que l'appli soit tuée la modale ouverte. Accepté le 2026-12-22 par la relecture du code.
- Sur une tablette en écran partagé, `BoardSize.forNewProfile` peut lire le petit côté de la fenêtre et donner la grille moyenne à un nouvel utilisateur : il faut faire le premier lancement ou ajouter un utilisateur en écran partagé, rien n'est perdu, et l'adulte peut recréer l'utilisateur en plein écran. Accepté le 2026-12-29 par la relecture du code.
- Sur téléphone, la reprise d'une base abîmée peut choisir un écran « Standard » vide comme premier écran (`legacyFirstScreenOf` préfère `HOME_BOARD_ID` à l'accueil moyen) : il faut une base abîmée dont tous les rangs d'écran se relisent vides et un écran standard créé à la main, et les grilles restent dans la base et dans l'export. Accepté le 2026-12-29 par la relecture du code.
- La ligne de mise à jour des Réglages (`update/InAppUpdateManager.kt`, `refreshStatus`) garde son état d'avant si Play ne répond pas juste après une annulation ou un téléchargement raté : rien n'est perdu, et le retour suivant dans l'appli la remet d'aplomb. Accepté le 2026-12-29 par la relecture du code.

## Plan

Points que `plan-reviewer` doit attaquer en plus de sa checklist générique.

- Une nouvelle dépendance ou un appel réseau respecte-t-il l'invariant 1 (zéro collecte, zéro coût) ?
- Une modification de grille peut-elle déplacer une case existante (invariant 3) ?
- Un changement de stockage peut-il perdre des grilles (invariant 4) ?
- L'utilisateur peut-il encore parler sans réseau (invariant 2) ?

## Mémoire

- Règles normatives : `CLAUDE.md`
- Décisions actées : `docs/TODO.md` § Décisions actées
- Procédures : `docs/regles/`
- Contexte et étude : `docs/ETUDE.md`
- Mémoire auto : `.claude/memoire-auto/` (lien symbolique depuis `~/.claude/projects/-home-franck-projets-Papotons/memory`)
- Dette : `docs/TODO.md`

## Backlog

- Dette, feuille de route et idées : `docs/TODO.md`, une entrée par sujet, avec un ID stable (`TODO-n`, `MVP-n`, `IDEE-n`, `D-n`)
- Signaux de production : aucun pour l'instant
- Décisions actées : `docs/TODO.md` § Décisions actées
- Plans et specs : `docs/designs/<ID>.md`
- Une entrée livrée est SUPPRIMÉE dans le commit qui la livre (pas d'archive, la leçon va en mémoire)

## Livraison

- Isolation : worktree dans `.claude/worktrees/<slug>` pour les sessions parallèles et les routines de nuit (préparation : copier `local.properties`)
- Destination : push direct sur `main`
- Feu vert avant d'envoyer : « Je pousse ? » et attendre le GO (dépôt public)
- Ne jamais : déployer, monter une version

## Git

- Langue des commits : français
- Conventional Commits, un commit par sujet, aucune attribution à l'IA
- Commit et push : commit local via `socle:push-own`, push sur GO
- Sessions parallèles sur la même copie de travail : oui
