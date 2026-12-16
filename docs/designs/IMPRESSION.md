# IMPRESSION : imprimer la grille affichée (TLA papier)

Demande de Franck (pas d'entrée au backlog). Un TLA (tableau de langage assisté) est la version papier d'une grille : la famille l'emporte là où la tablette ne va pas (bain, piscine, voiture, panne).

## Contrat et fichiers touchés

Révisé par TODO-66 : « Imprimer » est une ligne de la section « Cette grille » des Réglages, en mode accompagnant, à côté de « Partager » ; plus de bouton dans la barre.

En édition (donc derrière le contrôle des adultes), un bouton « Imprimer » de la barre des adultes, devant le prénom, ouvre le dialogue d'impression d'Android pour la grille affichée (écran ou dossier). L'adulte choisit une imprimante ou « Enregistrer en PDF ». Une page :

- en titre, le nom de la grille ;
- la grille entière à ses vraies positions, emplacements libres compris (contour fin, sans fond), chaque case avec sa couleur (même règle qu'à l'écran), son contour (épais pour un dossier), son image (picto embarqué, téléchargé ou photo) et son libellé sur une ligne, rapetissé pour tenir ;
- en pied, le crédit ARASAAC (`about_arasaac_credit`).

A4 proposé, en paysage quand la grille a plus de colonnes que de lignes (la forme de la tablette, donc toutes les grilles du vocabulaire de base), en portrait sinon ; si l'adulte change de papier ou d'orientation dans le dialogue, la page se recalcule sur le nouveau format.

Fichiers :

- `print/PrintedPage.kt` (nouveau) : géométrie pure de la page (zones du titre, de la grille, du pied ; parts d'une case ; image ajustée sans déformation ; choix de l'orientation). Points PDF (1/72 po), types `androidx.compose.ui.geometry`, réutilise `GridGeometry`.
- `print/BoardPageDrawing.kt` (nouveau) : dessine la page sur le `Canvas` d'une page PDF, d'après `PrintedPage`.
- `print/BoardPrintAdapter.kt` (nouveau) : le `PrintDocumentAdapter`. Une page ; dans `onWrite`, décode les images, dessine et écrit la page hors du fil principal, et répond une fois à chaque écriture (terminée, échouée ou annulée).
- `print/BoardPrinter.kt` (nouveau) : singleton Hilt. `print(activity, board)` lance `PrintManager.print` sur A4 orienté ; décode les images à 300 dpi pour la taille de leur case imprimée, `printSampleSize` (`PictogramImages.open`, `files/photos/` comme `BoardBackup`).
- `ui/board/CommunicationGrid.kt` : la couleur d'une case sort de `CellCard` dans `cellBackground(cell, colorScheme)`, lue par l'écran et par la page.
- `ui/board/CellFace.kt` : `PICTOGRAM_WEIGHT` et `LABEL_WEIGHT` deviennent `internal` (mêmes parts sur papier).
- `ui/board/BoardAdultBar.kt` : paramètre `onPrintClick`, nul hors édition ; une `IconButton` (icône d'imprimante, description « Imprimer cette grille ») devant le prénom.
- `ui/board/BoardScreen.kt` : `BoardActions.onPrint`, branché par `BoardRoute` ; `BoardAdultBar(onPrintClick = …)` seulement en édition et quand la grille est chargée ; le dialogue d'impression ouvert ne termine pas l'édition (voir Observabilité).
- `ui/board/BoardViewModel.kt` : l'attente du dialogue d'impression, sur le modèle de la photo (voir Observabilité).
- `MainActivity.kt` : injecte `BoardPrinter`, passe `onPrintBoard` à `BoardRoute`.
- `res/drawable/ic_print.xml` (Material Icons, Apache 2.0, comme les autres), `res/values/strings_print.xml` (description du bouton, nom du travail d'impression, échec).
- `test/.../print/PrintedPageTest.kt` (nouveau), `androidTest/.../BoardScreenLayoutTest.kt` (le bouton n'existe qu'en édition et imprime la grille affichée).

Invariants :

- 1 : aucun réseau ni dépendance. `PrintManager` est un service du système ; l'appli ne fait qu'écrire un PDF dans le descripteur qu'il lui donne. Ce que le service d'impression choisi par l'adulte en fait (imprimante réseau) est hors de l'appli, comme le partage d'un `.obz`.
- 3 : lecture seule. Les positions viennent de `DisplayedBoard.grid`, déjà rangé par `layoutGrid` (position stockée, jamais le rang).
- 5 : le crédit figure sur chaque page imprimée. `about_arasaac_credit` plutôt que les constantes de l'export : c'est le crédit affiché de l'appli, déjà vérifié contre ces constantes par `CreditStringsTest`, et il porte l'adresse de la licence, que CC BY-NC-SA demande sur une copie distribuée (le code, lui, ne doit contenir aucune URL).

## Envisagé et écarté

- `PrintHelper` : n'imprime qu'un bitmap ; il faudrait d'abord dessiner la page en bitmap (mémoire, texte pixelisé). `PrintDocumentAdapter` + `PrintedPdfDocument` donne du texte vectoriel net.
- Orientation qui maximise la taille des images : calculée, elle mettait en portrait presque toutes les grilles (la part du libellé mange la hauteur des cases en paysage), qui n'auraient plus la forme de la tablette.
- Bouton dans le bandeau d'édition : sur téléphone, dans un dossier, il étouffait le titre « Modification » (coupé sur deux lignes, vu sur l'émulateur), et le bandeau reçoit déjà « Modifier ce dossier ». Le bouton va dans la barre des adultes, où il n'apparaît qu'en édition, donc toujours derrière le contrôle.
- Bouton à côté du bouton Bureau : il élargit le côté droit, donc les deux côtés que le centrage réserve, et il écrasait les onglets d'écrans sur téléphone (8 dp sur 360 dp). Devant le prénom, il ne prend que la place du prénom, qui se coupe déjà.
- `CellPhotos.open` : l'export lit déjà les photos par leur chemin (`BoardBackup`) ; on l'imite plutôt que d'ouvrir un second accès.
- Marque de dossier (icône dans le coin) : le contour épais suffit (demande) ; reporté si le test fermé le demande.
- Libellé sur deux lignes (`StaticLayout`) : une ligne rapetissée suffit pour une V1 ; reporté.
- Plusieurs pages, choix de la taille, impression de tous les écrans d'un coup : reporté.
- Interface `BoardPrinter` pour les tests : rien à simuler, le dessin testable est la géométrie pure.
- Images tirées des caches d'affichage (`image()`) : décodées à moitié (150 px pour un picto embarqué), floues sur papier. On relit les fichiers, réduits à 300 dpi pour la taille de la case imprimée (`printSampleSize`, `PictogramImages.open`, `files/photos/` comme `BoardBackup`).
- Décodage borné en deux passes : tout picto sur l'appareil a été validé à 1024 px au plus à l'écriture, les photos font 480 px. Une `OutOfMemoryError` laisse la case sans image.

## Observabilité

- Pas de `PrintManager` (appareil sans service d'impression) : `Log.w`, rien ne s'ouvre. Rare (tout Android depuis 4.4 l'a).
- Une image absente ou illisible (I/O, décodage, mémoire) : `Log.w` (id du picto, jamais le nom d'une photo, comme `CellPhotos`, et la classe de l'exception seulement), la case s'imprime sans image.
- Dessin ou écriture du PDF en échec (toute exception ou erreur) : `Log.e`, `onWriteFailed` avec « Réessayez. » ; le dialogue d'Android affiche l'échec à l'adulte.
- Annulation par l'adulte, même avant que la coroutine démarre : `onWriteCancelled`. Une écriture qui échoue après l'annulation (descripteur fermé) compte comme annulée, pas comme un échec.

- Dialogue d'impression ouvert : même règle que pour la photo et le sélecteur de document (`BoardViewModel.onPrintOpened`, `isAwaitingPrint`, `onResumed`). Posée seulement si le dialogue s'est ouvert ; pendant `PHOTO_REQUEST_TIMEOUT_MS`, un ON_STOP ne termine pas l'édition ; au retour (ON_RESUME, pas ON_START : en mode sombre, le dialogue est translucide et n'arrête pas l'appli), l'édition se termine si l'absence a dépassé ce délai (`Log.i`).

## Limites acceptées

- Une grille très grande (bien au-delà des 7 × 8 du vocabulaire de base) donne des cases minuscules sur une page : pas de découpage en plusieurs pages en V1.
- Sur un papier bien plus petit que l'A4 choisi dans le dialogue, le crédit replié peut monter sur la dernière rangée.
- Appareil sans service d'impression : un journal, aucun message à l'adulte.
- Utilisateur protégé (appli épinglée) : non vérifié que le dialogue d'impression s'ouvre en mode épinglé.
- Double appui sur Imprimer : aucune garde ; chaque appel a son propre adaptateur, sans état partagé.

## Retries et limites

Sans objet : aucun réseau. Un nouvel `onWrite` (aperçu puis impression) redessine tout, sans état partagé.

## Plan de test

`PrintedPageTest` (JVM) :

- une grille de 3 lignes × 4 colonnes part en paysage, 4 × 3 et 3 × 3 en portrait (données asymétriques : une inversion lignes/colonnes rougit) ;
- titre, pied, case (0, 0) et case (1, 2) à leurs valeurs exactes sur une page de 200 × 300 en 2 × 3 (rougit si la marge, l'écart, le pied sont oubliés, ou lignes et colonnes inversées) ;
- les parts d'une case : image au-dessus, libellé dessous, aux parts de l'écran ; sans image, le libellé prend toute la case ;
- l'image ajustée garde ses proportions et reste centrée dans sa zone (une image deux fois plus large que haute, puis deux fois plus haute que large).

`BoardViewModelTest` : le dialogue d'impression garde l'édition jusqu'au délai de la photo compris, et la termine s'il se ferme une milliseconde plus tard.

`BoardScreenLayoutTest` (instrumenté) : hors édition, aucun bouton Imprimer ; en édition, il imprime la grille affichée.

Sur l'émulateur : « Enregistrer en PDF » d'un écran et d'un dossier, PDF regardé.

## Revue du plan (niveau standard, relecture)

Vérifié dans le code : `DisplayedBoard.grid` vient de `layoutGrid` (positions stockées) ; `PictogramImages.open` sert déjà l'export, embarqués et téléchargés ; `BoardBackup` lit les photos par `File(filesDir, CELL_PHOTOS_DIRECTORY)` ; `write` valide tout picto stocké à 1024 px au plus ; `PapotonsColorScheme` est `internal` ; `BoardRoute` a déjà `LocalActivity` ; `InvariantsTest` refuse toute URL dans le code (d'où le crédit en ressource) et toute permission en plus (aucune n'est requise pour imprimer).
