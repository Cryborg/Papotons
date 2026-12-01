---
last_updated: 2026-11-30
source: quick-wins
---

# Quick wins : dernier classement

_Passage du 2026-11-30 (second). 7 retenus, 14 écartés, 0 élagués._

### Palier 1 : petit, gain net

**TODO-58** *(S, moyen-haut)* : après une restauration, une image qui manquait s'affiche aussitôt (`PictogramImages` publie un id constaté manquant, `CellPhotos.restore` relance `ensureLoaded`), `PictogramImages.kt:150-173`, `CellPhotos.kt:160-176`.
**TODO-26** *(XS, faible)* : une version de manifeste fractionnaire (`2.5`) est refusée `NotPapotons`, plus lue comme 2, `BackupArchive.kt:304`, test dans `BackupArchiveTest`.
**TODO-28** *(S, moyen)* : un picto téléchargé illisible n'est plus relu ni redécodé à chaque affichage (ensemble `unreadable` comme `CellPhotos`), `PictogramImages.kt:87`.

### Palier 2 : gain réel, plus de surface

**TODO-57 + TODO-49** *(M, moyen-haut)* : un mot de la phrase garde son image quand l'adulte change ou supprime sa case (pas d'effacement immédiat, ménage du lancement nourri des images de la phrase restaurée), `CellEditing.kt:414-423`, `ScreensViewModel.kt:56`, `BoardRepository.kt:617-633`. À livrer après la fusion de TODO-66 et TODO-68, qui touchent les mêmes fichiers.
**TODO-27** *(S, faible-moyen)* : les flèches de la page des écrans ne restent plus grisées quand `moveScreen` ne bouge rien (le dépôt lève, `canMove` extrait et testé), `ScreensPage.kt:65`, `BoardDao.kt:272-273`.

### Palier 3 : dette latente

**TODO-52** *(S, faible)* : dimensions des tailles de grille en chaînes paramétrées alimentées par `homeRowCount` et `homeColumnCount`, `strings_settings.xml:44-49`, `BoardSize.kt:18-20`.
**TODO-56** *(S, faible)* : nom de fichier d'un picto téléchargé en une seule source (`downloadedFileName` et son inverse dans `PictogramImages`), `PictogramImages.kt:72`, `BoardBackup.kt:392`, `BoardRepository.kt:64`.

## Écartés

- **TODO-63** : design (« correctif à concevoir ») et chevauche le mode accompagnant en cours (TODO-66).
- **TODO-50** : à re-vérifier : prémisse contredite le 2026-11-30, à fermer après un glisser vérifié sur un téléphone.
- **TODO-20** : décision technique (cache en ordre d'accès ou borne à l'import) et rendu à voir sur appareil.
- **TODO-40** : mesurer d'abord, sur une tablette sans voix française locale.
- **TODO-66** : en cours, worktree `claude/mode-accompagnant-a26be8`.
- **TODO-68** : en cours, worktree `claude/applis-barre-du-bas-216113`.
- **TODO-67** : attend la fusion de TODO-66 et TODO-68.
- **MVP-12** : gros chantier, décision à valider (§ 3 du plan).
- **MVP-6** : gros chantier, hors code (test fermé).
- **IDEE-1** : gros chantier en tranches (`docs/designs/GRAMMAIRE.md`).
- **IDEE-8** : décision produit (choix du § 6 de l'étude).
- **IDEE-2, IDEE-4, IDEE-5, IDEE-6, IDEE-7** : idées à concevoir.

## Élagués

Aucun : les entrées livrées du passage précédent (TODO-17, 21, 24, 30, 44, 61) étaient déjà retirées du backlog.
