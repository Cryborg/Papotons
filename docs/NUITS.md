# Nuits

Relevés de la tournée du gate (vérification et envoi du travail des routines), le plus récent en tête.

## Gate du 2027-01-02

- Tâches : tests unitaires, lint et assemblage, verts en 1 min 34 ; aucun schéma Room modifié.
- Part : l'audit du mois et la relecture du code (élisions, sauvegarde ou restauration trop tardive qui le dit, icônes d'applis plus légères, espace de « quoi ? » et « où ? », politique de confidentialité), la découpe de l'écran de la grille, l'état de la tournée cloud et ce relevé.
- Rien réparé ni annulé.

## Structure du 2027-01-01

- Livré : `BoardRoute` (branchement sur les ViewModels) et l'ouverture des réglages d'Android sortent de `ui/board/BoardScreen.kt` vers `ui/board/BoardRoute.kt`. Code déplacé tel quel ; `BoardScreen.kt` ne garde que l'affichage.
- Mesure (commits des 60 derniers jours × lignes, avant la découpe) : `BoardViewModel` 59 × 953, `BoardScreen` 64 × 773, `BoardRepository` 44 × 822, `BoardDao` 40 × 755, `SettingsDialog` 32 × 599.
- Candidats non livrés : `BoardViewModel`, premier au classement, couture autour de la navigation (pile, accueil, grille affichée), mais son état est partagé avec l'édition et le mode accompagnant : pas mécanique (effort moyen). `BoardRepository`, couture autour du ménage des images orphelines, qui lit l'état de la base : pas mécanique (effort moyen). `BoardDao` ne se touche pas ici (Room).

## Gate du 2026-12-31

- Tâches : tests unitaires et lint, verts en 55 s ; aucun schéma Room modifié.
- Part : le lot du cloud (tranche tournante et état de la tournée cloud), le chantier du PC (`asFirstScreen`, TODO-87) et ce relevé. `docs/quick-wins.md`, modifié sur le disque par une session, ne part pas.
- Rien réparé ni annulé.

## Gate du 2026-12-30

