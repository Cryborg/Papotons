# TODO-56 : nom de fichier d'un picto, une seule source

## Contrat et fichiers touchés

Aucun changement visible : le nommage `<id>.png` d'un picto et sa lecture inverse vivent à un seul endroit, partagé par l'affichage, l'export (pictos non visés après une perte) et le ménage du lancement.

- `data/pictogram/PictogramImages.kt` : `pictogramFileName(id)` et `pictogramIdOf(fileName)` de premier niveau (l'inverse strict : l'expression du ménage, chiffres puis `.png`, et l'aller-retour exact, qui refuse aussi les zéros de tête) ; `PICTOGRAM_FILE_EXTENSION` devient privée. Les assets embarqués suivent le même nommage.
- `backup/BoardBackup.kt` : `pictogramIds.map(::pictogramFileName)`.
- `data/board/BoardRepository.kt` : le ménage lit `pictogramIdOf`.
- Test JVM `data/pictogram/PictogramFileNameTest.kt`.

Invariant 4 : le ménage n'efface toujours que les noms qu'écrit l'appli (même expression stricte).

## Envisagé et écarté

- Garder l'inverse permissif (`removeSuffix` puis `toLongOrNull`) de `PictogramImages` : il lirait `123` sans extension comme un picto et le ménage l'effacerait. L'inverse strict sert aussi la liste des assets, qui ne contient que des `<id>.png`.

## Observabilité

Sans changement : un fichier inattendu parmi les assets reste journalisé.

## Retries et limites

Sans objet.

## Plan de test

`PictogramFileNameTest` : aller-retour `pictogramIdOf(pictogramFileName(42)) == 42` (fige l'accord des trois sites, qui passent tous par ces deux fonctions) ; refus de `42`, `0042.png`, `42.png.tmp`, `-5.png`, `.pending-x`, `abc.png`. Rougit si l'inverse redevient permissif ou si les deux divergent.
