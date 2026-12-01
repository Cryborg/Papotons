# TODO-27 : flèches des écrans grisées après un déplacement sans effet

## Prémisse (vérifiée le 2026-12-01 sur `be29d5c`)

VIVANT, pointeurs dérivés : `canMove` est à `ScreensPage.kt:65` (l'entrée disait 71).

- `ScreensPage` retient `orderBeforeMove = screens` avant d'appeler `onMove`, puis rend les flèches seulement quand `failure != null` ou quand la liste affichée a changé.
- `BoardDao.moveScreen` lève `ScreenNotFoundException` pour un écran absent du profil, mais rend `false` sans lever quand l'écran n'a pas de voisin du côté demandé (ou pour un décalage nul).
- `BoardRepository.moveScreen` ne fait de ce `false` qu'un journal absent : `work.run` finit sans échec, la liste ne change pas, les flèches restent grisées jusqu'à la sortie de la page.
- Les flèches des bords sont grisées par l'interface : un déplacement sans voisin n'arrive que quand la liste affichée est en retard sur la base. Le cas de la bascule d'utilisateur décrit par l'entrée lève déjà (ids d'un autre profil, `index < 0`) ; le trou qui reste est le « pas de voisin », mais c'est le même contrat : la page attend « déplacé, ou échec ».

## Contrat et fichiers touchés

Contrat : `BoardRepository.moveScreen` déplace l'écran ou lève. Rien ne bouge en silence.

- `data/board/Screens.kt` : `ScreenNotMovedException(boardId, offset)`, à côté de ses sœurs (`ScreenNotFoundException`, `LastScreenException`).
- `data/board/BoardRepository.kt` : `moveScreen` lève `ScreenNotMovedException` quand le DAO rend `false`.
- `ui/settings/ScreensPage.kt` : `canMoveScreens(isWorking, failure, orderBeforeMove, screens)` en fonction pure `internal`, appelée par la page.
- Tests : `BoardScreensTest` (déplacement au bord, écran d'un autre profil), `ScreensViewModelTest` (échec dit), nouveau `ScreensPageTest`.
- `docs/TODO.md` : entrée supprimée. `docs/en-cours.json` : ce plan dans `termines`.

Message affiché : `screen_not_moved` existant, « L'écran n'a pas pu être déplacé. Réessayez. » Juste pour un adulte : au nouvel essai, la liste est relue et les flèches des bords sont grisées comme il faut.

Invariants : 3 (position des cases) non concerné, l'ordre des écrans ne change que sur un appui ; 4 non concerné, aucune écriture de plus.

## Envisagé et écarté

- `ScreenNotFoundException` comme le propose l'entrée : sa KDoc dit « n'est pas (ou plus) un écran de cet utilisateur », ce qui serait faux dans le journal pour un écran présent sans voisin. Une exception sœur, d'une ligne, garde un journal juste.
- `check(isMoved)` (`IllegalStateException`) : `SettingsWork` l'attrape aussi, mais ce n'est pas une erreur de programmation, c'est un id ou un ordre périmé, comme `ScreenNotFoundException`.
- Faire lever le DAO lui-même : change aussi `BoardDaoTest` (instrumenté, pas lançable ici) pour rien de plus ; le dépôt reste la frontière des exceptions de l'interface, comme `renameScreen` (`count == 0`).

## Observabilité

L'échec passe par `SettingsWork.report` : `Log.e` avec `NotMoved`, l'id visé et l'exception (qui porte l'id et le décalage), puis `failure` posé, affiché sous la liste et lu par la page pour rendre les flèches.

## Plan de test

- `BoardScreensTest` : monter le premier écran ou descendre le dernier lève `ScreenNotMovedException` et ne change aucun rang (casse : supprimer le `throw` du dépôt, le test rougit).
- `BoardScreensTest` (autre profil) : déplacer l'unique écran d'Anna lève et ne touche à rien.
- `ScreensViewModelTest` : monter le premier écran pose `NotMoved` et rend la main (`isWorking` faux), sans rien déplacer.
- `ScreensPageTest.canMoveScreens` : pendant l'écriture, non ; ordre inchangé sans échec, non ; ordre relu, oui ; échec avec ordre inchangé, oui (casse : retirer `failure != null`, ce cas rougit) ; aucun déplacement demandé (`null`), oui.

Relecture du plan (niveau léger, sans agent) : seul appelant de `BoardRepository.moveScreen` : `ScreensViewModel.onMove` (`work.run`, qui attrape `SQLiteException`) ; `ScreensViewModelTest` l'appelle par `onMove` pour un vrai échange (second appui ignoré), inchangé.
