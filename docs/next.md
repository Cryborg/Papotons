---
last_updated: 2026-12-03
source: next
---

# La suite : dernier classement

_Passage du 2026-12-03 (second de la journée). 2 retenus, 20 écartés, 0 élagué._

## À coder maintenant

### Palier 1 : gain net, petit correctif

**TODO-72** *(S, gain moyen)* : borner la position aux dimensions de la grille dans `insertWord`, `insertFolder` et `insertFolderLink` (refus `IllegalArgumentException`, déjà rendu en message par l'éditeur), un test DAO par insertion, `data/board/BoardDao.kt:448`, `:596`, `:628`.

### Palier 2 : tranche après une mesure bon marché

**TODO-71** *(XS, gain faible)* : tranche : lancer `SettingsDialogTest.resetSettingsAreSaidWithTheirOwnText` en boucle sur l'émulateur, puis attendre l'avis (`waitUntil` ou `waitForIdle`) avant l'assertion si l'échec se reproduit, `SettingsDialogTest.kt:441`.

## Écartés

- **TODO-63** : design (« correctif à concevoir », avis à voir à l'écran).
- **TODO-50** : mesurer d'abord (prémisse contredite, à fermer après un glisser vérifié sur téléphone).
- **TODO-20** : décision produit (cache ou borne à l'import), rendu à voir sur appareil.
- **TODO-40** : mesurer d'abord (à éprouver sur une tablette sans voix française locale).
- **MVP-12** : gros chantier, avec une décision à valider (§ 3 du plan).
- **IDEE-1** : gros chantier (plan en tranches dans `docs/designs/GRAMMAIRE.md`).
- **MVP-6** : hors code (test fermé).
- **MVP-13** : décision produit (dimensions et seuil de grand écran à trancher).
- **MVP-14** : gros chantier (fonctionnalité entière).
- **MVP-15** : design (« à concevoir » : réglage, fin de lecture, lecture coupée).
- **MVP-16** : design (stockage, images gardées par le ménage, TalkBack et contacteur à concevoir).
- **IDEE-2, IDEE-4, IDEE-5, IDEE-6, IDEE-7, IDEE-8** : idées, fonctionnalités entières non conçues.
- **Décisions à trancher** (échecs imprévus de la sauvegarde, barre de l'enfant, retours de test sans réponse) : décision produit.

## Élagués

Aucun : les six items du passage précédent (TODO-69, TODO-70, TODO-26, TODO-56, TODO-28, TODO-52) ont été livrés dans la journée (`0366173`, `e9e6e40`, `f7b66e6`, `54a2883`, `6204d6a`, `c205af9` et `8f92693`) et leurs entrées sont déjà absentes du backlog. Rien d'autre n'est couvert par `origin/main` (`e98436c`) ; aucune PR ni branche ouverte (`origin/claude/routines` n'a rien de plus que `main`).
