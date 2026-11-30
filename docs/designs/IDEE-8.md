# IDEE-8 : signes de LSF comme image d'une case (étude préalable)

Source : `docs/TODO.md` § Idées, IDEE-8. Étude du 2026-11-30, par recherche web et appels directs aux API publiques (Wikimedia Commons, Global Symbols, ARASAAC). Rien n'est décidé : ce document dit ce qui existe, à quelles conditions, et ce qu'il faudrait trancher.

## 1. Réponse courte

**Aucune bibliothèque de signes LSF en images fixes n'est utilisable clé en main aujourd'hui.** Les grands dictionnaires LSF (Elix, Sématos, Spread the Sign) sont en vidéo et ne publient aucune licence de réutilisation. Ce qui est vraiment libre, ce sont environ **750 courtes vidéos de signes isolés sur Wikimedia Commons** (CC BY 3.0, CC0, CC BY-SA 4.0), qui couvrent **55 des 107 mots** du vocabulaire de base de Papotons. En tirer des images fixes est permis, mais demande un choix à la main de l'image de chaque signe, et une image fixe rend mal un signe, qui est un mouvement.

Ce qui marche dès maintenant, sans rien coder ni demander à personne : **la photo de case** (déjà livrée). L'adulte se photographie en train de faire le signe, ou photographie l'enfant : pas de licence, et c'est le signe que la famille utilise vraiment (les signes varient d'une région et d'une famille à l'autre).

## 2. Tableau comparatif

| Source | Langue | Forme | Taille | Licence | Embarquable dans Papotons | Accès | Recherche par mot français | Pour un enfant |
|---|---|---|---|---|---|---|---|---|
| ARASAAC, catalogue LSE | **LSE** (espagnole), pas LSF | photos et vidéos | ~4 100 termes (chiffre CATEDU, non confirmé) | CC BY-NC-SA 4.0 | oui en droit, mais mauvaise langue | site seulement : aucune route LSE dans la spec de l'API (`api.arasaac.org/arasaac_v1.json`) | non (espagnol) | hors sujet |
| Global Symbols | aucune | 37 jeux de symboles, **aucun jeu de signes** | | de CC BY-SA à CC BY-NC-ND selon le jeu | sans objet | API | | sans objet |
| Commons, vidéos de Laura Jauvert | LSF | vidéos WebM 1280 × 720, 1 à 5 s | 570 | **CC BY 3.0** (vérifié sur les 570) | **oui**, attribution | API MediaWiki, lot | oui : le nom du fichier est le mot | signeuse adulte, fond neutre ; image fixe à extraire |
| Commons, Lingua Libre (`fsl`) | LSF | vidéos WebM | 190 | **CC0** (184), CC BY-SA 4.0 (6) | **oui** | API MediaWiki, lot | oui (nom de fichier) | idem |
| Commons, Elix (Wikimédia France) | LSF | vidéos WebM 640 × 480, 2 à 7 s | 100 | **CC BY-SA 4.0** (accord VRTS de Signes de Sens) | oui, attribution et partage à l'identique des images tirées | API MediaWiki, lot | oui (nom de fichier) | bonne qualité |
| Commons, images fixes LSF | LSF | JPEG, quelques GIF | 98 fichiers, dont 29 de l'alphabet manuel | CC BY-SA 2.0 à 4.0, quelques domaine public | oui | API | | **pas de lexique** : alphabet, photos d'événements |
| Dico Elix (Signes de Sens) | LSF | vidéos (signe et définition) | ~27 900 signes | **non publiée** (hors les 100 de Commons) | non sans accord écrit | site, extension, appli ; ni API ni export | oui | bonne qualité, gratuit à consulter |
| Sématos | LSF (et LSE, LSC, DGS) | non confirmé | ~3 605 signes LSF (compendium de Hambourg) | **non publiée** (« © Sématos.eu ») | non sans accord écrit | site seulement | par traduction | inconnu |
| Spread the Sign | multilingue | vidéos | inconnue | © European Sign Language Centre | non | site | | |
| Ocelles (INSHEA) | LSF et français | plateforme vidéo et textes | inconnue | CC BY-SA 2.0 FR | pas de banque d'images | site | | |
| Makaton France (AAD) | signes issus de la LSF + pictos Makaton | dessins propriétaires | inconnue | propriétaire, accords au cas par cas | non (payant : invariant 1, zéro coût) | | | conçu pour la CAA |
| SignWriting (SignPuddle) | notation écrite des signes | SVG | LSF-CH seulement trouvée | inconnue pour la LSF | | | | **illisible pour un jeune enfant** |
| `parlr/lsf-data` (Hugging Face) | LSF | vidéos | ~1 140 | MIT sur le dépôt, **pas sur les vidéos** (reprises de lsf.education.fr et de YouTube) | non | lot | oui | |
| Corpus de recherche (Dicta-Sign, MEDIAPI-SKEL, LSF-ANIMAL, Rosetta-LSF) | LSF | vidéos, squelettes, capture de mouvement | | recherche seulement ou NC sans images | non | | | |
| Pisourd, IVT, INJS | LSF | livres, vidéos | | rien de publié en licence libre trouvé | non | | | |

