---
last_updated: 2026-12-01
source: quick-wins
---

# Quick wins : dernier classement

_Passage du 2026-12-01, filtré sur ce que voient les utilisateurs et les accompagnants. 3 retenus, 13 écartés, 1 élagué._

### Palier 1 : petit, gain net

**TODO-58** *(S, moyen-haut)* : après une restauration, une image qui manquait s'affiche aussitôt au lieu de laisser la case vide (`PictogramImages` publie un id constaté manquant, `CellPhotos.restore` relance `ensureLoaded`), `PictogramImages.kt:150-173`, `CellPhotos.kt:160-176`.

### Palier 2 : gain réel, plus de surface

**TODO-57 + TODO-49** *(M, moyen-haut)* : un mot de la phrase garde son image quand l'adulte change ou supprime sa case, ou supprime son écran (pas d'effacement immédiat, ménage du lancement nourri des images de la phrase restaurée), `CellEditing.kt:387-396`, `ScreensViewModel.kt:56`, `BoardRepository.kt:635-648`.
**TODO-27** *(S, faible-moyen)* : les flèches de la page des écrans ne restent plus grisées quand `moveScreen` ne bouge rien (le dépôt lève, `canMove` extrait et testé), `ScreensPage.kt:65`, `BoardDao.kt:282`.

## Écartés

- **TODO-63** : visible (accompagnants perdus sans avis), mais design : « correctif à concevoir ».
- **TODO-50** : visible (glisser décalé), mais à re-vérifier : prémisse contredite, à fermer après un glisser vérifié sur un téléphone.
- **TODO-20** : visible (photos qui clignotent sur une très grande grille), mais décision technique et rendu à voir sur appareil.
- **TODO-40** : visible (voix coupée au retour dans l'appli), mais mesurer d'abord sur une tablette sans voix française locale.
- **TODO-26, TODO-28, TODO-52, TODO-56** : hors filtre, rien de visible aujourd'hui (garde-fou d'import, décodage répété en arrière-plan, dette latente).
- **MVP-12** : gros chantier, décision à valider (§ 3 du plan).
- **MVP-6** : gros chantier, hors code (test fermé).
- **IDEE-1** : gros chantier en tranches (`docs/designs/GRAMMAIRE.md`).
- **IDEE-8** : décision produit (choix du § 6 de l'étude).
- **IDEE-2, IDEE-4, IDEE-5, IDEE-6, IDEE-7** : idées à concevoir.

## Élagués

- **TODO-66** (mode accompagnant) : supprimé de `docs/TODO.md`, livré par la fusion `1e1997b`, ancêtre de `origin/main` ; la décision du 2026-11-30 « mode accompagnant » consigne l'écart (Partager et Imprimer dans les Réglages, plus dans la barre).
