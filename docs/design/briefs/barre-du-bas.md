# Brief : la barre du bas sur téléphone

Papotons est une appli Android de communication par pictogrammes (CAA) pour des enfants qui ne parlent pas, ou peu. L'écran : en haut la barre de l'enfant (la phrase en construction et ses boutons), au milieu la grille de cases, en bas une barre mince, celle de ce dessin. Tablette d'abord, téléphone possible.

Trois chantiers ajoutent chacun quelque chose à gauche de la barre du bas, et sur un téléphone tenu droit tout ne tient plus. Ce dessin doit comparer des mises en page pour que Franck tranche.

## La barre aujourd'hui

Code : `app/src/main/java/com/wobblebot/papotons/ui/board/BoardAdultBar.kt`, `ScreenTabs.kt`, `ChildButton.kt`, `BoardCardStyle.kt`.

- Épaisseur fixe **48 dp**, sur toute la largeur, fond `#EEF2F7`. Elle ne change jamais d'épaisseur (sinon toutes les cases de la grille bougent).
- **À gauche** (marge 16 dp) : le bouton **Clavier** de l'enfant (carte 48 × 48 dp, coins 12 dp, contour 1 dp `#5F6875`, fond blanc, icône clavier ; plein `#1F5FAD` avec icône blanche quand le clavier est ouvert), puis le **prénom** de l'enfant (icône personne 18 dp + « Léo », texte `#4A4A4A`), puis le fil d'Ariane de la grille affichée (« › Repas › Fruits », coupé au début).
- **Au centre** : les **onglets d'écrans** quand l'enfant en a au moins deux (« Maison », « École »…). Chaque onglet est une carte de 48 dp de haut, 48 à 200 dp de large, texte 16 dp de marge ; l'écran ouvert est plein `#1F5FAD` texte blanc, les autres au contour. Écart 8 dp. Centrés sur la barre ; quand ils ne tiennent pas, la rangée défile et garde l'écran ouvert en vue.
- **À droite** (marge 8 dp) : deux boutons des adultes, **Bureau** (sortir de l'appli) et **Réglages** (roue dentée), 48 dp chacun, écart 8 dp.
- Règle de l'appli : 8 dp entre deux cibles voisines, 48 dp de cible minimale.

## Ce qui arrive

1. **Le prénom devient un bouton** (mode accompagnant) : le toucher ouvre la liste des personnes, d'où un adulte se connecte. En mode accompagnant, la barre passe à l'ambre `#FFC94D` (texte `#2E2100`) et l'icône personne devient une clé. Cible de 48 dp au moins.
2. **Bouton Applis** de l'enfant (icône grille d'applis), juste après Clavier, même dessin : ouvre une page d'applis à la place de la grille. Absent si l'enfant n'a aucune appli.
3. **Bouton Partager la phrase** de l'enfant (icône avion en papier « send »), après Applis, même dessin : ouvre la feuille de partage d'Android avec le texte de la phrase. Grisé quand la phrase est vide. Masquable dans les Réglages.

Aucun de ces boutons n'existe en mode édition (l'adulte modifie la grille).

## Les chiffres (dp)

