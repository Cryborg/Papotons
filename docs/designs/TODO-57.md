# TODO-57 et TODO-49 : un mot de la phrase garde son image

## Prémisse (vérifiée le 2026-12-01 sur `be29d5c`)

- TODO-49, VIVANT : `CellEditing.writeCellContent` efface l'ancienne photo d'une case dès sa mise à jour (`photos.delete(previousPhoto)`), `CellEditing.onEditorDelete` efface les photos rendues par `repository.deleteCell`, `ScreensViewModel.onDelete` celles de `repository.deleteScreen`. La phrase (`BoardViewModel.message`, recopiée dans `SavedStateHandle` sous `MESSAGE_KEY`) garde `Picture.Photo(nom)` : le mot n'a plus d'image.
- TODO-57, VIVANT : `BoardRepository.sweepOrphanImages` (une fois par processus, lancé par `BoardViewModel.reopenHome`) n'épargne que `boardDao.referencedImages()`. Après la mort du processus, la phrase revient (`restoredMessage`) et le ménage efface le picto téléchargé ou la photo d'un mot dont la case a été supprimée ou changée.
- Les pictos téléchargés ne sont jamais effacés hors du ménage : seul TODO-57 les touche. Les photos le sont par les deux chemins.

## Contrat

Une image qu'un mot de la phrase en cours vise n'est jamais effacée : ni sur le moment (photo d'une case remplacée ou retirée, case supprimée, écran supprimé, utilisateur supprimé), ni par le ménage du lancement. Une photo épargnée ainsi n'est plus visée par aucune case : le ménage d'un lancement suivant, où la phrase ne la vise plus, l'efface (c'est le correctif que TODO-49 propose mot pour mot).

Tout le reste est inchangé, en particulier la règle actée de MVP-7 (« une photo retirée est vraiment retirée », vie privée et budget de sauvegarde) : une photo qu'aucun mot de la phrase ne vise s'efface toujours tout de suite.

Mécanisme, une seule source : `BoardViewModel` publie les images de sa phrase dans `BoardRepository` (`keepSentencePictures(pictures: Set<Picture>)`, champ `@Volatile`) à chaque changement de la phrase, y compris la phrase restaurée. Le dépôt, seul à connaître les photos libérées par une écriture, les filtre : `updateCell`, `deleteCell`, `deleteScreen` et `deleteProfile` ne rendent plus, parmi les photos « à effacer », celles de la phrase. Le ménage épargne `Picture.Pictogram(id)` et `Picture.Photo(nom)` de cet ensemble, lu au moment où il tourne. Les appelants (`CellEditing`, `ScreensViewModel`, `ProfilesViewModel`) ne changent pas, à un commentaire près. L'ensemble publié est une copie, jamais modifiée ensuite. Supprimer l'utilisateur ouvert rend toutes ses photos : sa phrase part avec lui (la bascule sur un autre la vide), et sans cette règle explicite l'épargne dépendrait de l'ordre de reprise des coroutines entre la bascule et le filtre. Un utilisateur qui n'est pas ouvert garde l'épargne : une phrase restaurée après un repli d'`ensureHomeBoard` peut viser ses photos.

Ordre au lancement : la publication de la phrase restaurée doit précéder le ménage. Le collecteur de `message` est lancé dans `init` AVANT `reopenHome` : avec `Dispatchers.Main.immediate`, un `StateFlow` rend sa valeur courante tout de suite, la publication est faite avant même que l'ouverture de l'accueil commence ; avec un répartiteur qui met en file, l'ordre de lancement est gardé.

## Fichiers touchés

- `data/board/BoardRepository.kt` : `keepSentencePictures`, filtre des photos rendues par les quatre suppressions ou mises à jour, épargne dans `deleteAllOrphans`, KDoc à jour.
- `ui/board/BoardViewModel.kt` : publication de la phrase dans le collecteur de `message`, collecteur avancé avant `reopenHome`.
- Docs : `docs/designs/MVP-7.md` (la règle d'effacement immédiat épargne les photos de la phrase), `docs/designs/TODO-7.md` (le ménage épargne la phrase), `docs/TODO.md` (TODO-49 et TODO-57 supprimées), `docs/en-cours.json` (ce plan dans `termines`).
- Tests : `BoardRepositoryTest`, `BoardEditingTest`, `BoardScreensTest`, `BoardProfilesTest`, `BoardViewModelTest`.
- `ui/board/CellEditing.kt` : un commentaire seulement (l'ancienne photo rendue par le dépôt).

Invariants : 4 renforcé (aucun effacement de plus, seulement des effacements retenus) ; 2 renforcé (l'image d'un mot posé reste sur l'appareil) ; 1, 3 et 5 non concernés. Aucun changement de base ni de schéma.

## Envisagé et écarté

- Plus aucun effacement immédiat, le ménage seul collecteur : rouvrait la décision de MVP-7, et le ménage est arrêté pour de bon sur un appareil qui a connu une corruption (`CorruptedDatabaseCopies.prune` garde toujours une copie, TODO-7 garde-fou 2) : toute photo retirée y resterait à vie, et partirait dans chaque export (`putRecoveryMaterial`). Écarté.
- Filtrer dans les appelants (`CellEditing` lit `message`, `ScreensViewModel`…) : `ScreensViewModel` et `ProfilesViewModel` n'ont pas la phrase ; trois filtres au lieu d'un. Le dépôt rend déjà « les photos à effacer » : c'est lui qui les trie.
- Réécrire les mots de la phrase vers la nouvelle image (piste de TODO-49) : ne couvre ni la suppression de case ni celle d'écran, et changerait l'image d'un mot déjà dit. Écarté.
- Effacer dans le processus une photo épargnée dès que la phrase la lâche (ensemble de photos différées) : un mécanisme de plus pour un cas déjà rare (l'adulte change la photo d'un mot que la phrase montre) ; le ménage du lancement suivant s'en charge, comme TODO-49 le propose, en relisant les références en base. Effacer dès que la phrase lâche la photo, sans cette relecture, perdrait une photo qu'une restauration de sauvegarde aurait remise sous le même nom entre-temps. Limite connue : sur un appareil où le ménage est arrêté (copie corrompue), une telle photo reste, comme toute image orpheline aujourd'hui. Reporté.
- Passer la phrase en paramètre de `sweepOrphanImages` (piste de TODO-57) : le ménage aurait sa source et les effacements immédiats une autre. Une seule source dans le dépôt.
- Une ligne de journal comptant les images épargnées pour la phrase : il faudrait un troisième état dans `deleteOrphans` pour un compte sans usage. Écarté.

## Observabilité

Inchangée : le ménage journalise ce qu'il efface, ce qui le bloque et chaque effacement raté ; les suppressions journalisent leurs grilles. Aucun nom de fichier dans les journaux.

## Retries et limites

Aucun réseau, aucun service externe. Limites connues, acceptées :

- Un mot posé entre le filtre du dépôt et l'effacement par l'appelant (l'enfant touche la case, encore affichée avec l'ancienne photo, pendant que l'écriture de l'adulte se termine) perd sa photo : fenêtre de quelques millisecondes, déjà là avant.
- Un seul ensemble par processus : si deux instances de l'activité coexistent (multifenêtre), la dernière phrase publiée gagne. Non observé.

## Plan de test

Noms de fichiers reconnus par le ménage (`<uuid>.jpg`, `<chiffres>.png`), datés d'une heure (helper `image()`), et toujours un orphelin témoin effacé : sans lui, un ménage sauté passerait pour une épargne.

1. `BoardRepositoryTest` : `the sweep spares the images a word of the sentence still shows` : picto 13 et une photo UUID orphelins mais publiés par `keepSentencePictures` restent ; picto 14 et la photo UUID orpheline de `boardsWithImages` partent. Rougit si `deleteAllOrphans` ignore la phrase, une assertion par dossier.
2. Tests du dépôt, chacun près des tests de sa méthode (`BoardEditingTest`, `BoardScreensTest`, `BoardProfilesTest`) : pour chacune des quatre méthodes, une photo de la phrase épargnée ET une photo hors phrase rendue (`updateCell` qui retire A rend `null`, qui retire B rend B ; `deleteCell` de A rend une liste vide, de B rend B ; `deleteScreen` et `deleteProfile` sur des grilles portant les deux rendent seulement la photo hors phrase). Rougit si l'un des quatre ne filtre pas, ou filtre tout.
3. `BoardViewModelTest` : `the restored sentence keeps its images through the launch sweep` : `SavedStateHandle` avec `MESSAGE_KEY` (un mot à photo UUID, un mot à picto téléchargé), aucune case ne les vise, `filesDir` temporaire ; un orphelin témoin hors phrase. Après le lancement : les images de la phrase restent, le témoin part. Rougit si la publication est retirée ou faite après le ménage.
4. `BoardViewModelTest` : `the photo of a word in the sentence outlives its cell` : l'enfant touche (hors édition) deux cases à photo A et C ; l'adulte remplace la photo de A : A n'est pas effacée ; la phrase vidée, la suppression de la case C efface C. Rougit si la publication ne se fait qu'une fois ou ne suit pas `message`.
5. `BoardProfilesTest` : supprimer l'utilisateur ouvert rend sa photo même publiée par la phrase. Rougit si `deleteProfile` filtre aussi l'utilisateur ouvert.
