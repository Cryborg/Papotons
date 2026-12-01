# TODO-65 : thème clair, sombre ou comme la tablette, par utilisateur

Retour de test relayé par Franck (2026-11-30). Choix tranchés par Franck le 2026-11-30 :
- en sombre, les cases (et tout ce qui porte un picto) gardent leurs fonds clairs : les pictos ARASAAC ont des traits noirs sur fond transparent, ils disparaîtraient sur un fond foncé ;
- le réglage est une ligne « Thème » des Réglages (section des grilles de l'utilisateur ouvert, sous « Voix »), qui ouvre une page à trois choix ;
- défaut : « Clair » pour tout utilisateur, existant ou créé (rien ne change à la mise à jour) ;
- au lancement, avant la lecture de l'utilisateur ouvert : le dernier thème retenu, relu avant la première image.

Réponses de Franck à la revue du plan (2026-11-30) : la grille entière reste claire en édition (emplacements libres et anneau de dépôt compris) ; « Comme la tablette » n'est proposé qu'à partir d'Android 10 ; le clavier reste clair comme les cases ; le thème reste stocké dans Room (pas en préférence de l'appareil).

Livré après la vitesse de parole (`VITESSE-PAROLE.md`, schéma 8), dont il reprend la forme.

## Contrat et fichiers touchés

