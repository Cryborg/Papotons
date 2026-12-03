# TODO-28 : un picto téléchargé illisible n'est décodé qu'une fois

## Contrat et fichiers touchés

Un picto téléchargé dont le fichier ne se décode pas est retenu comme illisible : une case qui l'affiche ne le relit plus à chaque composition. Un nouveau téléchargement ou une restauration qui l'écrit le rend de nouveau lisible.

- `data/pictogram/PictogramImages.kt` : ensemble `unreadableIds` comme `CellPhotos` ; sortie en tête d'`ensureLoaded` ; marque quand `decodeFile` rend `null` sur un fichier inchangé pendant le décodage et jamais sur un manque de mémoire ; retrait dans `write` après un renommage réussi.
- `data/BoundedImageCache.kt` : `markUnreadableUnlessReplaced`, la règle de la marque commune aux pictos et aux photos (date relue avant ET après la marque : une écriture qui renomme le bon fichier entre le test et la marque l'emporte ; la revue a trouvé cette course dans la copie de `CellPhotos`).
- `data/photo/CellPhotos.kt` : passe par la même règle. Test JVM `BoundedImageCacheTest`.

## Envisagé et écarté

- Test JVM : `BitmapFactory` est un bouchon sur la JVM, aucun Robolectric dans le projet (déjà constaté par TODO-58). Test instrumenté dans `PictogramImagesTest`.
- Retenir aussi les manquants : une case les redemande sans décoder (seul un `isFile`), coût négligeable.

## Observabilité

Un `Log.w` à la marque, une seule fois par id (au lieu d'un échec silencieux répété).

## Retries et limites

Sans objet.

## Plan de test

`PictogramImagesTest` (instrumenté) : un picto illisible demandé deux fois n'est lu qu'une fois (fichier remplacé par une image valide sans passer par `write` après le premier appel : `image(id)` reste nul) ; puis `restore` d'une image valide : `image(id)` non nul après une nouvelle demande. Rougit sans la sortie en tête (le second appel décode le fichier remplacé) et sans le retrait dans `write`.