- Tâches : tests unitaires et lint, verts en 1 min 05 ; aucun schéma Room modifié.
- Part : le lot du cloud (la liste des phrases ne se ferme plus au survol d'une souris, deux élisions fausses corrigées, docs et TODO à jour, tranche tournante et état de la tournée cloud) et ce relevé. `docs/quick-wins.md`, modifié sur le disque par une session, ne part pas.
- Rien réparé ni annulé.

## Gate du 2026-12-29

- Tâches : aucun build, le lot ne touche ni code ni ressource ; aucun schéma Room modifié.
- Part : l'entrée du TODO sur la souplesse morte de `asScreen` (TODO-87), tranche tournante et état de la tournée cloud, et ce relevé. `docs/quick-wins.md`, modifié sur le disque par une session, ne part pas.
- Rien réparé ni annulé.

## Gate du 2026-12-28

- Tâches : tests unitaires et lint, verts en 44 s ; aucun schéma Room modifié.
- Part : le lot du cloud (une seule source pour les plafonds d'export (TODO-86), le design de la voix à jour, tranche tournante et état de la tournée cloud) et ce relevé. `docs/quick-wins.md`, modifié sur le disque par une session, ne part pas.
- Rien réparé ni annulé.

## Gate du 2026-12-27

- Tâches : tests unitaires et lint, verts en 39 s ; aucun schéma Room modifié.
- Part : 7 commits (le journal ne nomme plus le paquet d'une appli désinstallée, les plafonds d'export écrits deux fois au TODO (TODO-86), tranche tournante et état de la tournée cloud) et ce relevé. `docs/quick-wins.md`, modifié sur le disque par une session, ne part pas.
- Rien réparé ni annulé.

## Gate du 2026-12-26

- Tâches : tests unitaires et lint, verts en 49 s ; aucun schéma Room modifié.
- Part : 9 commits (un mot raté avec la voix choisie est redit avec la voix automatique (TODO-85), quatre simplifications dans l'édition, les écrans, la sauvegarde et la mise à jour, tranche tournante et état de la tournée cloud) et ce relevé. `docs/quick-wins.md`, modifié sur le disque par une session, ne part pas.
- Rien réparé ni annulé.

## Gate du 2026-12-25

- Tâches : aucun build, le lot ne touche ni code ni ressource ; aucun schéma Room modifié.
- Part : 6 commits (la voix cassée reprise à chaque rotation, qui perd le premier mot, au TODO (TODO-85), tranche tournante et état de la tournée cloud) et ce relevé. `docs/quick-wins.md`, modifié sur le disque par une session, ne part pas.
- Rien réparé ni annulé.

## Gate du 2026-12-24

- Tâches : tests unitaires et lint, verts en 47 s ; aucun schéma Room modifié.
- Part : 8 commits (ouvrir les réglages de la voix ou du son ne termine plus le mode accompagnant, le menu des applis passe par la même règle de lancement que le tirage, deux commentaires corrigés, tranche tournante et état de la tournée cloud) et ce relevé. `docs/quick-wins.md`, modifié sur le disque par une session, ne part pas.
- Rien réparé ni annulé.

## Gate du 2026-12-23

- Tâches : tests unitaires et lint, verts en 43 s ; aucun schéma Room modifié.
- Part : 6 commits (l'étiquette de test du menu des applis retirée, un faux positif de la recherche de pictos écrit, tranche tournante, état de la tournée cloud) et ce relevé. `docs/quick-wins.md`, modifié sur le disque par une session, ne part pas.
- Rien réparé ni annulé.

## Gate du 2026-12-22

- Tâches : tests unitaires et lint, verts en 48 s ; aucun schéma Room modifié.
- Part : 5 commits (« harnais » et « hochet » gardent leur h aspiré, tranche tournante, état de la tournée cloud) et ce relevé. `docs/quick-wins.md`, modifié sur le disque par une session, ne part pas.
- Rien réparé ni annulé.

## Gate du 2026-12-21

- Tâches : tests unitaires et lint, verts en 43 s ; aucun schéma Room modifié.
- Part : 7 commits (la propriété morte de l'autorisation de superposition retirée (TODO-84), le journal ne dit plus « pas de retour automatique » quand le service ramène l'enfant, cinq descriptions de design remises d'accord avec le code, tranche tournante, état de la tournée cloud) et ce relevé. `docs/quick-wins.md`, modifié sur le disque par une session, ne part pas.
- Rien réparé ni annulé.

## Gate du 2026-12-20

- Tâches : tests unitaires et lint, verts en 40 s ; aucun schéma Room modifié.
- Part : 9 commits (une seule définition de la sortie audio de la voix et un seul changement de voix, le champ de réponse qui prend toujours le focus, son paramètre retiré, décisions du chantier du PC, une propriété morte de l'autorisation de superposition au TODO (TODO-84), tranche tournante, état de la tournée cloud) et ce relevé. `docs/quick-wins.md`, modifié sur le disque par une session, ne part pas.
- Rien réparé ni annulé.

## Gate du 2026-12-19

- Tâches : tests unitaires et lint, verts en 33 s ; aucun schéma Room modifié.
- Part : 7 commits (les dialogues ouverts depuis la grille sortis de l'écran de la grille dans leur fichier, une seule règle pour la ligne ouverte et la ligne qui prend le focus dans le menu des applis, tranche tournante, état de la tournée cloud) et ce relevé. `docs/quick-wins.md`, modifié sur le disque par une session, ne part pas.
- Rien réparé ni annulé.

## Gate du 2026-12-18

- Tâches : tests unitaires et lint, verts en 42 s ; aucun schéma Room modifié.
- Part : 7 commits (une version par défaut morte retirée de la ligne de version des réglages, décisions du chantier du PC, tranche tournante, état de la tournée cloud) et ce relevé.
- Rien réparé ni annulé.

## Gate du 2026-12-17

- Tâches : tests unitaires et lint, verts en 44 s ; aucun schéma Room modifié.
- Part : 6 commits (une case au passé composé ou au futur proche se conjugue sur son verbe, tri du TODO, tranche tournante, état de la tournée cloud) et ce relevé.
- Rien réparé ni annulé.

## Gate du 2026-12-16

- Tâches : aucune, le lot ne touche ni code ni ressource.
- Part : 10 commits (TODO nettoyé des entrées revenues par les fusions et de TODO-20, constat TODO-83 sur le passé composé, note d'impression sur le décodage des images, relevé des dépendances, tranche tournante, état de la tournée cloud) et ce relevé.
- Rien réparé ni annulé.

## Gate du 2026-12-13

- Tâches : tests unitaires et lint, verts en 44 s ; aucun schéma Room neuf.
- Part : 13 commits (TODO-63 : une liste d'accompagnants abîmée est gardée et signalée ; TODO-79 : chaque image imprimée est décodée à la taille de sa case ; la taille des dossiers créés suit celle d'un nouvel écran ; TODO nettoyé des entrées livrées, tranche tournante, état de la tournée cloud) et ce relevé.
- Rien réparé ni annulé.

## Gate du 2026-12-12

- Tâches : tests unitaires et lint, verts en 26 s ; aucun schéma Room neuf. Le test instrumenté de la récupération (TODO-77) n'a pas tourné : il demande l'émulateur, en journée.
- Part : 9 commits (TODO-77 : une première page abîmée ne fait plus perdre toutes les cases d'une copie aux ids hauts ; KDoc de launchApp ; constats TODO-78 et TODO-79 ; tranche tournante, état de la tournée cloud) et ce relevé.
- Rien réparé ni annulé.

## Gate du 2026-12-11

- Tâches : tests unitaires, lint et assemblage, verts en 51 s ; aucun schéma Room neuf.
- Part : 12 commits (TODO-73, TODO-74 et TODO-75, borne du cache d'images, texte de confidentialité de la voix en ligne, décisions du chantier du PC, tranche tournante, état de la tournée cloud) et ce relevé.
- Rien réparé ni annulé.

## Gate du 2026-12-10

- Tâches : aucune, le lot ne touche ni code ni ressource (gate lancé à la main à 7 h 19).
- Part : 7 commits (constats de la tranche tournante TODO-73 à TODO-77, état de la tournée cloud) et ce relevé.
- Rien réparé ni annulé.

## Gate du 2026-12-09

- Tâches : aucune, le lot ne touche ni code ni ressource.
- Part : 3 commits (tranche tournante de la relecture, état de la tournée cloud) et ce relevé.
- Rien réparé ni annulé.

## Gate du 2026-12-07

- Tâches : aucune, le lot ne touche ni code ni ressource.
- Part : 6 commits (le design des raccourcis de la barre porte les noms actuels du voile du menu Applis ; tranches tournantes et état de la tournée cloud) et ce relevé.
- Rien réparé ni annulé.

## Gate du 2026-12-06

- Tâches : `testDebugUnitTest` et `lintDebug` verts en une série (40 s) ; aucun schéma Room orphelin.
- Part : 6 commits importés de la tournée cloud (un id d'utilisateur relu deux fois repart des réglages par défaut de l'entité ; commentaire du type de fichier de sauvegarde remis à sa place ; tranches tournantes et état de la tournée) et ce relevé.
- Rien réparé ni annulé.

## Gate du 2026-12-05

- Tâches : `testDebugUnitTest` et `lintDebug` verts en une série (37 s) ; aucun schéma Room orphelin.
- Part : 8 commits importés de la tournée cloud (paramètre mort de la sauvegarde retiré ; réglages de la grille dans leur propre fichier ; fiche Play qui annonce les cinq tailles de cases ; deux questions au TODO ; tranche tournante et état de la tournée) et ce relevé.
- Rien réparé ni annulé.

## Gate du 2026-12-04

- Tâches : `testDebugUnitTest` et `lintDebug` verts en une série (46 s) ; aucun schéma Room orphelin.
- Part : 6 commits importés de la tournée cloud (une case visible se juge par la même règle que la grille ; docs de la liste des écrans, du ménage des images et de l'historique des phrases ; tranche tournante et état de la tournée) et ce relevé.
- Rien réparé ni annulé.

## Gate du 2026-12-03

- Tâches : aucune, le lot ne touche ni code ni ressource. 5 commits importés de la tournée cloud.
- Part : un renvoi à un fichier de traces inexistant retiré de la doc du socle, un constat de la tranche tournante au TODO (TODO-70), les registres et l'état de la tournée cloud, et ce relevé.
- Rien réparé ni annulé.

## Gate du 2026-12-02

- Tâches : `testDebugUnitTest` et `lintDebug` verts en une série (55 s), aucun schéma Room neuf ; tournée lancée à la main à 7 h 49.
- Part : 5 commits importés du cloud (commentaires rendus justes, audit du 2026-12-01, tri du chantier, tranche tournante, état de la tournée) et ce relevé.
- Rien réparé ni annulé.

## Gate du 2026-11-29

- Tâches : aucune, le lot ne touche ni code ni ressource. 3 commits importés de la tournée cloud.
- Part : la tranche tournante relue (rien à corriger) et l'état de la tournée cloud.
- Rien réparé ni annulé.

## Gate du 2026-11-28

- Tâches : `testDebugUnitTest` et `lintDebug` verts en une série (38 s). 8 commits importés de la tournée cloud. Aucun schéma Room touché.
- Part : les Réglages de la grille sortis dans leur propre dialogue, l'import de photo en retard qui n'efface plus la photo prise après « Retirer », l'état de la tournée cloud.
- Rien réparé ni annulé.

## Gate du 2026-11-27

- Tâches : `testDebugUnitTest` et `lintDebug` verts en une série (34 s). 9 commits importés de la tournée cloud. Aucun schéma Room touché.
- Part : « Ouvrir le dossier » qui attend la fin de l'import d'une photo, la photo revenue dans un processus recréé effacée du cache (et son test), les constats de la relecture et de la tranche tournante au TODO, l'état de la tournée cloud.
- Rien réparé ni annulé.

## Gate du 2026-11-26

- Tâches : `testDebugUnitTest` et `lintDebug` verts en une série (17 s). 6 commits importés de la tournée cloud. Aucun schéma Room touché.
- Part : la voix du pays exact préférée aussi chez les moteurs qui nomment leurs voix en code ISO 3 (et son test), le README et le TODO (TODO-55, 56) remis justes, l'état de la tournée cloud.
- Rien réparé ni annulé.

## Gate du 2026-11-25

- Tâches : `testDebugUnitTest` et `lintDebug` verts en une série (57 s). 15 commits importés de la tournée cloud. Aucun schéma Room touché.
- Part : trois retraits de code mort ou redoublé (`complete` de `loadBundled`, paramètre de `newSalt`, extension de photo écrite deux fois), le tri du TODO (TODO-24, 56, 57) et l'état de la tournée cloud.
- Rien réparé ni annulé.

## Gate du 2026-11-21

- Tâches : tests unitaires (15 s) et lint (25 s), verts. 6 commits importés de la tournée cloud. Aucun schéma Room touché.
- Part : l'éditeur de case et ses lanceurs photo sortent de BoardRoute, le KDoc de la modale de mise à jour corrigé. Rien réparé ni annulé.

## Gate du 2026-11-20

- `testDebugUnitTest` (18 s) et `lintDebug` (29 s), verts. Working copy propre, aucun schéma Room neuf.
- Part : 13 commits importés de la tournée cloud (TODO-53 livré : copies de base corrompue interrompues supprimées au démarrage, avec son test ; doublons du chemin d'un picto, du format d'une photo et des lignes d'un prénom ; un import mort et des valeurs par défaut jamais prises ; TODO-55 ouvert) et ce relevé.
- Rien réparé, rien annulé.

## Gate du 2026-11-19

- `testDebugUnitTest` (16 s) et `lintDebug` (27 s), verts. Working copy propre, aucun schéma Room neuf.
- Part : 10 commits importés de la tournée cloud (l'échec d'un déplacement reste sur sa grille, la demande d'installation ne se rouvre plus seule, deux imports morts, TODO-53 et 54, un souvenir sans numéro de série) et ce relevé.
- Rien réparé, rien annulé.

## Gate du 2026-11-18

- `testDebugUnitTest` (22 s) et `lintDebug` (35 s), verts. Working copy propre, aucun schéma Room neuf.
- Part : 4 commits importés de la tournée cloud (une seule synchronisation de dossier pour photos et pictos, rotation de la relecture, état des routines) et ce relevé.
- Rien réparé, rien annulé.

## Gate du 2026-11-17

- `testDebugUnitTest` (16 s) et `lintDebug` (25 s), verts. Working copy propre, aucun schéma Room neuf.
- Part : 9 commits importés de la tournée cloud (cache des pictos téléchargés borné comme celui des photos TODO-39, paramètre mort de `NameBadge` retiré, TODO-49 au TODO, tri du chantier, état des routines) et ce relevé.
- Rien réparé, rien annulé.

## Gate du 2026-11-16

- `testDebugUnitTest` (30 s) et `lintDebug` (28 s), verts. Working copy propre, aucun schéma Room neuf.
- Part : 9 commits importés de la tournée cloud (une seule lecture bornée d'un flux TODO-47, une seule coupe de texte qui ne casse pas un emoji TODO-46, taille des dossiers lue dans l'état, doc à jour, relevé des dépendances, constats au TODO) et ce relevé.
- Rien réparé, rien annulé.

## Gate du 2026-11-15

- `testDebugUnitTest` (27 s) et `lintDebug` (27 s), verts. Working copy propre, aucun schéma Room neuf.
- Part : 16 commits importés de la tournée cloud (double appui qui n'ouvre plus deux sélecteurs de sauvegarde TODO-41, boutons rendus dès la fin d'édition TODO-42, écrans d'une copie abîmée renumérotés TODO-45, modale d'utilisateur qui défile clavier ouvert, confirmation d'installation fermée quand la mise à jour n'est plus prête, trois doublons ramenés à une source, imports morts, constats au TODO) et ce relevé.
- Rien réparé, rien annulé.

## Gate du 2026-11-13

- `testDebugUnitTest` (20 s) et `lintDebug` (26 s), verts. Working copy propre, aucun schéma Room neuf.
- Part : 16 commits importés de la tournée cloud (migration 3 vers 4 qui garde ses ids d'accueil, arrêt du moteur de voix qui ne plante plus, voix locale en code ISO 3 reconnue, nombre en fin de case gardé dans la conjugaison, drapeau nul qui n'écarte que son picto, « Code oublié ? » vide qui ne referme plus le contrôle, code mort retiré TODO-32/33/38, constats au TODO) et ce relevé.
- Rien réparé, rien annulé.

## Gate du 2026-11-12

- `testDebugUnitTest` (21 s) et `lintDebug` (25 s), verts. Working copy propre, aucun schéma Room neuf.
- Part : 9 commits importés de la tournée cloud (coupe du texte dit testée TODO-31, aller-retour du mot gardé TODO-34, paramètre inutilisé retiré, prénom d'enfant et adresses personnelles retirés des docs, constats de relecture au TODO) et ce relevé.
- Rien réparé, rien annulé.

## Gate du 2026-11-11

- `testDebugUnitTest` (19 s) et `lintDebug` (28 s), verts. Working copy propre, aucun schéma Room neuf.
- Part : 20 commits importés de la tournée cloud (TalkBack et contacteur qui disent la phrase, image sans mémoire au décodage, récupération de Room sans effacement sans copie, case à l'id illisible remise en place, refus d'installation par Play, messages d'erreur typés, épinglage TODO-21, coupe sans moitié d'émoji TODO-23) et ce relevé.
- Rien réparé, rien annulé.

## Gate du 2026-11-10

- `testDebugUnitTest` (19 s) et `lintDebug` (26 s), verts. Working copy propre, aucun schéma Room neuf.
- Part : 13 commits importés de la tournée cloud (copie de secours et sauvegarde, photo validée pendant son décodage, écart du prénom dans la barre, base fermée pendant l'écriture d'une case, contrôle parental en grande police et code d'accompagnant, TODO-18 à TODO-23) et ce relevé.
- Rien réparé, rien annulé.

## Gate du 2026-11-09

- `testDebugUnitTest` (25 s) et `lintDebug` (28 s), verts. Working copy propre, aucun schéma Room neuf.
- Part : 12 commits importés de la tournée cloud (TalkBack sur la phrase à dire et sur la mise à jour dans les Réglages, un dialogue Play refusé ou qui ne s'ouvre pas, une sauvegarde pendant la perte de la base, la date d'une copie récupérée, docs et constats de la relecture au TODO, état de la tournée) et ce relevé.
- Rien réparé, rien annulé.