Compatibilité des licences : les images ne sont pas du code. Elles s'agrègent à l'APK à côté du code GPL-3.0, comme les pictos ARASAAC (dont la clause NC n'est déjà pas compatible GPL). Ce qui compte est que chaque licence permette la redistribution dans une appli gratuite publiée, avec crédit : c'est le cas de CC0, CC BY 3.0 et CC BY-SA 4.0. Pour les images tirées des vidéos Elix (CC BY-SA 4.0), il faut les republier sous la même licence et dire qu'elles sont tirées des vidéos.

## 3. Applis de CAA qui affichent des signes

Aucune appli de CAA francophone trouvée n'affiche de signe LSF sur une case.

- **Makaton** (appli officielle, MyChoicePad 2) : symboles et vidéos Makaton, payants, Royaume-Uni (signes de la BSL). En France, des logiciels comme Pictalk Buddy ou MakaTexte intègrent les pictos Makaton par accord avec Makaton France.
- **Grid 3** : une grille communautaire « Makaton Dictionary », pas de fonction native.
- **Signalong Sign Studio** : signes de la BSL, gratuit, anglais.
- **Bébé Signe** : vidéos d'un signe par mot, signes québécois (LSQ), pas de la LSF.
- **Proloquo2Go, Mind Express (SymbolStix), Lemma, Cboard, CoughDrop** : aucun signe ; elles laissent prendre une photo personnelle, ce que les familles font pour les signes.
- **ARASAAC** lui-même : sur son site, un logo LSE à côté d'un mot ouvre la vidéo du signe ; rien de cela dans l'API ni dans les outils qui la consomment (AraWord, Pictotraductor).

## 4. Ce qu'il faudrait côté appli (sans coder)

- **Où chercher** : un second onglet « Signes LSF » dans `ui/edit/PictogramSearchDialog.kt`, à côté d'ARASAAC, qui filtre un index **embarqué** (mot vers image), sans réseau. Interroger Commons en direct demanderait d'élargir l'invariant 1 (seuls ARASAAC et Play) et de revoir la fiche « Sécurité des données » et le texte `search_privacy`.
- **Hors ligne** (invariant 2) : les images embarquées dans l'APK (environ 750 images WebP de 300 px, de l'ordre de 10 à 15 Mo) ou dans un pack Play Asset Delivery, générées par un outil `tools/lsf/` (extraction par ffmpeg d'une image choisie à la main par signe, index mot vers fichier), jamais éditées à la main, comme `tools/arasaac/`.
- **Modèle** : aujourd'hui une case porte `Picture.Pictogram(id: Long)` (ids ARASAAC) ou `Picture.Photo(fileName)`. Un signe a besoin de son propre espace d'identifiants : soit un `Picture.Sign`, avec une colonne Room (migration non destructive, invariant 4) et sa place dans l'export `.obz` ; soit, plus simple, une copie du signe choisi en photo de case, sans changement de schéma, au prix de la provenance de l'image.
- **Crédit** (comme l'invariant 5) : Réglages > À propos et fiche Play, à côté d'ARASAAC : « Signes LSF : Laura Jauvert (CC BY 3.0), Elix / Signes de Sens (CC BY-SA 4.0), Lingua Libre (CC0), via Wikimedia Commons ». La liste fichier par fichier (auteur, licence, lien) vit dans un fichier embarqué, générée par l'outil.
- **Image ou mouvement** : une image fixe d'un signe est souvent ambiguë. Les dictionnaires imprimés ajoutent des flèches (travail d'illustrateur). Une courte animation (WebP animé) garde le mouvement, mais c'est un nouveau type d'image dans la grille et la phrase.

## 5. Recommandation

1. **Maintenant, sans code** : dire dans l'aide (ou le texte de la photo de case) qu'on peut photographier le signe de l'adulte ou de l'enfant. Aucun risque de licence, signe exact de la famille.
2. **Ne pas construire de bibliothèque LSF tant que Franck n'a pas tranché** les questions ci-dessous. Si on la fait, la seule source utilisable sans demander est Commons (~750 signes, la moitié du vocabulaire de base), en pack embarqué, avec une image choisie à la main par signe.
3. **Écrire à Signes de Sens (Elix)** : c'est le seul fonds LSF de taille sérieuse (~27 900 signes), et l'association a déjà versé des vidéos sous CC BY-SA. Une autorisation (ou un versement de plus de vidéos sur Commons) changerait l'échelle de l'idée.

## 6. Questions

### À Franck

1. La photo de l'adulte qui signe suffit-elle pour l'instant (avec une ligne d'aide), en gardant la bibliothèque pour plus tard ?
2. Pour une bibliothèque : image fixe (choisie à la main, ambiguë pour certains signes) ou courte animation (nouveau type d'image) ?
3. Embarqué seulement (APK plus lourd de 10 à 15 Mo, ou pack Play), ou élargir l'invariant 1 à Wikimedia Commons ?
4. Qui choisit l'image de chacun des ~750 signes (une demi-journée à une journée de tri), et qui vérifie que chaque signe est bien celui qu'on attend d'un enfant ?
5. Des signeurs adultes, filmés de face : est-ce acceptable pour la cible (jeunes enfants) ?
6. Faut-il écrire à Signes de Sens et à Sématos (le message part de toi) ?

### Aux ayants droit

- **Signes de Sens (Elix)** : peut-on tirer des images fixes de vos vidéos et les embarquer dans une appli de CAA gratuite, non commerciale, hors ligne ? Avec quel crédit ? Avez-vous des dessins ou des photos de signes ? Accepteriez-vous de verser d'autres vidéos sur Commons, en priorité un vocabulaire de base de CAA (liste fournie) ?
- **Sématos** (`contact@sematos.eu`) : sous quelle forme sont vos signes LSF (dessins ?), sous quelle licence, et un usage dans une appli gratuite est-il possible ?
- **Laura Jauvert** : rien à demander (CC BY 3.0), mais un message de courtoisie, et le crédit qu'elle souhaite voir.
- **Makaton France** : seulement par curiosité ; une licence payante est exclue par l'invariant 1.

## 7. Sources

- Wikimedia Commons, catégories [Videos of French Sign Language](https://commons.wikimedia.org/wiki/Category:Videos_of_French_Sign_Language), [Vidéos LSF par Laura Jauvert](https://commons.wikimedia.org/wiki/Category:Vid%C3%A9os_LSF_par_Laura_Jauvert), [Files supported by Wikimedia France - Elix](https://commons.wikimedia.org/wiki/Category:Files_supported_by_Wikimedia_France_-_Elix), [Lingua Libre pronunciation-fsl](https://commons.wikimedia.org/wiki/Category:Lingua_Libre_pronunciation-fsl), [French Sign Language](https://commons.wikimedia.org/wiki/Category:French_Sign_Language) : comptes et licences relevés par l'API MediaWiki le 2026-11-30. Exemple Elix : [Bonjour](https://commons.wikimedia.org/wiki/File:Bonjour_Nm_1_1_1_-_Elix.webm).
- Couverture du vocabulaire de base : noms de fichiers des trois catégories de vidéos (753 mots distincts) comparés aux libellés de `app/src/main/res/values/strings_vocabulary.xml`.
- Wikimédia France, [groupe de travail LSF](https://meta.wikimedia.org/wiki/Wikimedia_France/Groupes_de_travail/Groupes_th%C3%A9matiques/Langues/LSF) (engagement de Signes de Sens) ; [SignIt](https://meta.wikimedia.org/wiki/SignIt).
- [Dico Elix](https://dico.elix-lsf.fr) ; [Carenews](https://www.carenews.com/fr/news/elix-le-dictionnaire-de-francais-en-langue-des-signes-francaise-lsf-lance-une-nouvelle) ; [handicap.fr](https://informations.handicap.fr/v-dico-vivant-traduit-francais-en-langue-des-signes-13286.php).
- Sign Language Dataset Compendium (Hambourg) : [Sématos](https://www.sign-lang.uni-hamburg.de/lr/compendium/lex/sematos.html), [Elix](https://www.sign-lang.uni-hamburg.de/lr/compendium/lex/elix.html), [Ocelles](https://www.sign-lang.uni-hamburg.de/lr/compendium/lex/ocelles.html), [MEDIAPI-SKEL](https://www.sign-lang.uni-hamburg.de/lr/compendium/corpus/mediapiskel.html), [Dicta-Sign](https://www.sign-lang.uni-hamburg.de/lr/compendium/corpus/dictasign.html), [LSF](https://www.sign-lang.uni-hamburg.de/lr/compendium/language/fra.html).
- [Sématos](https://sematos.eu) ; [Spread the Sign](https://www.spreadthesign.com) ; [SignPuddle](https://www.signbank.org/signpuddle/) ; [Makaton France](https://makaton.fr).
- Global Symbols, [liste des jeux](https://globalsymbols.com/api/v1/symbolsets) (37 jeux, licences).
- ARASAAC : [spec de l'API](https://api.arasaac.org/arasaac_v1.json) ; [catalogue LSE](https://arasaac.org/lse/search) ; [EPALE](https://epale.ec.europa.eu/es/resource-centre/content/arasaac-portal-aragones-de-la-comunicacion-aumentativa-y-alternativa) ; [CATEDU](https://libros.catedu.es/books/tratamiento-digital-de-la-imagen-para-la-ensenanza/page/u5-arasaac/export/pdf).
- [LSF_data (Hugging Face)](https://huggingface.co/datasets/Langue-des-signes-francaise/LSF_data).
- Applis : [Makaton App](https://help.makaton.org/support/solutions/articles/77000596971-what-is-the-makaton-app-) ; [MyChoicePad 2](https://apps.apple.com/ci/app/mychoicepad-2/id1512364288) ; [grille Makaton de Grid 3](https://grids.sensorysoftware.com/no/87f837ae-5131-4f62-8779-de42bbc3534c/b54c6e45-fb7a-4491-8292-63e8cb944797) ; [Sign Studio](https://apps.apple.com/se/app/sign-studio/id1399023822) ; [Bébé Signe](https://apps.apple.com/us/app/id1147608979) ; [Proloquo2Go](https://apps.apple.com/gb/app/proloquo2go-aac/id308368164) ; [Mind Express](https://mindexpress.jabbla.com/fr/?p=18418) ; [Lemma](https://apps.apple.com/fr/app/lemma/id6469644759) ; [Cboard](https://github.com/cboard-org/cboard).