**Comportement.**
- Réglages > section « Grilles de Léo » : ligne « Thème » (résumé « Clair », « Sombre » ou « Comme la tablette »), sous « Voix ». Elle ouvre la page « Thème (Léo) » : une carte de lignes radio, « Clair », « Sombre », « Comme la tablette » (résumé : « Clair ou sombre, selon le réglage d'Android »). Avant Android 10 (API 29), Android n'a pas de thème sombre à suivre : seuls « Clair » et « Sombre » sont proposés (un « Comme la tablette » venu d'une restauration reste appliqué, résumé et listé, coché, pour qu'on voie le choix enregistré). Choisir applique tout de suite à toute l'appli (les Réglages ouverts compris).
- Le thème suit l'utilisateur ouvert : changer d'utilisateur change le thème.
- Sombre : page, barres, onglets, Réglages, modales, éditeur en sombre. Restent clairs, avec leurs couleurs d'aujourd'hui : toute la grille (cases, fonds de catégorie, dossier, mot sans catégorie, contour, libellé ; en édition, les emplacements libres « + », la case soulevée et l'anneau de dépôt), les formes d'un verbe (pas les en-têtes, posés sur la page), la carte de la phrase dans la barre de message (pas ⌫ ni ✕), les touches du clavier (pas le mot en cours, posé sur la page), l'aperçu de l'image dans l'éditeur (sur un fond clair peint exprès), les vignettes de la recherche de pictos. L'impression reste claire (papier) ; la bulle de retour d'une appli aussi (dessinée par-dessus une autre appli, hors thème).
- Barres du système : icônes de la barre d'état claires en sombre, foncées en clair (selon le thème de l'appli, pas celui d'Android) ; idem pour la barre de navigation quand elle réapparaît. Vaut pour l'activité et pour chaque Dialog plein écran (Réglages, éditeur de case, recherche de pictos, choix d'une appli) : leur fenêtre est à part et ne suit pas l'activité ; les Réglages forçaient jusqu'ici des icônes sombres.
- Lancement : le splash d'Android reste affiché jusqu'à la lecture du dernier thème retenu (préférences de l'appareil, quelques millisecondes ; au plus `LAST_THEME_READ_TIMEOUT_MS`, puis « Clair », et le thème de l'utilisateur ouvert sera retenu quel qu'il soit). Ensuite le thème de l'utilisateur ouvert, dès qu'il est lu, remplace le retenu et devient le retenu. Au lancement à froid, le carton du studio cache déjà le passage : le thème retenu sert surtout au retour après la mort du processus (pas de carton) et à une ouverture de base lente (migration, récupération).

**Domaine.** `enum class ThemeChoice(val storedValue: String) { LIGHT("light"), DARK("dark"), SYSTEM("system") }`, `fromStored(String?)` (inconnu ou `null` : `LIGHT`), `isDark(isSystemDark: Boolean)`. `Profile.theme`. Valeur stockée en texte stable (lisible dans un `.obz`, indépendante du nom de l'enum), comme la vitesse stocke un pourcentage.

**Stockage.**
- Room : `profiles.theme TEXT NOT NULL DEFAULT 'light'`, **version 9, `AutoMigration(8, 9)`** : un `ALTER TABLE ADD COLUMN`, aucune table recréée, aucune ligne touchée (invariants 3 et 4). Schéma `9.json` exporté.
- `BoardDao.setTheme`, `BoardRepository.setTheme` (écriture de grilles : part dans la sauvegarde), `observeProfiles` mappe la colonne.
- `.obz` : `ext_papotons_theme` sur chaque utilisateur, écrit seulement hors `LIGHT`, relu par `fromStored` (absent, inconnu : clair), jamais refusé sur sa valeur.
- Copie corrompue : `RECOVERABLE_SCHEMAS` passe à `1..9` (`LATEST_SCHEMA` monte à 9), colonne relue par `fromStored` ; un id relu deux fois remet aussi le thème à clair, comme la voix et la vitesse.
- Dernier thème retenu : clé DataStore `last_theme` (texte stable), dans `data/profile/LastThemeStore.kt` (même forme que `KeyboardLayoutStore` : lecture qui ne lève jamais, écriture qui journalise un échec). Une préférence de l'appareil, pas une donnée de l'utilisateur : hors `.obz`, sauvegardée par Android avec les autres préférences.

**Thème.** `ui/theme/Theme.kt` :
- `PapotonsColorScheme` renommé `PapotonsLightColorScheme` (l'impression et la bulle de retour le lisent nommément : elles restent claires) ; `PapotonsDarkColorScheme` complet (mêmes jetons que le clair : fond, surfaces, conteneurs, contours, primaire, erreurs).
- `PapotonsTheme(isDark: Boolean, content)`.
- `LightCellColors(content)` : remet le schéma clair pour ce qui porte un picto (un `MaterialTheme(colorScheme = PapotonsLightColorScheme)` imbriqué : typographie et formes héritées par défaut). **Règle** : l'enveloppe ne sert que si un descendant lit le schéma (fond, libellé ou contour : une forme de verbe a un fond pastel fixe, mais son libellé et son contour viennent du schéma) ; un picto posé à même un fond du thème reste sur ce fond. Vérifié site par site, une seule enveloppe par site : la `Box` entière de `CommunicationGrid` (cases, `AddSlot`, case soulevée, anneau de dépôt) ; la `Surface` de `FormButton` dans `VerbFormsGrid` ; la `Surface` de la phrase dans `MessageBar` (pas la `Row` : le bouton « ? » de TODO-67 y entrera) ; les rangées de touches de `KeyboardPage` (une enveloppe sous le mot en cours, pas une par touche) ; l'aperçu de `PictureSection`, posé sur une `Surface(surfaceVariant)` de `PICTURE_PREVIEW_SIZE` (comme une vignette) ; la grille des vignettes de `PictogramSearchDialog` (une enveloppe, pas une par vignette).
- `LocalIsDarkTheme` (posé par `PapotonsTheme`) : lu par les Dialogs plein écran pour leurs barres.
- `wordCategoryBackground` inchangé (une seule source des fonds, lue aussi par `tools/arasaac`).

**Palette sombre** (aucune couleur nommée `*Background` : `tools/arasaac/fetch_pictograms.py` lit `private val (\w+)Background = Color(…)` dans `Theme.kt`) (contrastes calculés, WCAG) : fond et surface `#15181C`, texte `#E8EAED` (14,8:1), `surfaceVariant` `#2B3038` / `onSurfaceVariant` `#C3C8D0` (7,9:1), `outline` et `outlineVariant` `#8B95A2` (5,9:1 sur le fond, 4,1:1 sur le conteneur le plus haut), primaire `#A8C8F0` / `onPrimary` `#0B2E57`, `primaryContainer` `#1F4673` / `#DCE8F7`, `secondaryContainer` `#5C4700` / `#FFE7A8`, `tertiaryContainer` `#463A72` / `#E6DFF6`, erreur `#FFB4AB`, `errorContainer` `#8C1D18` / `#FFDAD6`, conteneurs de surface `#101215`, `#1A1D22`, `#1E2227`, `#262A30`, `#30353C`. Le contour clair des cases (`#5F6875`) garde 3,2:1 sur le fond sombre.

**Câblage.**
- `ui/theme/ThemeViewModel.kt` (Hilt) : `isDark` n'est pas son affaire (dépend du système, lu en Compose) ; il rend `theme: StateFlow<ThemeChoice?>` : `null` tant que rien n'est lu, puis le retenu, puis celui de l'utilisateur ouvert (`observeProfiles` × `openProfileId`), qu'il écrit dans `LastThemeStore` quand il diffère.
- `ThemeViewModel` : `stateIn(viewModelScope, SharingStarted.Eagerly, null)`, lisible par `.value` sans collecteur (le splash le lit hors Compose) ; le délai ne borne que la lecture du thème retenu (`LastThemeStore.read`) ; un utilisateur ouvert absent de la liste (changement, suppression) garde le thème affiché ; une base illisible journalise et garde le thème affiché (l'écran de la grille dit l'erreur).
- `MainActivity` : `installSplashScreen()` avant `super.onCreate`, le ViewModel touché seulement après, puis `setKeepOnScreenCondition { theme.value == null }` ; `setContent { val isDark = (choice ?: LIGHT).isDark(isSystemInDarkTheme()); SideEffect { applySystemBarAppearance(window, view, isDark) }; PapotonsTheme(isDark) { … } }`.
- `ui/SystemBars.kt` : `applySystemBarAppearance(window, view, isDark)` (icônes selon le thème) et `DialogSystemBars(hidesNavigationBar)` pour chaque Dialog plein écran (barres de sa fenêtre transparentes avant Android 15, comme les Réglages le faisaient), rejoué quand le thème change. La fenêtre de l'activité garde les barres de `enableEdgeToEdge`. Les Réglages perdent leur copie de ce code.
- Réglages : `SettingsPage.Theme`, `ui/settings/ThemePage.kt` (`RadioChoiceRow`, `offeredThemes(sdkInt)`), `ProfilesViewModel.onThemeChosen` (rechoisir ne fait rien), `ProfileActions.onThemeChosen`, `ProfileFailure.ThemeNotSaved` (et dans `OPTION_FAILURES` de `ProfilesPage`, que le compilateur ne vérifie pas), `SettingsDialog` (ligne, titre de page, résumé, câblage), `res/values/strings_theme.xml`, `res/drawable/ic_contrast.xml` (Material Icons, Apache 2.0, comme les autres).

**Fichiers.** `domain/ThemeChoice.kt`, `domain/Profile.kt`, `data/profile/ProfileEntity.kt`, `data/profile/LastThemeStore.kt`, `data/PapotonsDatabase.kt`, `app/schemas/.../9.json`, `data/board/BoardDao.kt`, `data/board/BoardRepository.kt`, `data/backup/BackupArchive.kt`, `data/backup/CorruptedCopyRecovery.kt` (et le lecteur si les colonnes y sont listées), `ui/theme/Theme.kt`, `ui/theme/ThemeViewModel.kt`, `MainActivity.kt`, `print/BoardPageDrawing.kt`, `apps/ReturnBubble.kt` (renommage), `ui/board/CommunicationGrid.kt`, `ui/board/VerbFormsGrid.kt`, `ui/board/MessageBar.kt`, `ui/board/KeyboardPage.kt`, `ui/SystemBars.kt`, `ui/edit/PictureSection.kt`, `ui/edit/PictogramSearchDialog.kt`, `ui/edit/CellEditorDialog.kt` et `ui/edit/AppSection.kt` (barres), `ui/settings/SettingsPage.kt`, `ui/settings/ThemePage.kt`, `ui/settings/ProfilesViewModel.kt`, `ui/settings/ProfilesPage.kt` (message d'échec), `ui/settings/SettingsDialog.kt`, `ui/board/BoardScreen.kt` (câblage des actions), ressources, tests.

**Invariants.** 1 : rien de réseau. 2 : rien de la parole. 3 : aucune case ne bouge, leurs couleurs restent. 4 : migration additive, le thème part dans l'export et revient.

## Envisagé et écarté

- Cases foncées (teinte gardée, assombrie, picto sur carré blanc) : écarté par Franck, l'aspect de la grille changerait et les pictos auraient un cadre.
- Thème global de l'appareil (DataStore seul) : la demande est par utilisateur ; la préférence de l'appareil ne sert qu'à l'ouverture.
- Attendre la base (l'utilisateur lu dans Room) sous le splash, sans préférence : une migration ou une récupération de copie corrompue tiendrait le splash longtemps.
- Thème en préférence de l'appareil (clé DataStore `theme_<id>`, comme la disposition du clavier : ni migration, ni `.obz`, ni récupération) : écarté par Franck ; en base, le thème suit l'utilisateur dans une restauration et un changement de tablette par `.obz`.
- Envelopper seulement les cases (pas la grille) : les emplacements libres et l'anneau de dépôt (`primary`) seraient illisibles en sombre sur les deux cibles.
- Proposer « Comme la tablette » sous Android 10 : Android n'y a pas de thème sombre, le choix serait toujours clair.
- `dynamicColor` (Material You) : les couleurs de l'appli doivent rester les mêmes d'une tablette à l'autre (repères visuels de l'enfant).
- Thème dans la page Voix : écarté par Franck.
- Changer `windowBackground` (noir) selon le thème : il ne se voit qu'entre le splash et la première image, et le noir prolonge le splash.

## Observabilité

- Lecture du thème retenu en échec (`IOException`) ou trop lente : « Clair », `Log.w` (durée ou exception) ; le thème de l'utilisateur prend le relais dès sa lecture.
- Écriture du thème retenu en échec : `Log.e`, rien d'autre (au pire, un éclair de l'ancien thème au prochain lancement sans carton).
- Écriture refusée en base : `ThemeNotSaved` sous la carte de la page Thème.
- Valeur inconnue (restauration, récupération, préférence) : clair, sans refus.

## Plan de test

- `ThemeChoiceTest` : `fromStored` (connu, inconnu, `null`), `isDark` (les trois choix × système clair ou sombre). Rougit si une valeur stockée change.
- `ThemeColorsTest` : en plus du clair, pour le sombre : texte sur fond et sur chaque conteneur de surface ≥ 4,5:1, `onSurfaceVariant` sur `surfaceVariant` et sur les conteneurs ≥ 4,5:1, chaque `onXContainer` sur son conteneur ≥ 4,5:1, primaire et erreur sur le fond ≥ 4,5:1, `outline` et `outlineVariant` sur le fond et les conteneurs ≥ 3:1 ; contour clair des cases sur le fond sombre ≥ 3:1. Rougit si une couleur sombre baisse.
- `ThemeViewModelTest` : `null` avant toute lecture ; le retenu d'abord ; celui de l'utilisateur ensuite, écrit dans le store ; changement d'utilisateur ; lecture en échec ou trop lente : clair.
- `LastThemeStoreTest` (si la forme de `KeyboardLayoutStore` a un test analogue) : aller-retour, valeur inconnue.
- `BackupArchiveTest` : aller-retour de `DARK` et `SYSTEM` ; `LIGHT` n'écrit pas la clé ; valeur inconnue relue claire.
- `CorruptedCopyRecoveryTest` : colonne relue ; absente ou brouillée : clair.
- `BoardProfilesTest` : `setTheme` écrit, `observeProfiles` relit ; utilisateur inconnu.
- `ProfilesViewModelTest` : rechoisir n'écrit rien ; échec : `ThemeNotSaved`.
- `ThemePageTest` : « Comme la tablette » proposé à partir d'Android 10 seulement.
- `MigrationTest` (instrumenté) : 8 → 9, utilisateurs gardés (voix, vitesse, sortie), thème clair.
- `SettingsDialogTest` (instrumenté) : ligne et page Thème, le choix, le résumé.
- `DarkThemeCellsTest` (instrumenté, `captureToImage`) : sous `PapotonsTheme(isDark = true)`, la page est sombre ; une case sans catégorie, un emplacement libre, la phrase et une touche restent claires. Rougit si une enveloppe est retirée (ces fonds viennent du schéma).

## Revue du plan

Relecture contre le code (niveau complet : migration Room), par `socle:plan-reviewer` : « à réviser ». Intégré ci-dessus : B1 (l'aperçu de l'éditeur n'avait pas de fond peint), B2 (barres des Dialogs plein écran), I2 (la `Surface` de la phrase seule), I3 (grille entière, tranché par Franck), I4 (test de pixels), I5 (contrastes sur `surfaceVariant`), I6 (`ThemeViewModel`), I7 (rôle du thème retenu, Room gardé), I8 (API 29, tranché par Franck), M2 (`OPTION_FAILURES`), M4 (nom des couleurs), M5 (clavier, tranché par Franck). I1 : le schéma 9 est pris ici, TODO-68 prend le 10.
