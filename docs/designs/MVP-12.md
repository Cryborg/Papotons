# MVP-12 : vocabulaire étendu

État : **plan, rien n'est codé** (2026-11-30, revu le même jour contre le code ; lot 1 réduit le 2026-12-01, § 2). Urgent : à livrer avant d'envoyer le test fermé (MVP-6), qui doit valider le vocabulaire étendu, pas l'actuel. La grammaire qui va avec est dans `GRAMMAIRE.md` : G1 et G6a accompagnent le lot 1.

## 1. Le constat (mesuré le 2026-11-30)

- 106 pictos embarqués, environ 120 mots distincts. Accueil standard 7 × 8 : 48 mots, 5 dossiers et « toilettes », la ligne 6 libre (8 places). Cinq dossiers en 4 × 6, de 11 ou 12 mots chacun. Les moyennes et les grandes cases ne font que reposer ces mots.
- Proloquo2Go (Crescendo) : 23 tailles de grille de 9 à 144 cases, 7 × 11 recommandé à l'origine, plus de 10 000 mots marginaux.
- On ne peut plus rien ranger sans structure : l'accueil n'a que 8 places libres, chaque dossier 12.

## 2. Ce qu'on vise

Environ **1 000 mots** à terme dans la taille standard, en deux lots :

- **Lot 1, avant le test fermé** : le noyau complet (ligne 6 de l'accueil, page « Plus de mots » et ses dossiers de verbes et de qualificatifs) et les cinq dossiers existants (Nourriture, Jeux, Personnes, Émotions, Lieux), enrichis et agrandis (§ 5).
- **Lot 2, après les retours du test fermé** : les nouveaux thèmes (§ 5), choisis selon ce que les testeurs réclament. Il arrive chez eux par la mise à niveau (§ 8), dans des places réservées dès le lot 1, sans réinstaller.

Pourquoi ce partage (Franck, 2026-12-01) : l'adulte n'ajoute pas les mots-outils (« sur », « parce que »), qui font l'essentiel de ce qui se dit ; les noms d'un thème, il les trouve lui-même, et le test fermé dira quels thèmes manquent. Reprendre un mot existant en créant une case (MVP-14) rendra ces noms plus faciles à poser.

## 3. L'accueil standard (7 × 8) : la ligne 6

Les sept mots manquants repérés pour le test fermé, chacun dans la colonne de sa catégorie, et l'entrée de la page 2 dans la colonne des dossiers :

| Colonne | 0 pronoms | 1 intention | 2 action | 3 action | 4 petits mots | 5 qualificatifs | 6 social, questions | 7 dossiers |
|---|---|---|---|---|---|---|---|---|
| Ligne 6 | on | c'est | mettre | ouvrir | là | (à choisir : pareil, autre) | qui ? | **Plus de mots** |

« moi » ouvre la colonne des pronoms de la page 2. Les cases existantes ne bougent pas.

**Décision proposée, à valider** : cette ligne était réservée aux mots que l'adulte ajoute à l'accueil (MVP-2, `CoreVocabularyTest` « the last row of every home column stays free »), alors que le matériel du test fermé la promettait aux sept mots manquants. Ce plan la donne au vocabulaire de base : l'accueil devient plein, et les mots personnels de l'adulte vont dans les dossiers et dans ses écrans (Maison, École). Le test est réécrit en conséquence. Même chose pour la ligne libre des moyennes (§ 6).

## 4. La page « Plus de mots » (7 × 8, mêmes colonnes que l'accueil)

La page 2 du noyau garde le sens des colonnes de l'accueil : la main cherche un verbe au même endroit sur les deux pages. Contenu proposé (la liste exacte sort de la méthode du § 7) :

- colonne 0 : moi, toi, lui, eux, mon, ma, mes ;
- colonnes 1 à 3 : modaux et verbes fréquents (faut, sais, dois, venir, voir, dire, chercher…), et en ligne 6 de la colonne 3, le dossier **Tous les verbes** ;
- colonne 4 : le, la, les, un, une, de, à, dans, sur, sous, et, mais, parce que, pour ;
- colonne 5 : qualificatifs fréquents, et le dossier **Qualificatifs** ;
- colonne 6 : bonjour, au revoir, pardon, quand ?, comment ?, pourquoi ?, combien ? ;
- colonne 7 : six thèmes (Animaux, Vêtements, Corps, Temps, École, Activités) et **Autres thèmes**, tous du lot 2 : la colonne reste libre au lot 1, réservée.

## 5. Les dossiers de thèmes

- Existants, enrichis au lot 1 : Nourriture, Jeux, Personnes, Émotions, Lieux.
- Nouveaux, au lot 2 (liste à revoir avec les retours du test fermé) : Animaux, Vêtements, Corps, Temps (jours, moments, météo, saisons), École, Activités et sports, et derrière « Autres thèmes » : Couleurs et formes, Nombres, Transports, Maison et objets, Nature, Soins et hygiène, Fêtes. « Autres thèmes » garde des places libres pour les thèmes du lot 2.
- Dans un dossier, d'abord les verbes et qualificatifs du thème (Nourriture : couper, goûter, bon, pas bon), puis les noms. Les sous-dossiers d'un thème trop large (Nourriture : Fruits et légumes, Repas, Boissons, Desserts) sont créés au lot 1 : un dossier publié ne pourra plus se partager.
- **Places réservées au lot 2** : la dernière ligne de chaque dossier standard reste vide au lot 1. C'est là, et dans la colonne 7 de « Plus de mots » (ses thèmes), que le lot 2 pose ses mots.

**Taille des dossiers** : en standard et en moyennes, un dossier prend la taille de l'accueil de son jeu (7 × 8, 5 × 6), dossiers créés par l'adulte compris. Les dossiers existants 4 × 6 et 3 × 4 grandissent une dernière fois, à la refonte. Pourquoi : une seule taille de case par jeu, la main garde ses repères, et 56 places au lieu de 24. Les grandes cases gardent leurs dossiers en 2 × 3.

## 6. Moyennes et grandes cases

- **Moyennes (5 × 6)** : « Plus de mots » en (4, 3), sur la ligne libre. La page 2 et chaque dossier y reprennent les mots standard dans le même ordre, coulés ligne par ligne par le générateur, puis figés dans l'instantané. La dernière case de chaque dossier moyen est réservée à **Suite** (la page qui reçoit le débordement), créée d'office dès qu'un dossier déborde ; au lot 2, un mot nouveau prend la première place libre, en fin d'ordre, jamais au milieu.
- **Grandes cases (3 × 4)** : inchangées au lot 1 (débutants), dossier Nourriture compris. À revoir avec les retours du test fermé.

## 7. Choisir les mots

- **Sources d'inspiration**, jamais recopiées (les vocabulaires du commerce, WordPower ou Crescendo, ne sont pas libres) : fréquences de l'oral (Lexique 3.83, colonne des sous-titres de films), la liste de 1 500 mots fréquents de Brunet (Eduscol), la liste de 200 mots d'enfants francophones de l'université Laurentienne (Sudbury), les inventaires du développement (IFDC).
- **Règle** : le noyau prend les mots-outils et les verbes les plus fréquents à l'oral ; les thèmes, les noms concrets de la journée d'un enfant.
- **Circuit** : listes candidates par grille, relues par toi, puis pictos choisis (§ 9), puis planches relues, puis génération.

## 8. Mise à niveau des installations

Le mécanisme qui rend vraie la règle « on ajoute » de l'invariant 3 : un mot ajouté au vocabulaire de base arrive dans les grilles déjà installées, à sa place, sans rien déplacer.

### Versions

- **Version 0** : tout vocabulaire d'avant la refonte (dossiers en 4 × 6, autres positions). C'est la valeur par défaut de la migration Room, d'une clé absente d'un `.obz` au format 3 ou moins, et d'une copie abîmée de schéma 5 ou moins. **Une grille en version 0 n'est jamais mise à niveau** (`Log.w` une fois) : la v0.1.x installée par `adb install -r`, une sauvegarde Android remise à la réinstallation ou un vieux `.obz` gardent leur vocabulaire, intact.
- **Version 1** : la refonte du lot 1. Puis 2 pour le lot 2, et ainsi de suite.
- **`since`** d'une case ou d'une grille du vocabulaire de base : déduit par le générateur de l'instantané (une ligne livrée garde sa version, une ligne nouvelle prend la version courante), jamais saisi à la main. Il vit dans la graine (`VocabularySeed`), **pas dans une colonne** : seules les grilles installées portent une version.
- Les ids 1 à 14 gardent leur sens à la refonte (accueils des tailles, dossiers existants) ; les grilles nouvelles prennent 15 et plus, dans l'ordre du générateur.

### Stockage

- Colonne `vocabulary_version` sur `boards`, ajoutée par migration (défaut 0) ; sans valeur par défaut dans `BoardEntity`, pour qu'un chemin d'écriture qui l'oublie ne compile pas ; `null` pour une grille de l'adulte.
- **Une seule fonction pose la version courante** sur une copie : la graine du premier lancement (`seedIfEmpty`), un nouvel utilisateur, un nouvel écran avec le vocabulaire de base, un dossier copié par la mise à niveau. Un écran créé vide (`docs/designs/ECRAN-VIDE.md`) n'est pas une copie : il garde le `core_board_id` de l'accueil de sa taille (pour sa taille), mais prend la version `null`, sinon un mot ajouté au vocabulaire tomberait dans les cases libres d'un écran que l'adulte a composé lui-même. Les copies prennent des ids d'au moins 1000 (`nextUserBoardId`), comme aujourd'hui.
- Sauvegarde : `ext_papotons_vocabulary_version` par grille, format du `.obz` monté à 4 (un build plus ancien refuse alors le fichier au lieu d'en perdre la version). Une valeur négative ou illisible vaut 0 ; une valeur au-delà de la version courante (sauvegarde d'une version plus récente de l'appli) est gardée telle quelle et ne déclenche rien.
- Récupération d'une copie abîmée : `RECOVERABLE_SCHEMAS` s'étend au nouveau schéma et relit la colonne, avec le même repli.

### Le calcul

Une **fonction pure** décide, à partir de la graine, de la version courante et des grilles d'un écran, quelles cases poser et quelles grilles copier ; le DAO ne fait qu'appliquer. Pour chaque grille de l'écran dont `core_board_id` est connu et la version comprise entre 1 et la courante exclue :

- **Grille ignorée** si ses dimensions diffèrent de celles de sa grille de base (couvre aussi les `core_board_id` devinés pour d'anciennes grilles de l'adulte par les migrations et l'import), ou s'il ne lui reste plus aucune case de base (dossier vidé et détourné par l'adulte).
  - Révisé le 2026-12-03 : un écran peut changer de taille avec ses dossiers propres (`SCREEN-SIZE-CHANGE.md`). Une grille redimensionnée n'est donc pas ignorée pour ses seules dimensions : une case de base n'y est posée que si sa place existe dans les dimensions actuelles. Le critère « dimensions d'origine » ne vaut plus que pour les `core_board_id` devinés, et la refonte ne fait pas grandir un dossier dont l'adulte a changé la taille.
- Chaque case de base plus récente que la version de la grille :
  - emplacement libre : la case est copiée ;
  - emplacement pris par une case de l'utilisateur, même déplacée par glisser-déposer : rien n'est posé, la case de l'utilisateur ne bouge pas ;
  - une case-dossier posée copie sa grille et ses sous-grilles, à la version courante.
- **Une case que l'adulte a supprimée ne revient pas** : sa version est déjà acquise.
- **Une transaction par écran**, l'utilisateur ouvert d'abord, puis la grille passe à la version courante. Un échec n'annule que cet écran et se retente au lancement suivant.
- **Une grille dans plusieurs écrans** (dossier partagé, `docs/designs/DOSSIER-PARTAGE.md`) : sa version se relit dans la transaction de chaque écran ; le premier écran qui la met à niveau la fait passer à la version courante, le suivant la voit à jour et n'y pose rien. Un mot n'est jamais posé deux fois (l'index unique de l'emplacement le refuserait, en annulant tout l'écran). Test : un dossier de base visé depuis deux écrans reçoit chaque mot une fois.
- **Plafonds** : comme `insertScreen` (`MAX_BOARDS`, `MAX_CELLS`, `MAX_BOARD_ID`), plus une estimation de la taille JSON de l'export (§ 14) : l'export doit rester possible (invariant 4). Au-delà, l'écran n'est pas mis à niveau et **sa version n'avance pas** : il le sera quand l'adulte aura fait de la place.

### Ce que voit l'adulte

Réglages > À propos affiche la version du vocabulaire et, s'il y en a, le nombre de mots non posés faute de place. Pas d'alerte devant l'enfant ; mais un testeur peut le lire et le signaler.

## 9. Outillage

- **Contenu hors du script** : une grille = un fichier `tools/arasaac/vocabulary/<grille>.tsv` (clé, libellé, catégorie, mot-clé de recherche, picto imposé, position standard), versionné. La position du TSV fait foi en standard ; celles des moyennes sont calculées, puis figées par l'instantané. Le dictionnaire `OVERRIDES` devient la colonne « picto imposé ».
- **Contrôles du générateur**, en plus des actuels : une case de version N ne peut ouvrir qu'une grille de version N (pas de grille déjà installée copiée en double) ; aucune grille atteignable par deux chemins ; la version courante est celle de la dernière ligne de l'instantané.
- **Instantané** : réécrit une dernière fois par la refonte ; une colonne `version` par case, et une ligne par grille (id, thème, lignes, colonnes, version) puisque la mise à niveau dépend des dimensions. Ensuite, ajouts seulement.
- **Pictos** : `select --board <grille>` par lot, une planche contact par grille. Un sous-agent qui voit les images relit d'abord chaque planche et signale les pictos douteux (doublon, sens détourné, symbole religieux, adulte à la place d'un enfant) ; tu tranches sur la liste signalée.
- **`CoreVocabulary.kt`** : une fonction générée par grille. Mesuré : `build()` compilé pèse 5 595 octets pour 182 cases, environ 30 octets par case ; le lot 1 tiendrait encore sous 64 Ko, le lot 2 non.
- **Coût au lancement** : `ensureHomeBoard` construit tout le vocabulaire à chaque lancement (plus de 2 000 `getString` après le lot 2) : à mesurer, et à ne construire que pour la graine et la mise à niveau si c'est sensible.
- **Verbes** : chaque nouveau verbe entre dans `tools/grammar/verbs.txt`, puis la table se régénère. `ConjugationTableTest` fige aussi une liste de formes du vocabulaire de base : la mettre à jour ; « faut » demande G6a (`GRAMMAIRE.md`) ; « c'est » est une locution sans page des formes, exclue nommément.
- **Poids** : 9,4 Ko par picto en PNG, donc environ 9 Mo de plus pour 1 000 pictos. Le WebP sans perte gagne 34 % (mesuré sur les 106 pictos actuels) : gardé en réserve, pas fait au lot 1.

## 10. Découpage et ordre

1. **Mise à niveau des installations** (§ 8) : Room, générateur (`since` déduit, version 0), lancement, sauvegarde (format 4), récupération, À propos. Livrable seul : `CORE_VOCABULARY_VERSION = 0`, aucun mot nouveau, et ses tests tournent sur des graines synthétiques.
2. **Refonte et lot 1** (§ 3 à 7, 9), avec G1 et G6a : passe à la version 1. Réécrit l'instantané une dernière fois. Les installations d'avant restent en version 0 ; pour voir le lot 1 sur tes appareils, créer un écran neuf ou vider les données.
3. **Envoi du test fermé** (MVP-6), puis **lot 2** (nouveaux thèmes) en version 2, par la mise à niveau.

## 11. Invariants

- **1** : aucun réseau dans l'appli ; les listes de fréquence et ARASAAC ne servent qu'au poste.
- **2** : chaque picto du vocabulaire de base est embarqué.
- **3** : la refonte du lot 1 est le dernier déplacement permis. Ensuite, ajouts seulement, et la mise à niveau ne déplace ni ne remplace jamais une case de l'utilisateur. La ligne 6 de l'accueil et la ligne libre des moyennes passent au vocabulaire de base (§ 3).
- **4** : migration Room par ajout de colonne ; aucune case supprimée par l'adulte ne revient ; une grille en version 0 n'est jamais touchée ; la sauvegarde porte la version ; la mise à niveau ne rend jamais l'export impossible.

## 12. Observabilité

- **Mise à niveau** : `Log.i` par écran (grilles mises à niveau, cases posées, cases écartées faute de place, écrans ignorés et pourquoi), jamais un libellé. Le compte des mots non posés et la version s'affichent dans À propos. Un échec d'écran : `Log.e` avec la cause, l'écran garde son vocabulaire et se retente au lancement suivant. Parler ne dépend jamais de la mise à niveau : pas de plantage volontaire ici, contrairement aux échecs imprévus de la sauvegarde.
- **Générateur** : il s'arrête en nommant la cause sur une clé en double, un picto manquant, un verbe absent de la table, un emplacement livré qui changerait, une case hors de sa grille, un dossier qui viserait une grille déjà livrée.

## 13. Envisagé et écarté

- **Accueil en 7 × 11, comme Crescendo** : 21 places de plus à l'accueil, mais des cases plus petites (environ 72 dp de large sur une tablette 10 pouces debout), un plan moteur standard à refaire et trois tailles à réaccorder. À reprendre si le test fermé montre que la page 2 ne suffit pas.
- **Quatrième taille « avancée »** (8 × 11) : un jeu complet de plus à tenir. Demandée le 2026-12-01 pour les grands écrans : c'est MVP-13, hors de ce plan.
- **Vocabulaire en asset lu au lancement** (comme la conjugaison) : il perd les ressources `R.string` (la traduction future) et oblige à charger avant toute graine. Une fonction par grille règle la limite de taille.
- **`since` en colonne de `cells`** : une copie qui en hériterait ferait revenir les cases supprimées ; la version par grille suffit.
- **Mettre à niveau le vocabulaire d'avant la refonte** (version 0) : ses dimensions et ses positions diffèrent ; le traduire coûterait plus que de créer un écran neuf.
- **Grilles du vocabulaire de base partagées entre écrans** : la création d'un écran copie toujours son vocabulaire (MVP-11) ; depuis le 2026-11-30 l'adulte peut poser sur un écran un dossier existant (`docs/designs/DOSSIER-PARTAGE.md`), qui peut donc être un dossier de base, d'où la contrainte du § Le calcul.
- **Reprendre le vocabulaire français d'une autre appli** : ceux du commerce ne sont pas libres ; celui de Cboard est surtout traduit de l'anglais (non vérifié dans le détail).
- **Mise à niveau qui pousse une case de l'utilisateur ailleurs** : jamais (invariant 3).

## 14. Prérequis de données

- **Taille JSON d'un écran standard après la refonte** : à mesurer sur un export réel (estimation de la relecture : environ 476 octets par case, soit environ 140 écrans de 1 000 cases sous les 64 Mio de `MAX_JSON_BYTES`, alors que `MAX_CELLS` en permet 200). Selon la mesure, baisser `MAX_CELLS` ou estimer la taille JSON dans `isOverExportLimits`.
- **Durée de la mise à niveau** : à mesurer sur l'émulateur avec 20 écrans standard, avant de la mettre devant l'accueil.
- **Listes de fréquence** : télécharger Lexique 3.83 au poste (licence CC BY-SA 4.0 annoncée sur lexique.org) ; elle ne sert qu'au choix des mots.
- **Faux prérequis** : le lot 1 n'attend pas le test fermé ; savoir qui a installé la v0.1.x n'est plus bloquant (la version 0 les protège).

## 15. Plan de test

- **Calcul de la mise à niveau** (JVM, graines synthétiques en versions 1 et 2, données asymétriques) : deux utilisateurs aux ids décalés, écrans standard et moyens ; case posée dans un emplacement libre ; emplacement pris par une case déplacée : rien posé, case intacte ; case de version 2 supprimée par l'adulte : jamais rendue ; nouveau dossier : grille copiée et reliée, à la version courante ; copie 4 × 6 face à une grille de base 7 × 8 : ignorée ; grille en version 0 : ignorée ; grille sans case de base : ignorée ; `core_board_id` inconnu : ignoré ; plafond atteint : rien posé, version inchangée ; deux passages : le second ne fait rien. Chaque garde retirée à tour de rôle fait rougir un test.
- **Chaque chemin de copie** (graine, nouvel utilisateur, nouvel écran, dossier de la mise à niveau) pose la version courante.
- **DAO instrumenté** (`BoardDaoTest`, vraie base Room) : index unique et RESTRICT réels pendant l'application ; échec d'un écran sans effet sur les autres.
- `CoreVocabularyTest` : dossiers standard et moyens à la taille de l'accueil de leur jeu ; chaque grille atteignable une seule fois depuis l'accueil de son jeu ; chaque picto embarqué ; pas de clé en double ; la page 2 garde les catégories de colonne de l'accueil (un nom en colonne 1 rougit) ; dernière ligne de chaque dossier standard vide au lot 1 ; dernière case de chaque dossier moyen libre ou « Suite ».
- Instantané : ajouts seulement ; la plus grande version égale `CORE_VOCABULARY_VERSION`, et chaque version de 1 à la courante a au moins une ligne.
- `MigrationTest` : colonne ajoutée à 0, grilles et cases gardées. `BackupArchiveTest` : version écrite et relue, absente = 0, négative = 0 ; format 4. Récupération d'une copie au nouveau schéma.

## Sources

- [Crescendo (AssistiveWare)](https://www.assistiveware.com/crescendo), [langage par pas](https://assistiveware.com/fr/aide/proloquo2go/vocabulaire-grammaire/langage-par-pas)
- [Liste de fréquence lexicale (Eduscol)](https://eduscol.education.gouv.fr/6873/liste-de-frequence-lexicale)
- [Vocabulaire de base d'enfants francophones (actes ACFAS, Sudbury)](https://www.erudit.org/fr/livres/actes-des-colloques-de-lacfas-sudbury/actes-23e-journee-sciences-savoirs-systemes-devaluation-universites/004448co.pdf)
- [Lexique 3.83, via pylexique](https://pylexique.readthedocs.io/fr/stable/readme.html)
