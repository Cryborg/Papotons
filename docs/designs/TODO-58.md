# TODO-58 : une image restaurée apparaît dans la case qui l'attendait

## Contrat et fichiers touchés

Une case affichée vise un picto téléchargé ou une photo dont le fichier manque (ou est illisible) : `ensureLoaded` n'a rien publié, `image(...)` rend `null`. L'adulte restaure un `.obz` qui contient ce fichier. Aujourd'hui la case reste vide jusqu'à un changement d'écran : son `LaunchedEffect(id, image == null)` (`CellFace.kt:219`, `:241`) ne se relance pas, ses clés n'ont pas bougé. Après le correctif, l'image apparaît dès la fin de l'écriture.

- `data/pictogram/PictogramImages.kt` : `awaitedIds`, ensemble concurrent des ids qu'une case a demandés et qui n'ont pas encore d'image. `ensureLoaded` l'y ajoute avant de lire le fichier (après les sorties « embarqué » et « déjà décodé ») et l'en retire après publication : l'ensemble ne garde que les échecs (absent, illisible, mémoire manquante), les lectures en cours et celles qu'une case a abandonnées (au pire un décodage de plus si une restauration réécrit l'image). `write` publie l'image déjà décodée quand l'écriture réussit et que l'id y était (`restore` comme `store`), et l'en retire. Les autres pictos restaurés restent non décodés (contrat de `restore` inchangé : des centaines par restauration, cache borné à 96).
- `data/photo/CellPhotos.kt` : le même `awaited` (noms), même règle dans `ensureLoaded`. Le temporaire de restauration prend un nom qu'`ensureLoaded` ne lit jamais (`.restoring-<nom>` dans `photos-pending`, vidé au démarrage) : sous `photos-pending/<nom>`, une case qui redemandait la photo pendant l'écriture la publiait, puis `restore` la retirait sans la redécoder. `restore`, une fois l'écriture réussie et hors du `try` (un décodage d'affichage ne change jamais son résultat), appelle `ensureLoaded(name)` si le nom était attendu. Une photo déjà décodée (ancienne version dans `images`) n'en a pas besoin : `images - name` fait passer `image == null` à vrai, ce qui relance l'effet de la case. Et `ensureLoaded` ne marque plus illisible un fichier remplacé pendant son décodage (date de modification relue après le décodage, au lieu de `file.isFile`) : une restauration qui renomme la bonne photo par-dessus l'ancienne pendant ce décodage la faisait passer pour illisible jusqu'au redémarrage.
- Tests instrumentés : `PictogramImagesTest`, `CellPhotosTest`.
- `docs/TODO.md` (entrée retirée), `docs/en-cours.json` (ce plan dans `termines`).

Invariants : 4 (rien de ce qui est écrit ne change ; on publie en mémoire seulement), 2 (aucun réseau). Ordre de la restauration inchangé (images avant la base, `BoardBackup.restoreImages`).

## Envisagé et écarté

- Publier tous les pictos restaurés (`publish = true`) : des centaines de décodages, le cache borné chasserait les images affichées (TODO-20).
- Décoder toutes les photos restaurées : même raison.
- `key(...)` sur les cases, ou une génération de restauration lue par `CellFace` : touche l'UI et relance toutes les cases pour un cas rare.
- Réutiliser `unreadable` et `missingReported` dans `CellPhotos` (proposé par l'entrée) : un manque de mémoire n'alimente ni l'un ni l'autre, alors que `isDisplayable` faux fait réécrire la photo ; et la règle différerait de celle des pictos.
- Ajouter l'id à l'ensemble seulement sur l'échec : une rotation pendant la restauration (activité recréée, restauration continuée dans le ViewModel, `NonCancellable`) recompose les cases, qui redemandent leurs images pendant les écritures ; la fenêtre entre le test du fichier et l'ajout devient atteignable. L'ajout avant la lecture la ferme pour le même prix.
- Livrer TODO-28 (picto illisible redécodé à chaque affichage) avec : autre sujet, autre commit. Son futur ensemble `unreadable` dit autre chose qu'`awaitedIds` (illisible pour de bon, contre « demandé sans image ») ; les deux cohabitent comme dans `CellPhotos`.
- Plus de 96 ids attendus puis restaurés d'un coup (un `.obz` importé sans images, puis la sauvegarde complète) : les publications se chassent dans le cache borné le temps de la restauration, sans décodage de plus (l'image est déjà décodée dans `write`), puis tout se recompose après `replaceAll`. Même famille que TODO-20, laissé.
- Test JVM demandé par l'entrée : possible seulement en moquant `BitmapFactory` (décodage en deux passes, `inJustDecodeBounds`), car `isReturnDefaultValues` en fait un bouchon et `decode` rend toujours `null` (même constat que TODO-28). Écarté : il collerait à l'implémentation, aucun précédent de `mockkStatic` dans le projet. Les tests vont dans les tests instrumentés existants, qui décodent pour de vrai.

