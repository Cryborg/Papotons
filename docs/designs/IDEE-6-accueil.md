# IDEE-6 (tranche) : retour à l'accueil après un mot pris dans un dossier

Source : `docs/TODO.md` § Idées, IDEE-6. Seule cette tranche est livrée (Franck, 2026-12-03 : « pas bête du tout ») ; le reste d'IDEE-6 (file des appuis, prononciation mot par mot, choix du moteur) reste dans l'entrée.

## 1. Contrat et fichiers touchés

**Comportement.** Un réglage par utilisateur, éteint par défaut : « Revenir à l'accueil après un mot d'un dossier » (« accueil » au sens du bouton Accueil de la barre : la racine de l'onglet ouvert). Allumé, un mot touché dans un dossier (grille affichée ouverte depuis un dossier : `uiState.board.canGoBack`, pas la taille de la pile, qui change avant l'affichage) se dit, entre dans la phrase, puis l'écran revient à sa racine, comme le bouton Accueil. Même chose pour une forme choisie sur la page des formes d'un verbe ouverte depuis un dossier.

- Un mot de l'écran lui-même : rien ne change. Un dossier touché dans un dossier : on y entre (ce n'est pas un mot).
- Le clavier n'est pas un dossier : un mot tapé ne fait pas revenir.
- Mode édition : un mot s'édite, rien ne parle ni ne revient (inchangé).
- L'accueil est la racine de l'écran ouvert (`stack.first()`), pas le premier écran : un enfant sur l'onglet « Jeux » revient à « Jeux ».
- Sauvegardé dans le `.obz` (clé `ext_papotons_returns_home`, écrite seulement quand allumé ; absente : éteint).

**Fichiers.**
- `data/profile/ProfileEntity.kt` : colonne `returns_home_after_folder_word INTEGER NOT NULL DEFAULT 0`, dans la migration 10 → 11 commune (voir MVP-16).
- `domain/Profile.kt` : `returnsHomeAfterFolderWord: Boolean = false`.
- `data/board/BoardDao.kt`, `BoardRepository.kt` : `setReturnsHomeAfterFolderWord`, dans `write {}`.
- `backup/BackupArchive.kt`, `backup/CorruptedCopyRecovery.kt` (`== 1L`, remise à éteint l. 137) : comme MVP-15.
- `ui/settings/ProfilesViewModel.kt`, `ProfilesPage.kt` (`ProfileActions`, `OPTION_FAILURES`, `message`), `SettingsDialog.kt` (interrupteur sous celui de MVP-15, aperçus), `ui/board/BoardScreen.kt` (branchement), `FakeBoardDao`, `SettingsDialogTest` : échec `ProfileFailure.HomeReturnNotSaved`.
- `ui/board/BoardViewModel.kt` : `onCellClick` (branche mot) et `onVerbFormClick` reviennent à la racine après `say` quand le réglage est allumé et que la pile a plus d'une grille, avec la même mise à jour que `onHome`.
- Libellés.

**Invariants.** 3 : la navigation change, aucune case ne bouge ; la planification motrice gagne (même chemin depuis l'accueil pour chaque mot). 4 : migration additive automatique, testée ; export et ancien `.obz` comme MVP-15. 1, 2 : rien.

## 2. Envisagé et écarté

- **Réglage par dossier** (comme certaines applis de CAA) : plus fin, mais un champ de plus par case de dossier, l'éditeur à revoir, la sauvegarde aussi. V2, reporté ; le réglage par utilisateur couvre la demande.
- **Revenir au dossier parent plutôt qu'à l'accueil** : non demandé.
- **Une migration par livraison (11, 12, 13)** : Room n'exporte que le schéma de la version courante ; un correctif de revue sur une version antérieure imposerait d'éditer ses JSON à la main, et `LATEST_SCHEMA` monterait trois fois. Écarté pour une migration 10 → 11 commune ; les trois commits partent ensemble (aucun n'est publié seul).

## 3. Observabilité

Aucune nouvelle panne possible côté navigation (mise à jour en mémoire de la pile, déjà sauvée). Réglage non enregistré : échec affiché et journalisé par `SettingsWork`, comme MVP-15.

## 4. Retries et limites

Sans objet (ni réseau ni écriture hors du réglage).

## 5. Plan de test

`BoardViewModelTest` :
- allumé, mot dans un dossier → la pile revient à `[racine]`, le mot est dit et dans la phrase ;
- éteint → la pile reste dans le dossier ;
- allumé, mot de l'écran racine → la pile ne change pas ;
- allumé, dossier dans un dossier → on y entre (pile + 1) ;
- allumé, dossier de deux niveaux, mot → racine (attrape un simple `onBack`) ;
- allumé, forme d'un verbe d'un dossier → racine ;
- allumé, mot tapé au clavier ouvert depuis un dossier → la pile reste.

- réglage lu par `repository.observeProfiles` (attrape un mappage oublié).

Sauvegarde : aller-retour et ancien `.obz` comme MVP-15 ; récupération d'une copie sans la colonne : éteint. `MigrationTest` 10 → 11 (colonne à 0).
