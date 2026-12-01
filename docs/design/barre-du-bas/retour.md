# Retour de Claude Design : barre-du-bas

Maquette en réponse à `docs/design/briefs/barre-du-bas.md`, chiffres corrigés par la consigne du coordinateur (onglets à largeur naturelle, seuils 404 / 460 / 516 dp, variante D en plus).
Canevas : https://claude.ai/artifact/QJTE93GWFjxk5T4wpdGMsn (6 planches, thème clair seulement, téléphone 360, 412 et 780 × 360 dp, échelle 1 dp = 1 px).
Miroir local : `docs/design/barre-du-bas/project/`.

## Planches

| Planche | Ce qu'elle montre |
|---|---|
| `Main.dc.html` | Synthèse : la barre d'aujourd'hui à 360 dp (deux écrans, « École » coupé, prénom réduit à « L… »), la même avec Applis, Partager et le prénom touchable sans changer la mise en page (0 dp pour les écrans, chevauchement en rouge), le tableau des places, les seuils réels 404 / 460 / 516 dp, la légende du vocabulaire. |
| `Comparaison.dc.html` | Tableau des quatre variantes (appuis écran, clavier, partager, applis ; 360 ; 412 ; cibles qui apparaissent ; risque moteur) et recommandation argumentée. |
| `Variante-A.dc.html` | Seuils de largeur (Applis dès 460, Partager dès 516) : 360, 412, accompagnant 360, couché 780 × 360 avec trois écrans, note. |
| `Variante-B.dc.html` | Écrans repliés : 360 (Partager retiré), 412, liste ouverte 360, accompagnant 360, couché, note. |
| `Variante-C.dc.html` | Un seul bouton Plus (Clavier, Applis, Partager) : 360, 412, plateau ouvert 360, accompagnant 360, couché, note. |
| `Variante-D.dc.html` | B et C ensemble (Clavier seul, Plus pour Applis et Partager, bouton des écrans) : 360, 412 (bouton « Maison » de 96 dp), liste ouverte, plateau ouvert, accompagnant, couché, note. |

## Fichiers de la référence modifiés

Aucun (pas de maquette de référence dans ce projet).

## Jetons (à reporter dans le code)

| Jeton | Valeur | Rôle |
|---|---|---|
| `surfaceVariant` | #EEF2F7 | fond de la barre (existant) |
| `primary` / `onPrimary` | #1F5FAD / #FFFFFF | écran ouvert, bouton dont le panneau est ouvert (existant) |
| `outline` | #5F6875 | contour 1 dp des boutons de l'enfant et des panneaux (existant) |
| `onSurfaceVariant` | #4A4A4A | icônes des adultes, prénom (existant) |
| ambre accompagnant | #FFC94D, texte et icônes #2E2100 | fond de barre en mode accompagnant (du brief) |
| voile de grille | #1A1A1A à 32 % | grille inactive pendant qu'un panneau est ouvert (nouveau) |
| esquisse de case | #DDE2E8 | dessin seulement, pas pour le code |

Géométrie : barre 48 dp ; marge gauche 16, droite 8 ; cibles 48 × 48, écart 8 ; boutons de l'enfant en cartes coins 12 dp ; boutons des adultes sans contour. Onglets à largeur naturelle (labelLarge 14 sp, marge 16 dp) : Maison 78, École 70, Mamie 74. Panneaux (liste, plateau) : 8 dp au-dessus de la barre, marge 8, coins 16 dp, entrées de 48 dp à 8 dp d'écart ; liste 176 × 120 calée sur le bord droit de son bouton ; plateau C 344 × 64 calé à gauche (cartes 104, 96, 112) ; plateau D 232 × 64 au-dessus de Plus. Bouton des écrans D à 412 : 96 dp (« Maison » + flèche). Prénom tenu droit : icône seule, 48 dp ; couché : icône 18 dp + nom, 72 dp.

## Choix dessinés (à valider)