Largeur des onglets disponible entre la rangée de gauche (k boutons de l'enfant + prénom à 48) et les boutons des adultes : `W − 144 − (56 k + 48)`. Un onglet ne rétrécit pas : il garde sa largeur naturelle (« Maison » ≈ 78 dp, « École » ≈ 70) et la rangée défile. Deux onglets entiers demandent ≈ 156 dp, davantage à police agrandie. Aujourd'hui déjà, à 360 dp, les onglets centrés ont 120 dp : le second est coupé.

| place des onglets | 360 | 384 | 412 | téléphone couché (≈ 780) |
|---|---|---|---|---|
| Clavier seul | 112 | 136 | 164 | 532 |
| Clavier + Applis | 56 | 80 | 108 | 476 |
| Clavier + Applis + Partager | **0** | 24 | 52 | 420 |

À 360 dp, avec les trois boutons et le prénom, il ne reste **rien** pour les écrans : même un seul bouton déroulant des écrans n'y tient pas sans retirer autre chose.

Téléphone couché : la fenêtre fait environ 780 × 360 dp ; la barre du HAUT se resserre à 64 dp (la phrase garde 48 dp de cible), la barre du bas garde 48 dp ; la largeur suffit à tout.

## Règles impératives (à peser dans chaque variante)

- **Planification motrice** : l'enfant finit par toucher de mémoire, sans regarder. Une cible ne change jamais de place toute seule ; un bouton n'apparaît ni ne disparaît selon ce que fait l'enfant (seulement selon la largeur de l'écran ou un réglage de l'adulte).
- Un déroulant ou un menu ajoute un appui et fait apparaître des cibles nouvelles : dire, pour chaque variante, combien d'appuis pour changer d'écran, ouvrir le clavier, partager.
- Un menu ouvert reste stable : il ne bouge pas, ne se réordonne pas, toutes ses entrées ont 48 dp et 8 dp d'écart, et il se ferme par ses entrées, un second appui sur son bouton ou le retour arrière.
- Tout ce qui est replié reste annoncé à TalkBack (le bouton qui replie dit ce qu'il contient et l'écran ouvert, par exemple « Écran Maison, 3 écrans, bouton »).
- Pas de tiret cadratin dans les textes affichés. Textes en français.
- Enfant au geste imprécis : jamais un bouton de l'enfant collé à un bouton des adultes ; Bureau et Réglages restent à droite.

## Variantes à dessiner

- **A, seuils de largeur** : onglets centrés tant que possible, sinon décalés juste après la rangée de gauche (position calculée d'après le nombre de boutons, jamais d'après la longueur du prénom ou du fil d'Ariane ; même place en édition) ; les boutons ajoutés en dernier disparaissent sous un seuil de largeur, jamais selon l'état. Pour voir deux onglets entiers : Clavier seul dès 404 dp, Applis dès 460, Partager dès 516. Sur un téléphone tenu droit (≤ 430 dp), A ne garde donc que Clavier.
- **B, écrans repliés derrière un déroulant** (piste de Franck) : sur téléphone tenu droit, les onglets laissent place à un seul bouton qui porte le nom de l'écran ouvert et une flèche ; le toucher ouvre, au-dessus de la barre, la liste des écrans. Montrer ce qui tient à 360 et à 412 dp avec les trois boutons (rappel : à 360, il faut encore retirer ou replier autre chose, le dire).
- **C, boutons de gauche regroupés** : un seul bouton de l'enfant (par exemple « Plus » ou une grille) ouvre un plateau au-dessus de la barre avec Clavier, Applis, Partager ; ou Clavier reste seul et seuls Applis et Partager se replient. Dire la variante retenue et pourquoi.
- **D, B + C** : déroulant des écrans, Applis et Partager regroupés derrière un bouton, Clavier seul à part. Chiffres à 360 et 412 dp.

## Livrables

1. `Main.dc.html` : planche de synthèse, la barre d'aujourd'hui à 360 dp (avec deux écrans) et ce qu'elle deviendrait sans changement de mise en page (débordement montré), le tableau des chiffres.
2. Une planche par variante (A, B, C, D). Dans chacune, à l'échelle, le bas d'un téléphone (la grille seulement esquissée, en cases grises) avec la barre du bas :
   - tenu droit 360 dp, deux écrans « Maison » et « École », Clavier + Applis + Partager actifs ;
   - tenu droit 412 dp, même état ;
   - couché 780 dp, trois écrans, avec la barre du haut de 64 dp esquissée ;
   - pour B et C, l'état menu ouvert à 360 dp ;
   - le mode accompagnant (barre ambre) une fois, à 360 dp.
   Sous chaque planche, une note : appuis par action, cibles qui bougent ou apparaissent, annonce TalkBack de ce qui est replié, ce qui manque ou est retiré.
3. Une planche de comparaison : un tableau des variantes (appuis pour changer d'écran, pour ouvrir le clavier, pour partager ; ce qui disparaît sur 360 dp ; risque pour la planification motrice) et la recommandation argumentée.
