# Grammaire française : la suite d'IDEE-1

État : **G1 codée** (2026-12-03 ; restent l'oracle LanguageTool et l'écoute sur la tablette) ; le reste est un plan (2026-11-30, revu le même jour contre le code). La première tranche (page des formes d'un verbe, appui long) est livrée : `IDEE-1.md`. Ce plan découpe le reste en tranches livrables seules, dans l'ordre recommandé. Il accompagne le vocabulaire étendu (`MVP-12.md`) : plus de mots, ce sont aussi des articles, des prépositions, des possessifs et des centaines de noms à accorder.

## Ce qui existe

- `grammar/Elision.kt` : modèle de la phrase (`SentenceWord`, `SentenceToken`, `sentenceTokens`, `sentenceText`), détection des questions (`isQuestion`, lue aussi par la voix). « je » devient « j' » devant un verbe conjugué à voyelle (ou en h pour une forme de la page des formes). Rien d'autre ne s'élide. `VOWELS` compte `y` comme une voyelle.
- `grammar/Conjugation.kt` (table), `grammar/Conjugations.kt` (chargement) et `assets/conjugations.tsv` (122 verbes, générés par verbecc) : cinq temps, six personnes, passé composé au masculin. Ni pronominaux ni impersonnels : le générateur refuse un infinitif à espace, et `parse` écarte une ligne à forme vide.
- `SentenceWord.isConjugated` : posé pour une forme de la page, pas pour l'infinitif du coin (`BoardViewModel.onVerbFormClick`).
- Principe tenu depuis MVP-2 : **la voix dit ce que la barre affiche** ; une transformation n'invente jamais un mot, elle ne change que la forme d'un mot touché.

## Où vit le code

Toute la grammaire dans le paquet `grammar/`, à plat (comme `speech/`) : règles pures (élision, conjugaison, accords, formes des mots, la fonction qui calcule la phrase), chargement des tables et son module Hilt, page des formes. Le reste de l'appli n'y entre que par le modèle de la phrase et sa fonction de calcul, la table et la page. Tests dans le paquet `grammar/` de `test/`. Outils dans `tools/grammar/` (générateurs, listes d'entrée, oracle). Les assets restent dans `assets/`, Android l'impose.

## Ordre recommandé

| Tranche | Quoi | Quand |
|---|---|---|
| G1 | Élisions, contractions et formes de liaison dans la phrase | codée le 2026-12-03 (oracle et écoute à faire) |
| G6a | Verbes impersonnels (falloir, pleuvoir) | avant le lot 1 (« faut » y entre) |
| G4a | Pas de page des formes sur une locution négative | n'importe quand, avant G3 |
| G3 | Accorder le verbe au sujet (option) | pendant le test fermé |
| G2 | Formes des noms et des qualificatifs (appui long) | pendant le test fermé |
| G5 | Accords en genre : participe avec être, qualificatif après être | après G2 et G3 |
| G6b | Verbes pronominaux | après G5 |
| G7 | Ergonomie de l'appui long, page des formes en grandes cases | selon les retours du test fermé |

## Chaîne de calcul de la phrase

Une seule fonction pure du domaine calcule les mots affichés et dits, dans cet ordre : **accord au sujet (G3, si l'option est active), puis élisions et contractions (G1)**. Le ViewModel l'appelle dans son `combine` avec trois entrées en flux : les mots touchés, la table de conjugaison (un `StateFlow`, chargée en asynchrone) et le réglage de l'utilisateur. Une phrase restaurée après la mort du processus s'accorde donc dès que la table est chargée. Au toucher d'un mot, la voix dit la forme calculée de ce mot, pas son libellé brut.

## G1 : élisions, contractions et formes de liaison

Le lot 1 apporte le, la, les, un, une, de, à, mon, ma, mes, « parce que » : sans G1, la barre dirait « le eau », « à le parc », « ma école ».

- **Début vocalique** : voyelle ou h muet. `y` suivi d'une voyelle compte comme une consonne (« le yaourt », « le yoyo ») ; « y » seul reste une voyelle (« n'y », « j'y »). Exceptions qui ne lient pas : onze, onzième, oui, ouistiti. Les h aspirés (haricot, hibou, hamster, héros, hache, haut, honte, huit, hurler, hockey…) sont dans **une seule liste**, que la règle de « je » lit aussi (elle tient aujourd'hui tout h pour muet).
- **Élision** devant un début vocalique : le, la → l' ; de → d' ; ne → n' ; que → qu' ; me, te, se → m', t', s' ; si devant il, ils → s'. Le dernier mot d'une case de plusieurs mots s'élide aussi : « parce que » « il » → « parce qu'il ». « je » s'élide en plus devant « en » et « y » (« j'en veux », « j'y vais »).
- **Contractions** : à le → au, à les → aux, de le → du, de les → des, sauf si le mot suivant est un verbe (« à le faire », « de les voir » restent). L'élision passe d'abord : « à le arbre » → « à l'arbre ».
- **Formes de liaison** : ma, ta, sa → mon, ton, son devant un début vocalique (« mon école ») ; ce → cet (« cet avion »).
- **Qui change** : seulement un mot des catégories mots-outils, pronoms ou négation. Une case « la » rangée en nom (la note de musique) ne bouge pas.
- La capitale du premier mot reste (« Au parc », « L'eau »). L'apostrophe typographique tapée par l'adulte (’) vaut l'apostrophe droite.
- Un mot fusionné garde les images de chaque case touchée (comme « j'ai ») ; « Effacer le dernier mot » retire toujours le dernier mot touché.
- Fichiers : `grammar/Elision.kt` et ses tests ; `ConjugationTableTest` lit la liste des h aspirés au lieu de figer « tout h est muet ».

### Plan d'implémentation de G1 (2026-12-03)

- **Contrat** : `sentenceTokens` garde sa signature ; ses deux appelants (`BoardViewModel` : la barre, l. 304, et la phrase dite, l. 494) reçoivent les nouvelles formes sans changer. Chaque mot touché se dit encore tel quel au toucher, comme « je » aujourd'hui ; la phrase entière se dit comme la barre l'affiche.
- **Une passe, de gauche à droite**, avec deux mots d'avance. Pour chaque mot, dans l'ordre : contraction avec le suivant, élision dans le suivant, forme de liaison, sinon tel quel. Un mot élidé (« qu' ») attend le mot suivant, calculé d'abord, et s'y colle : « parce que » « à » « le » « parc » → « parce qu'au parc » (« à » commence par une voyelle et se contracte).
- **La queue d'une case** : la règle lit le dernier mot du libellé, après sa dernière apostrophe droite ou typographique : « que » de « parce que », « de » de « à côté de », « à » de « jusqu’à » (« jusqu’à » « le » → « jusqu’au »). C'est là que l'apostrophe typographique compte. Le mot suivant se lit entier pour « je » devant « en » ou « y » et pour « si » devant « il » ou « ils » : « je » « en colère » reste.
- **Son voyelle** : `startsWithVowelSound` (interne, lue par les tests) sur le premier mot du suivant ; la liste `CONSONANT_SOUND_STARTS` (débuts de mot : h aspirés, plus « onz » et « oui ») est la seule liste, lue aussi par la règle de « je » pour une forme de la page (« je » « hurle » reste). Débuts choisis pour ne prendre aucun mot à h muet (« héros » laisse « héroïne », pas de « hall » qui prendrait « hallucination »).
- **« ce »** : ajout au plan. Devant un verbe conjugué à son voyelle il s'élide (« ce » « est » → « c'est »), devant un nom ou un qualificatif il devient « cet » ; devant un infinitif ou un mot tapé, il reste (ni « c'aller » ni « cet est »).
- **Catégories** : seul un mot de `PEOPLE`, `LITTLE_WORD` ou `NEGATION` change (les deux mots pour une contraction). « je » garde sa règle d'aujourd'hui, sans condition de catégorie, mais se lit lui aussi en queue de case (« moi je » « ai » → « moi j'ai »). Un mot tapé au clavier (sans catégorie) ne change pas.
- **Casse** : l'élision retire la dernière lettre (« Que » → « Qu' ») ; une contraction ou une liaison reprend la capitale de la queue (« À » « le » → « Au »).
- **Invariants** : 1 et 2, rien en réseau ; 3, aucune grille touchée ; 4, ni stockage ni `SavedWord` (le message garde les mots touchés).
- **Observabilité** : fonction pure, aucune entrée ni sortie, rien qui puisse échouer à l'exécution. Le défaut possible est une règle fausse, attrapée par les tests ; le test du vocabulaire de base oblige à classer chaque mot en h ou en y ajouté.
- **Envisagé et écarté** : un type de règle par transformation (interface, liste de règles) : quatre cas fixes, une passe suffit ; un nouveau fichier : `Elision.kt` reste le modèle de la phrase et grossit d'une centaine de lignes ; mots entiers au lieu de débuts pour les h aspirés : « hiboux », « hurlons » demanderaient chaque forme ; élider « je » devant un verbe de la grille à h muet : hors de G1, la grille ne sait pas si sa forme est conjuguée. **Reporté** : l'oracle LanguageTool (aucun serveur local au poste, ni script ni test producteur écrits) ; l'écoute de « l'eau », « s'il » sur la tablette.
- **Revue du plan** (niveau standard, relue contre le code) : appelants de `sentenceTokens` et `sentenceText` (ViewModel, `MessageBar`) ; catégories du lot 1 dans `MVP-12.md` (pronoms en colonne 0, petits mots en colonne 4) ; seuls mots du vocabulaire de base en h ou y : « hôpital », « yaourt » ; seuls verbes de la table en h : habiter, habiller ; `isConjugated` posé par `onVerbFormClick`.
- **Tests** (`ElisionTest`, `ConjugationTableTest`) : la liste du plan de test ci-dessous, plus « jusqu’à » « le » « parc », « ce » « avion », « ce » « est », « je » « en colère », « je » « hurle » pris dans la page, images gardées d'une contraction, capitales. `ConjugationTableTest` : chaque verbe de la table en h classé, et chacune de ses formes simples avec lui (un début trop étroit pour « hurler » rougit).

## G6a : verbes impersonnels

« faut » entre au lot 1, et un test exige que chaque verbe du vocabulaire de base soit dans la table. Le générateur accepte une liste fermée d'impersonnels (falloir, pleuvoir) dont seules les formes de « il » sont remplies ; `parse` accepte des formes vides pour ces lignes seulement (format inchangé, nombre de colonnes compris) ; la page des formes montre la ligne « il », les autres cases restent vides et inertes, à leur place.

## G4a : locution négative sans page des formes

Une case « veux pas » ouvre aujourd'hui une page qui donnerait « ai voulu pas ». Un prédicat à part, « a une page des formes », regarde les **mots entiers** du libellé : pas, plus, jamais, rien. Il est appelé par l'appui long du ViewModel et par la grille (geste et annonce TalkBack). `formsOf` ne change pas, pour que G3 retrouve toujours le verbe de « veux pas ». « passer » et « repas » gardent leur page.

## G3 : accorder le verbe au sujet

Tranché le 2026-11-07 : une option, désactivée par défaut ; la page des formes reste.

- **Réglage par utilisateur**, comme « Protéger la sortie de l'appli » : une colonne de `profiles` (migration Room par ajout, numérotée après celle de MVP-12), une clé dans le `.obz`, lue aussi par la récupération d'une copie abîmée. Sujet sensible au sens de l'invariant 4 : `MigrationTest` et `BackupArchiveTest` en plus.
- **Quel verbe** : le premier verbe de la proposition (la phrase, ou ce qui suit « et », « mais », « parce que »). Les verbes suivants restent tels que touchés : « il » « veux » « manger » → « il veut manger » ; « je » « veux » « maman » « manger » reste tel quel.
- **Quel sujet** : en partant du verbe vers la gauche, on saute « ne » et les pronoms compléments (me, te, se, le, la, les, lui, nous, vous, leur, en, y). Le premier autre mot rencontré est le sujet s'il est dans la liste fermée (je, tu, il, elle, on, nous, vous, ils, elles) ou une personne au singulier (maman, un prénom). S'il n'y a rien avant, le premier « nous » ou « vous » sauté est le sujet. « je vous aime » reste juste, « nous lui parle » → « nous lui parlons ».
- **Pas d'accord** : sujet moi, toi, eux, un possessif ou un nom au pluriel (fini en -s ou -x, ou précédé de les, mes, des) ; deux personnes liées par « et » (« maman et papa ») ; verbe hors de la table ; mot pris dans la page des formes.
- **Quelle forme** : on garde le temps de la forme touchée et on ne change que la personne (« il » « voulais » → « il voulait »). Un infinitif touché sur la grille, premier verbe après son sujet, passe au présent (« je » « manger » → « je mange ») : c'est le cas que l'option sert.
- **Marques** : la forme produite est marquée conjuguée (pour l'élision : « je » « ouvrir » → « j'ouvre »). Une nouvelle marque « prise dans la page » couvre aussi l'infinitif du coin, que G3 ne touche jamais. Le champ sauvé de `SavedWord` qui change de nom se relit à faux, sans plantage.
- Journal : dans le ViewModel, une fois par mot ajouté (le domaine reste pur), jamais un libellé.

## G2 : formes des noms et des qualificatifs

- **Appui long** sur un nom, un qualificatif ou une personne hors pronoms (copain, copine…) : une page à quatre cases fixes, masculin et féminin, singulier et pluriel (« petit, petite, petits, petites » ; « pomme » : cases féminines « pomme, pommes », cases masculines vides). Une forme absente laisse sa case vide et inerte, à sa place. Un mot invariable (« en colère ») n'ouvre rien. Recherche par le libellé entier (« petit pois » ne prend pas « petit »).
- **Table générée** : `tools/grammar/generate_word_forms.py` lit Lexique 3.83 au poste (version et empreinte du fichier fixées dans le script ; Lexique lui-même n'est pas commité) et écrit `assets/word_forms.tsv` (lemme, catégorie, quatre formes), pour les mots du vocabulaire de base et les plus fréquents (seuil à régler pour rester sous 1 Mo). Un mot épicène (genre vide dans Lexique : triste, enfant) remplit les deux genres. Le script ne s'arrête que sur un mot du vocabulaire absent de Lexique. Un fichier d'exclusions relu à la main écarte les formes malvenues (« chatte ») ; tu relis la table générée, comme les planches de pictos.
- **Licence** : Lexique est annoncé sous CC BY-SA 4.0 sur lexique.org (lu par la relecture du 2026-11-30), licence déclarée compatible dans un seul sens avec la GPL v3 : crédit dans À propos, avec la mention « table modifiée ».
- **Fichiers touchés** : la grille (`CommunicationGrid` : appui long réservé aux verbes, annonce « voir les formes du verbe »), `BoardViewModel` (appui long, marque des formes), `VerbFormsGrid` (couleur fixée à celle des verbes) qui devient une page de formes générique, `SavedWord`, et `VerbFormsScreenTest` qui affirme aujourd'hui qu'un nom n'a pas d'appui long.

## G5 : accords en genre

- **Genre de « je »** : réglage dans la fiche de l'utilisateur, masculin par défaut ou féminin (même forme de stockage que G3, sa propre migration). « tu » reste au masculin (l'interlocuteur est inconnu).
- **Participe passé avec être** : la liste des verbes vient de la table (passé composé en suis, es, est, sommes, êtes, sont), jamais écrite à la main. L'accord suit une règle (+e, +s, +es, s final gardé : « assis ») et n'ajoute aucune colonne à la table. La page des formes accorde la ligne « je » au genre de l'utilisateur. Avec G3 actif, le sujet accorde aussi le participe d'une forme prise dans la page, seule retouche permise sur une telle forme (ni la personne ni le temps) : « elle » « suis allé » n'existe pas, mais « elle » « est allé » → « elle est allée ».
- **Qualificatif après être** (G3 actif, mot dans la table de G2) : « elle » « est » « petit » → « elle est petite » ; « je » « suis » « content » chez une utilisatrice → « je suis contente » ; nous, vous, ils → masculin pluriel, elles → féminin pluriel.

## G6b : verbes pronominaux

`verbs.txt` accepte « se laver » ; le générateur lève son refus des infinitifs à espace pour ce cas, et la recherche par le libellé ne prend plus « se » pour le verbe. La page montre « me lave, te laves, se lave… », avec l'élision (« m'habille ») et le passé composé avec être (« me suis lavé »).

## G7 : ergonomie de l'appui long

À trancher sur les retours du test fermé : délai réglable ou appui long désactivable par utilisateur ; repère sur les cases qui ont des formes ; page des formes pour les grandes cases (3 × 4 : un temps par page, le temps choisi sur la première ligne).

## Invariants

- **1** : verbecc et Lexique ne servent qu'au poste ; l'appli lit des tables embarquées.
- **2** : tout est hors ligne.
- **3** : aucune grille ne bouge ; chaque page de formes a une disposition fixe, une forme absente garde sa place.
- **4** : G1, G4a, G6a et G2 ne touchent pas au stockage. G3 et G5 ajoutent chacun une colonne à `profiles` (migration par ajout), portée par le `.obz` et la récupération.

## Observabilité

- Table absente ou illisible : `Log.e`, la page ne s'ouvre pas, l'appui long parle (comme aujourd'hui pour les verbes) ; un test JVM sur le vrai fichier l'attrape avant toute livraison.
- G3 sans verbe retrouvé ou sans sujet : le mot reste tel que touché, `Log.i` dans le ViewModel une fois par mot ajouté, avec le nombre de mots, jamais un libellé.
- Générateurs : un mot attendu absent arrête le script en le nommant, sans fichier à moitié écrit.

## Envisagé et écarté

- **Moteur de règles complet ou correcteur embarqué** (LanguageTool et consorts) : trop lourd pour une tablette d'entrée de gamme, et ses erreurs seraient dites à voix haute. Il ne sait pas non plus ce que la phrase ne dit pas (le genre de l'utilisatrice). Des tables générées et des règles courtes, testées une à une ; LanguageTool sert d'oracle au poste.
- **Correction par une API en ligne** (API publique de LanguageTool, offre gratuite d'un modèle de langue) : enverrait ce que dit l'enfant à un tiers (invariant 1), ne dispense pas de la version hors ligne (invariant 2), corrige la barre avec un temps de retard ; les offres gratuites de modèles de langue gardent les textes pour s'entraîner, et une clé embarquée dans l'APK se vole.
- **Correcteur orthographique de l'appareil** (`SpellCheckerSession`) : corrige mot à mot, et « le », « eau », « veux » sont des mots justes ; le signalement de grammaire (Android 12 et plus) dépend du clavier installé, donc change d'un appareil à l'autre.
- **Réalisateurs de texte** (SimpleNLG-EnFr, JSrealB) : demandent une phrase déjà analysée (sujet, temps), justement la partie difficile.
- **« ne » ajouté automatiquement** : la voix parle un français oral (« je veux pas ») ; à reprendre si les orthophonistes le demandent.
- **Placer la négation et les adverbes dans un temps composé** (« ai pas voulu », « ai bien mangé ») : pas avant G3 vu à l'usage.
- **Accord de l'article avec le nom** (« un pomme » → « une pomme ») : demande le genre de G2 ; à reprendre après G2.
- **bel, nouvel, vieil** : rares chez un enfant.
- **Corriger toute la phrase** (ordre des mots, accords lointains) : on ne transforme que des voisins proches, prévisibles pour l'enfant.
- **Formes des noms écrites à la main dans le vocabulaire** : elles ne couvriraient pas les mots ajoutés par l'adulte. Repli si Lexique déçoit.
- **Lemme stocké sur la case** : toujours écarté (IDEE-1) tant qu'aucune ambiguïté réelle ne gêne ; la recherche ne vise que les cases de la bonne catégorie.

## Prérequis de données

- Sortie de verbecc 2.0.3 pour falloir, pleuvoir (G6a) et « se laver » (G6b) : à essayer dans le venv (non vérifié).
- Lemmatisation des féminins dans Lexique (chatte, maîtresse) : à regarder avant G2.
- Catégories du lot 1 (mon, ma, lui, eux, « c'est ») : fixées par MVP-12, G1 et G3 en dépendent.
- Rendu de « l'eau », « s'il », « qu'il » par les voix de l'appareil : à écouter sur la tablette avec G1.

## Plan de test (JVM, données asymétriques)

- G1 : « la » « eau » → « l'eau » ; « le » « hôpital » → « l'hôpital » ; « le » « hibou » inchangé ; « le » « yaourt » inchangé, « de » « le » « yaourt » → « du yaourt » ; « ne » « y » → « n'y » ; « le » « onze » inchangé ; « à » « le » « parc » → « au parc » ; « à » « le » « arbre » → « à l'arbre » ; « à » « le » « faire » inchangé ; « de » « les » « chats » → « des chats » ; « ma » « école » → « mon école » ; « parce que » « il » → « parce qu'il » ; « si » « il » → « s'il », « si » « elle » inchangé ; « je » « en » → « j'en » ; « la » rangée en nom devant « eau » inchangée ; capitale gardée ; apostrophe typographique ; images gardées ; chaque mot en h du vocabulaire de base classé.
- G6a : « falloir » dans la table, ligne « il » seule remplie, aucune ligne écartée ; « faut » retrouve falloir.
- G4a : « veux pas » : pas de page, pas d'annonce d'appui long ; « passer » garde sa page.
- G3 : option coupée : rien ne change ; « maman » « veux » → « maman veut » ; « il » « ne » « veux » → « il ne veut » ; « je » « vous » « aime » inchangé ; « il » « nous » « aide » inchangé ; « tu » « lui » « dis » inchangé ; « nous » « lui » « parle » → « nous lui parlons » ; « maman » « et » « papa » « veux » inchangé ; « eux » « veux » inchangé ; « il » « voulais » → « il voulait » ; « je » « ouvrir » → « j'ouvre » ; « je » « veux » « maman » « manger » inchangé ; infinitif du coin inchangé ; phrase restaurée puis table chargée : l'accord apparaît.
- G2 : « petit » → quatre formes ; « pomme » : cases masculines vides ; « triste » : les deux genres ; « en colère » : pas de page ; « petit pois » ne prend pas « petit » ; vrai fichier lu sans ligne écartée.
- G5 : page d'« aller » chez une utilisatrice : ligne « je », passé composé → « suis allée » ; témoin avec avoir : « ai mangé » inchangé ; « elle » « est » « petit » → « elle est petite » ; « je » « suis » « content » chez une utilisatrice → « contente ».
- G6b : « se laver », je, présent → « me lave » ; « s'habiller », je → « m'habille ».

## Oracle LanguageTool (au poste)

Nos tests disent ce qu'on a pensé à vérifier ; LanguageTool (LGPL) cherche ce qu'on a oublié. Essayé sur son API publique le 2026-12-01 : il relève « le eau », « à le », « de le », « ma école », « que il », « il veux », « maman veux », « je manger », « elle est petit », « elle est allé ». Sa première suggestion se trompe parfois (« nous lui parle » → « parlions » avant « parlons ») : c'est un signal, pas une réponse.

- **Sens unique** : on lui soumet **notre sortie**, jamais l'entrée. Une phrase qu'il signale est un défaut possible de nos règles, relu à la main.
- **Production des phrases** : un test JVM, ignoré par défaut et lancé à la main, combine les mots du vocabulaire de base (sujet, verbe, mots-outils, noms, qualificatifs) et écrit dans `build/` un TSV « mots touchés → phrase calculée » par la fonction du domaine.
- **Vérification** : `tools/grammar/languagetool_oracle.py` envoie chaque phrase à un serveur LanguageTool **local** (version fixée dans le script, installé hors du dépôt), jamais à l'API publique (quota, et rien ne sort du poste). Il écarte les règles hors sujet (majuscule en début de phrase, point final) et les faux positifs relus, listés dans un fichier d'exclusions versionné, puis imprime le reste.
- **Quand** : avant de livrer G1, G3 et G5, puis à chaque ajout au vocabulaire. Ni gate ni CI : une aide à la relecture.
- **Invariants 1 et 2** : l'appli n'embarque rien et n'ouvre aucune connexion.