- **Recommandation : D sous 516 dp, tout déplié au-delà** : seule variante où, à 360, rien n'est retiré, rien ne défile, aucun nom n'est coupé, Clavier reste à un appui et à la même place partout ; prix : écrans, Applis et Partager à deux appuis tenu droit. A reste l'option sans menu si Applis et Partager peuvent attendre tablette ou téléphone couché.
- **Seuils de A relevés à 460 (Applis) et 516 (Partager)** au lieu de 408 / 464 du brief, pour garder « Maison » et « École » entiers ; avec les seuils du brief, un 412 aurait Applis et « École » coupé.
- **Prénom réduit à son icône tenu droit**, nom lu par TalkBack, nom affiché couché ; le fil d'Ariane n'a pas de place tenu droit (dans toutes les variantes).
- **C retenu en « un seul bouton Plus »** plutôt que « Clavier seul + Plus » : ce dernier laisse 56 dp à 360 (même l'onglet ouvert coupé), c'est-à-dire qu'il faut aussi replier les écrans, ce qui donne D.
- **Panneaux ouverts : grille voilée et inactive** (un appui dehors ne ferme rien) ; en D, ouvrir l'un des deux panneaux ferme l'autre.

Autres choix mineurs : enfant = cartes au contour, adultes = icônes nues (prénom compris) ; seuil B de Partager à 408 dp (le bouton des écrans à 48 dp tient dès 408 avec les trois boutons) ; troisième écran nommé « Mamie » pour l'exemple couché ; icône des écrans (deux rectangles) et icône Plus (trois points) dessinées sans référence du produit.

## Correspondance avec le code

| Ce que montre l'écran | Ce qui le produit (moteur, donnée, règle) |
|---|---|
| Barre 48 dp, marges 16 / 8 | `BoardAdultBar.kt` : `ADULT_BAR_THICKNESS`, `NAME_START_PADDING`, `BAR_PADDING` |
| Onglets à largeur naturelle, rangée qui défile | `ScreenTabs.kt` : `horizontalScroll`, `TAB_HORIZONTAL_PADDING`, `TAB_MAX_WIDTH`, `bringIntoView` de l'écran ouvert |
| Seuils 404 / 460 / 516, positions des onglets | nouveau : calculés depuis W et le nombre de boutons prévus (réglages), jamais depuis la largeur mesurée du prénom ou du fil d'Ariane ; identiques en édition |
| Boutons Clavier, Applis, Partager, Plus, écrans | `KeyboardButton` / `BoardCardShape`, `BOARD_CARD_BORDER_WIDTH`, `CHILD_BUTTON_MIN_WIDTH`, `TARGET_SPACING` |
| Barre ambre, clé | nouveau : mode accompagnant (chantier prénom touchable) |
| Partager grisé phrase vide | non dessiné (état phrase non vide) ; règle du brief |

## Clavier et lecteur d'écran

Ordre de focus de gauche à droite : boutons de l'enfant, prénom, onglets ou bouton des écrans, Bureau, Réglages. Annonces proposées : « Écran Maison, 2 écrans, bouton, réduit » / « développé » ; « Plus : applis, partager, bouton, réduit » ; onglet coupé lu en entier (« École, onglet, 2 sur 2 ») ; prénom icône seule « Léo, changer de personne, bouton », en ambre « Léo, mode accompagnant, changer de personne, bouton ». Panneau ouvert : focus sur l'entrée de l'écran ouvert, fermeture par une entrée, un second appui sur le bouton ou le retour arrière.

## Hors brief

- Variante D ajoutée à la demande du coordinateur (non prévue au brief initial).
- Les chiffres du brief (« deux onglets demandent 104 dp », « garantie deux onglets dès 360 dp ») sont remplacés partout par les largeurs naturelles et les seuils 404 / 460 / 516 dp.
- Largeurs de texte (Maison 78, École 70, Mamie 74, bouton « Maison » + flèche 96) : estimations en Roboto 14 sp à police normale, plus larges à police agrandie.
- Pas de thème sombre, pas d'état « clavier ouvert », pas d'état « Partager grisé » dessinés.
- Annonces TalkBack : formulations proposées, pas relevées sur l'appareil.

## Passes

- 2026-12-01 : création (6 planches), chiffres corrigés en cours de passe et variante D ajoutée.