## Observabilité

Rien de nouveau à signaler : l'absence reste journalisée par `ensureLoaded` (une fois pour une photo), l'échec d'écriture par `write` et `restore`. Une publication de plus n'échoue pas (un décodage raté dans `ensureLoaded` après `restore` se journalise comme avant et remet la photo dans `unreadable` ou `missingReported`).

## Retries et limites

Sans objet (aucun réseau).

## Plan de test

Instrumentés, à lancer dans la passe finale (aucun émulateur dans cette session) : `PictogramImagesTest` et `CellPhotosTest` entiers. Ici, compilation par `compileDebugAndroidTestKotlin` ; le rouge sans correctif est raisonné mutation par mutation ci-dessous, et à observer dans la passe finale en lançant d'abord les nouveaux tests sur `main`. Chaque test picto commence par `loadBundled()` (sinon `ensureLoaded` et `write` attendent `bundledIds` sans fin).

1. `PictogramImagesTest.aMissingPictogramACellAskedForIsShownOnceRestored` : `ensureLoaded(id)` sans fichier, `image(id)` nul ; `restore(id, png)` ; `image(id)` non nul. Rougit si `write` ne publie plus sur un id attendu (sur `main` : rouge).
2. `PictogramImagesTest.anUnreadablePictogramACellAskedForIsShownOnceRestored` : fichier illisible écrit à la main, même suite. Rougit si l'id n'est retenu que sur l'absence.
3. `PictogramImagesTest.aRestoredPictogramNoCellAskedForStaysUndecoded` : `restore` sans demande, `image(id)` nul (le contrat « pas gardé décodé » tient). Rougit si on publie tout (`publish = true`).
4. `CellPhotosTest.aMissingPhotoACellAskedForIsShownOnceRestored` : `ensureLoaded(name)` sans fichier, `image(name)` nul ; `restore(name)` d'une image lisible ; `image(name)` non nul. Rougit sans l'appel à `ensureLoaded` dans `restore` (sur `main` : rouge).
5. `CellPhotosTest.anUnreadablePhotoACellAskedForIsShownOnceRestored` : texte écrit en `photos/<name>`, même suite. Rougit si `restore` ne retire plus le nom d'`unreadable`, ou si le nom n'est attendu que sur l'absence.
6. `CellPhotosTest.aRestoredPhotoNoCellAskedForStaysUndecoded` : `restore` sans demande, `image(name)` nul.

La garde de date contre la course (photo remplacée pendant son décodage) n'a pas de test : il faudrait intercaler un renommage au milieu d'un décodage.

## Vérifié contre le code

Revue du plan par `socle:plan-reviewer` (une passe : course atteignable par rotation, cas illisible non testé, manque de mémoire côté photos, appel hors du `try`, couplage TODO-28), constats repris ci-dessus. Revue du code (`socle:review-and-fix`, complet) : temporaire de restauration renommé, image périmée retirée avant le renommage (sinon une case qui décodait la nouvelle photo pendant le fsync du dossier la voyait retirée sans nouveau décodage), commentaires touchés passés en anglais.


- `PictogramImages.write` (l.152-175) : `image` déjà décodée avant l'écriture, `publishDownloaded` prend le `mutex` ; `write` n'est jamais appelé sous ce verrou.
- `CellPhotos.ensureLoaded` prend `mutex` à la fin : l'appeler dans `restore` après le `withLock` (non réentrant) évite l'interblocage. Il n'attrape que ce qu'il produit (OOM, `RuntimeException` dans `decodeForDisplay`), donc rien ne remonte au `catch` de `restore` qui effacerait le fichier écrit.
- Appelants de `restore` : seulement `BoardBackup.restoreImages` (l.524 et 541).
