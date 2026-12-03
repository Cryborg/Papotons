# Liste des écrans : supprimer sur la ligne, ranger par glisser-déposer

Demande de Franck (2026-12-03) : « je ne vois pas de bouton supprimer dans la modale, je ne peux que renommer » (il n'a qu'un écran : la modale cache Supprimer pour le dernier), « je préférerais avoir un bouton supprimer sur la ligne », et « pour réordonner les écrans je préférerais le glisser-déposer plutôt que deux boutons ». Revient sur la décision du 2026-11-30 « flèches grisées aux bouts de la liste des écrans ».

## Contrat et fichiers touchés

Dans Réglages > Écrans, chaque ligne porte, de gauche à droite : le nom et la taille, Modifier, Supprimer, puis une poignée de glisser (en fin de ligne, la place habituelle de Material).
- **Supprimer** : toujours affiché ; grisé pour le dernier écran (même raison que les flèches d'avant : un bouton qui disparaît renvoie le focus de TalkBack en haut). Il ouvre la confirmation existante (`DeleteScreenDialog`), qui quitte la modale d'écran ; la modale d'un écran existant ne garde que le nom (et la taille, voir `SCREEN-SIZE-CHANGE.md`).
- **Glisser-déposer** : la poignée suit le doigt dès l'appui (pas d'appui long : la poignée n'a pas d'autre geste, et elle consomme le geste pour que la page ne défile pas) ; la ligne tirée se décale sous le doigt, au-dessus des autres ; au lâcher, l'écran prend le rang de la ligne sous son centre (`dropIndex`). Un lâcher sur son propre rang n'appelle rien. Après un déplacement, la ligne garde son décalage jusqu'à l'ordre relu (sinon elle revient à sa place une image avant de sauter à la nouvelle). Les autres lignes ne s'animent pas (V1). Pas de défilement automatique au bord (V1) : pour aller loin sur un petit écran, plusieurs glisser ou les actions d'accessibilité.
- Le geste imite `CellDragAndDrop.kt` : un seul doigt propriétaire, `onDragCancel` (Réglages fermés pendant le glisser), rang et liste lus par `rememberUpdatedState` (la clé `key(screen.id)` survit au réordonnancement), décalage lu seulement dans `graphicsLayer`, poignée inerte quand on ne peut pas déplacer.
- **Accessibilité** : le nœud fusionné du nom (le seul arrêt TalkBack de la ligne) porte deux actions personnalisées, « Monter <nom> » et « Descendre <nom> » (TalkBack, accès par contacteur), absentes aux bouts (une action ne prend pas le focus, sa disparition ne le déplace pas), et qui rendent `false` quand on ne peut pas déplacer ; modèle : `moveActions` de `CellDragAndDrop.kt`. La poignée est décorative pour TalkBack.
- Le double geste reste gardé par `canMoveScreens` (on attend l'ordre relu).

Fichiers :
- `data/board/BoardDao.kt` : `moveScreen(profileId, boardId, targetIndex)` remplace l'échange avec le voisin : l'écran prend le rang [targetIndex] (borné à la liste), les autres gardent leur ordre ; les rangs existants sont réattribués dans le nouvel ordre, en passant par des rangs négatifs temporaires (index unique). Vrai si l'ordre a changé.
- `data/board/BoardRepository.kt`, `ui/settings/ScreensViewModel.kt` : `moveScreen(boardId, targetIndex)` / `onMove(screenId, targetIndex)`.
- `ui/settings/ScreensPage.kt` : la ligne (poignée, Supprimer, actions), la confirmation de suppression, l'état du glisser ; `ui/settings/ScreenDrag.kt` : `dropIndex`, fonction pure (rang visé d'après les hauteurs des lignes et le décalage).
- `ui/settings/ScreenDialog.kt` : plus de Supprimer ni de confirmation (déplacée).
- `res/drawable/ic_drag_handle.xml`, `ic_delete.xml` (icônes Material, Apache 2.0) ; `res/values/strings_screens.xml` (description de Supprimer, de la poignée retirée, actions).
- Tests : `BoardScreensTest` (déplacement), `ScreenDragTest` (nouveau), `ScreensViewModelTest`, `ScreensPageTest`, `SettingsDialogTest` (instrumenté).
- `docs/TODO.md` § Décisions actées : la décision du 2026-11-30 révisée.

Invariants : 4 (rien n'est supprimé sans confirmation ; la suppression elle-même ne change pas), 3 (non concerné : l'ordre des écrans n'est pas une position de case).

## Envisagé et écarté

- Garder les flèches à côté de la poignée : Franck les remplace ; les actions personnalisées gardent le rangement sans geste.
- Appui long sur toute la ligne pour glisser : se confond avec le défilement de la page et avec Modifier.
- `LazyColumn` et une bibliothèque de réordonnancement : la page des Réglages est une `Column` qui défile ; une dépendance de plus pour vingt écrans au plus (`MAX_SCREENS`).
- Défilement automatique au bord pendant le glisser : reporté (il faudrait passer l'état de défilement de la page à la liste).
- Animer le décalage des autres lignes : reporté.
- Échanges successifs avec le voisin pendant le glisser : une écriture par rang franchi, des échecs à moitié faits.

## Observabilité

`moveScreen` journalise « Screen N moved to index I » ; un échec passe par `SettingsWork` (message « L'écran n'a pas pu être déplacé », journal). Un lâcher sans changement de rang n'écrit rien.

## Retries et limites

Sans objet (base locale).

## Plan de test

1. `BoardScreensTest` : trois écrans A, B, C ; A vers le rang 2 donne B, C, A (asymétrique : un échange avec le voisin donnerait B, A, C) ; C vers 0 donne C, A, B ; rang hors liste borné ; même rang : faux, rien d'écrit ; écran d'un autre utilisateur : `ScreenNotFoundException`. Rangs avec trous (après une suppression) gardés en ordre.
2. `ScreenDragTest` : hauteurs inégales (48, 96, 48) ; décalage nul : même rang ; décalage d'une demi-ligne voisine : rang voisin ; au-delà du bas ou du haut : borné.
3. `ScreensViewModelTest` : `onMove` passe le rang visé.
4. `SettingsDialogTest` (instrumenté) : Supprimer sur la ligne ouvre la confirmation, puis appelle `onDelete` ; grisé avec un seul écran ; les actions Monter et Descendre appellent `onMove` avec le rang voisin et manquent aux bouts ; glisser la poignée du premier écran sous le second (`performTouchInput { down; moveBy; up }`) appelle `onMove(id, 1)` ; un glisser trop court n'appelle rien.
5. À réécrire : `BoardDaoTest` (instrumenté, le seul qui vérifie le vrai index unique avec les rangs négatifs), `BoardProfilesTest`, `ScreensViewModelTest` (« not moved »), `ScreensPageTest`, et dans `BoardScreensTest` l'ensemble des rangs après déplacement, pas seulement l'ordre.
