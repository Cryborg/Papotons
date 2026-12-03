# TODO-52 : les dimensions d'une taille de grille, une seule source

## Contrat et fichiers touchés

Le titre et la description d'une taille (« Grandes cases (3 × 4) », « 12 cases : … ») sont formés à partir de `BoardSize` au lieu d'être écrits en dur : ce qui est affiché suit toujours ce que `GridPreview` dessine. Texte affiché inchangé.

- `res/values/strings_settings.xml` : `board_size_title` « %1$s (%2$d × %3$d) », `board_size_description` « %1$d cases : %2$s », les noms et les usages sans chiffres.
- `ui/settings/BoardSizeChoice.kt` : `BoardSize.title()` et `description()` deviennent des `@Composable` qui rendent le texte.
- `ui/settings/ScreensPage.kt` : appelle `title()`.
- `data/board/CoreVocabularyTest.kt` : le test qui relisait les chiffres dans le XML disparaît (le test des dimensions de `BoardSize` contre les grilles générées reste).
- `SettingsDialogTest` (instrumenté) : le nom de la taille cherché par sous-chaîne.

## Envisagé et écarté

- Trois chaînes `… (%1$d × %2$d)` : le format « × » répété trois fois.

## Observabilité, retries

Sans objet.

## Plan de test

Le test de `CoreVocabularyTest` sur `BoardSize` contre les grilles générées couvre les chiffres ; lint `StringFormatMatches` couvre les arguments. Le texte affiché se vérifie dans `SettingsDialogTest` (instrumenté).
