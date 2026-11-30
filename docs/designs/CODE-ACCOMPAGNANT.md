# Code d'accompagnant de 4 à 10 caractères

Demande de Franck (2026-11-30) : « Le code pour les accompagnants peut avoir entre 4 et 10 caractères, pas seulement des chiffres. Il ne faut pas que le placeholder du champ texte dise le nombre de caractères. »

Révise la décision du 2026-11-07 (profils : « un code à 4 chiffres ») et `PROFILS.md` § B.

## 1. Contrat et fichiers touchés

**Règle du code** (une seule source : `data/caregiver/CaregiverCode.kt`)

- Le code est d'abord normalisé par une seule fonction, `normalizedCaregiverCode` : blancs du début et de la fin retirés (`trim` de Kotlin : espace, tabulation, espace insécable au bord), puis forme Unicode NFC (un « é » composé ou décomposé donne le même code). Elle est appelée DANS `isValidCaregiverCode`, `hash` et `matches` ; l'UI passe toujours le code brut.
- Après normalisation : 4 à 10 caractères (`CAREGIVER_CODE_MIN_LENGTH`, `CAREGIVER_CODE_MAX_LENGTH`), comptés en `Char` : les paires de substitution étant refusées, un `Char` est un caractère.
- Acceptés : lettres de toute écriture (accents compris, `isLetter`), chiffres `0` à `9` seulement (pas les chiffres pleine chasse ni arabes-indiens, qui se confondraient à l'œil avec eux), espace à l'intérieur, ponctuation (`. , ; : ! ? ' " - _ ( ) [ ] { } « » …`), symboles mathématiques, monétaires et modificateurs (`+ = < > | ~ € $ £ ^ \``), et les symboles et nombres de Latin-1 que portent les claviers français (`° ² © ®`).
- Refusés : emoji (paires de substitution, sélecteurs de variante, liant ZWJ), autres symboles et nombres hors Latin-1 (`☺ ♥ ★ ™ ✓ ⅓`, catégorie où vivent les emoji du plan de base : pas de liste fiable des emoji en API 26), caractères de contrôle ou invisibles à l'intérieur (tabulation, espace insécable, trait d'union conditionnel), toute marque combinante après NFC (les voyelles de la devanagari ou du thaï avec : appli française, et la longueur reste lisible). Assumé : les remplissages hangul (`Lo`, invisibles) passent sous « lettres » ; personne ne les tape.
- Casse respectée (`Abcd` ≠ `abcd`), comme un mot de passe : le clavier `Password` ne met pas de majuscule d'office.

Pourquoi : le code se retape sur un clavier de tablette, souvent sous le regard de l'enfant. Un emoji n'a pas de forme unique (teintes, sélecteurs, claviers qui diffèrent) et un caractère invisible ne se retape pas. Un espace au bord est invisible dans un champ masqué : le retirer partout (création ET contrôle) évite un code qui ne se retrouve jamais. La casse reste : c'est l'usage d'un mot de passe, et « Code oublié ? » rattrape une erreur.

**Vérification sans la règle des caractères.** `matches` normalise, vérifie seulement la longueur (bon marché, stable), puis compare le haché. La règle des caractères (catégories Unicode, qui peuvent bouger avec la version d'Android) ne sert qu'à la création : un code accepté hier reste vérifiable demain. `hash` (écriture) exige un code valide ; une dérivation interne sans `require` sert aux deux.

**Stockage inchangé.** PBKDF2WithHmacSHA256, 20 000 itérations, sel de 16 octets, comparaison `MessageDigest.isEqual` (temps constant), JSON `codeHash`/`codeSalt` en Base64. Le haché porte le code normalisé ; `"4721"` normalisé reste `"4721"`, mêmes octets UTF-8 : un code à 4 chiffres déjà enregistré se vérifie sans rien refaire. Aucun changement de format, donc pas de lecture d'un ancien format à garder ; le test l'épingle avec une empreinte calculée hors de l'appli (Python, `hashlib.pbkdf2_hmac`) et un JSON tel que l'écrit la version actuelle.

**Saisie**

- `CaregiverCodeField` (nouveau, remplace `CodeField`) pour tous les champs de code : création, modification, nouveau code de « Code oublié ? », contrôle. Clavier `KeyboardType.Password` (Gboard n'apprend pas le code et ne le montre pas dans sa barre de suggestions), masqué par défaut, bouton œil « Afficher le code » / « Masquer le code ». Aucun filtre ni troncature pendant la saisie : dans un champ masqué, un caractère retiré en silence ferait enregistrer un autre code que celui tapé.
- Autoremplissage : l'ancien champ évitait `NumberPassword`, que l'autoremplissage d'Android enregistrerait. Compose (1.12) déclare les champs texte au service d'autoremplissage ; `semantics { contentDataType = ContentDataType.None }` retire le champ de code (le code ne doit jamais être proposé à l'enregistrement, puis suggéré à l'enfant).
- `CodeField` ne sert plus qu'aux réponses de calcul (contrôle parental, multiplication) : renommé `AnswerField`, chiffres seulement, jamais masqué ; ses paramètres `maxLength` et `isSecret` disparaissent.

**Textes**

- Libellés sans longueur : « Code », « Nouveau code (vide : inchangé) », « Le même code, encore une fois ». Le conseil « Pas le code de votre carte bancaire ni de votre téléphone. » reste.
- Erreurs à la création seulement (création, modification, nouveau code) : « Le code fait de 4 à 10 caractères. » ; « Le code prend des lettres, des chiffres, des espaces, de la ponctuation et des signes comme + € #, mais ni emoji ni dessin. » ; « Les deux codes ne sont pas les mêmes. » (comparés après normalisation).
- Contrôle : « Valider » s'active dès qu'un caractère non blanc est tapé (plus « 4 chiffres ») ; un code mal formé est un mauvais code comme un autre (toast « Code incorrect », le contrôle se referme). Rien ne dit ni ne laisse deviner la longueur. Compromis assumé : un Entrée accidentel après une lettre referme le contrôle (l'ancienne garde « code incomplet » trahirait la longueur).
- Modification : « Nouveau code (vide : inchangé) » et sa confirmation blancs (pas seulement vides) gardent le code.

**Assumé** : les adultes qui ont un code à 4 chiffres tapent désormais sur un clavier texte (rangée de chiffres ou `?123`) ; une rétrogradation de l'appli rend un code à lettres invérifiable (« Code oublié ? » rattrape) ; « œil » ouvert, TalkBack lit le code, choix de l'adulte.

**Inchangé** : « Code oublié ? » (multiplication), repli par le calcul sans accompagnant, fermeture au premier mauvais code, rien de sauvé (`remember`).

**Fichiers** : `data/caregiver/CaregiverCode.kt`, `ui/edit/CaregiverGateDialog.kt` (champs, `codeError`, `CodeError`), `ui/edit/ParentalGateDialog.kt` (`AnswerField`), `ui/settings/CaregiverDialog.kt`, `res/values/strings_caregivers.xml`, `res/drawable/ic_visibility.xml` et `ic_visibility_off.xml` (Material Icons, Apache 2.0, comme `ic_lock.xml`), tests JVM `CaregiverCodeTest`, `CaregiverRepositoryTest`, `CodeErrorTest`, tests instrumentés `CaregiverCodeDeviceTest`, `AdultGateDialogTest`, `CaregiverGateTest` (libellé du champ), `CaregiverDialogTest`, `docs/TODO.md` § Décisions actées, `docs/designs/PROFILS.md`.

**Invariants** : 4 (codes existants valables, format inchangé) ; 1 (aucune dépendance : icônes en vecteurs locaux, pas `material-icons-extended`). 2 et 3 non concernés.

## 2. Envisagé et écarté

- Nouveau format stocké (version, autre KDF, plus d'itérations) : rien ne l'exige, et il faudrait garder la lecture de l'ancien. Reporté.
- Refuser les espaces au bord avec un message : un troisième message d'erreur pour un cas que `trim` règle sans bruit.
- Insensibilité à la casse : réduit l'espace des codes et surprend un adulte habitué aux mots de passe.
- NFKC (qui replierait les chiffres pleine chasse) : change des lettres que l'adulte a vraiment tapées ; NFC suffit à l'égalité visuelle.
- Liste blanche ASCII seule : refuserait les accents d'un clavier AZERTY.
- Bouton œil via `material-icons-extended` : dépendance lourde pour deux icônes ; le projet a déjà ses vecteurs.
- Plafond de saisie à 10 dans le champ : le contrôle trahirait la longueur, la création tronquerait en silence.
- Type énuméré pour les erreurs de code : les ressources de chaîne suffisent, comme aujourd'hui.

## 3. Observabilité

Aucun nouvel échec d'exécution : validation pure. `CaregiverCode.hash` lève toujours sur un code invalide (contrat d'appel, les dialogues valident avant) ; `matches` rend faux sans lever. Journal inchangé : jamais le code, ni sa longueur.

## 4. Retries et limites

Sans objet : ni réseau ni service externe.

## 5. Plan de test

JVM :
- `CaregiverCodeTest` : longueurs 3, 4, 10, 11 (frontières) ; lettres accentuées, ponctuation, `€`, `°`, espace interne acceptés ; emoji, `☺`, tabulation, espace insécable refusés ; casse distincte ; espaces au bord ignorés à la création et au contrôle ; `é` composé et décomposé donnent le même haché.
- Compatibilité : empreinte de `"4721"` (sel 0..15) calculée par Python, comparée à `CaregiverCode.hash` ; JSON écrit par la version actuelle relu et vérifié par `CaregiverRepository.verify`. Rougit si la normalisation touche les chiffres ou si le KDF change.
- Encodage : empreinte Python de `"Été 2026!"` (UTF-8, NFC), sur la JVM ET dans un test instrumenté (`CaregiverCodeDeviceTest`) : le PBKDF2 de l'appareil vient de BouncyCastle, pas de SunJCE ; rougit si l'appareil n'encode pas en UTF-8.
- `CodeErrorTest` : longueur, caractères, différence, codes égaux après normalisation.

Instrumentés (compilés, lancés si l'émulateur est libre) : `AdultGateDialogTest`, `CaregiverGateTest` avec le nouveau libellé et des codes à lettres ; champs de code du contrôle et du nouveau code retirés de l'autoremplissage (`ContentDataType.None`, garde contre une montée de Compose) ; aucun texte du contrôle ne porte de chiffre ni « caractère » ; œil (plus de sémantique mot de passe une fois affiché) ; `CaregiverDialogTest` : champs vides ou blancs en modification gardent le code, un seul champ rempli est refusé, une création exige un code.

Émulateur : créer un accompagnant au code `Été 2026`, ouvrir le contrôle, taper le code, œil, mauvais code ; `dumpsys autofill` pendant la saisie.
