# Dépendances et échéances Play : Papotons

> Relevé du 2026-12-15 (routine cloud, branche `claude/routines`). Fichier réécrit à chaque passage. C'est un relevé : rien n'est monté d'office.
> Limite : dl.google.com (Google Maven) refusé par le proxy de la session (403). Les versions AndroidX, Room et Compose marquées « non vérifié » restent à confirmer sur le PC. Versions Maven Central et pages officielles (Android Developers, Play) consultées le 2026-12-15.

## À faire avant le 2027-02-15

1. Tout de suite : Play Console, page d'accueil, « Vérification des développeurs Android ». Contrôler que Papotons y est enregistrée. La page officielle donne le 30 septembre 2026 pour les applis restantes, date passée (TODO-81).
2. Avant le 2027-02-15 : relever la mémoire dans Android vitals et la taille du DEX de l'AAB (TODO-82).
3. Partagé avec les autres projets, même jour : montée Kotlin, AGP, KSP et Gradle, à décider par Franck (voir plus bas).

## Invariant 1 (zéro collecte)

- Rien de neuf ce jour. Aucune bibliothèque du catalogue n'embarque de pub, d'analytics, de crash reporting, de paiement ni de Firebase (`mockk`, `org.json` et `turbine` sont des bibliothèques de test). Seule dépendance Google : Play In-App Updates (`app-update-ktx`). Seule permission réseau : `INTERNET`. Seul réseau du code : `data/pictogram/ArasaacClient.kt` (api.arasaac.org, static.arasaac.org).
- Le graphe transitif complet n'a pas été lu (pas de Gradle ce jour). Le relevé du 2026-11-15 n'y voyait rien d'autre. À revoir si une montée tire une bibliothèque neuve.
- Point ouvert (inchangé) : le mot tapé dans la recherche ARASAAC part vers api.arasaac.org. À trancher avant la fiche « Sécurité des données » (voir relevé du 2026-11-15).

## Dépendances en retard

**Partagé par les quatre projets Android** : Kotlin, AGP, KSP et Gradle tournent sur un seul daemon. Une montée se fait partout le même jour. État le 2026-12-15 : Gradle 9.6.1, Kotlin 2.4.20, KSP 2.3.12 partout ; AGP 9.4.1 (Papotons, KeepDrawing, SplitBallz) et 9.4.0 (Bubble Blend).

| Dépendance | Actuelle | Dernière stable vue | Écart | Risque | Effort |
|---|---|---|---|---|---|
| Gradle (partagé) | 9.6.1 | 9.9.4 (2026-12-10) | 3 mineures | Moyen : 9.8.1 corrige trois vulnérabilités élevées, Gradle recommande de monter | sur les 4 projets, wrapper |
| AGP (partagé) | 9.4.1 | 9.5.3 (9.5.0 en octobre 2026) | 1 mineure et 3 patchs | Moyen : R8 et Lint. AGP 9.5 supporte l'API 37 et exige Gradle 9.6.0 au minimum (couvert) | sur les 4 projets |
| Kotlin (partagé) | 2.4.20 | 2.5.0 (stable sur Maven Central) ; 2.4.21 existe | 1 mineure | Moyen : compilateur et plugin Compose, KSP à aligner | sur les 4 projets |
| KSP (partagé) | 2.3.12 | 2.3.15 (portail Gradle) | 3 patchs | Faible. KSP doit suivre la version de Kotlin retenue (non vérifié pour Kotlin 2.5.0) | faible |
| Hilt | 2.60.1 | 2.61 (Maven Central) | 1 mineure | Faible | faible |
| kotlinx-serialization-bom | 1.8.1 | 1.13.0 | sans usage direct : la BOM aligne la version tirée par `lifecycle` sur celle qu'exige `room-testing` (commentaire du catalogue) | nul | la garder, la monter avec Room |
| Room | 2.8.5 | 2.8.5 en 2.x ; le relevé précédent cite Room 3.0.3 (non revérifié) | non revérifié | Room 3 change de paquet et de migrations : une montée lit ses notes de migration de schéma, et `app/schemas/` (versions 3, 7 et 10) sert à prouver l'absence de perte (invariant 4) | ne pas monter sans sujet dédié |
| play-publisher | 4.1.1 | 4.1.2 (relevé précédent, non revérifié) | patch | faible | très faible |
| mockk (tests) | 1.14.11 | 1.14.13 (Maven Central) | 2 patchs | nul | très faible |
| org.json (tests) | 20240303 | 20261213 (Maven Central) | près de 3 ans | nul (test JVM) | très faible |
| Compose BOM | 2026.08.00 | 2026.08.00 (blog Android, août 2026) | à jour | | |
| kotlinx-coroutines 1.11.0, kotlinx-collections-immutable 0.5.2, turbine 1.2.1, JUnit 4.13.2 | | | à jour (Maven Central) | | |
| AndroidX et Google : core-ktx 1.19.0, activity-compose 1.13.0, lifecycle 2.11.0, datastore 1.2.1, core-splashscreen 1.2.0, exifinterface 1.4.2, app-update-ktx 2.1.0, hilt-lifecycle-viewmodel-compose 1.4.0, espresso 3.7.0, androidx test ext 1.3.0 | | | non vérifié (dl.google.com refusé) | | à confirmer sur le PC |

## APIs dépréciées et points de code (fichier:ligne)

- `data/pictogram/ArasaacClient.kt:74` : `URL(url)`, déprécié depuis le JDK 20. Remplacer par `URI(url).toURL()`. Risque nul, effort très faible.
- `ui/SystemBars.kt:59-60` : `statusBarColor` et `navigationBarColor`, dépréciés depuis Android 15 (API 35). Déjà marqués `@Suppress("DEPRECATION")`, et appelés seulement si `SDK_INT < VANILLA_ICE_CREAM` (l.49) : sans risque. (Le relevé précédent citait `ui/settings/SettingsDialog.kt`, qui ne porte plus cet appel.)
- `app/src/test/java/com/wobblebot/papotons/speech/VoiceSelectionTest.kt:80-81` : constructeur `Locale(language, country)`, déprécié depuis le JDK 19. Test seulement : `Locale.Builder` ou `Locale.forLanguageTag`.
- Compose 1.12 : `Modifier.onFirstVisible()` déprécié au profit de `onVisibilityChanged()`. Aucun usage dans `app/src` : rien à faire.
- `removeFirst()` sur `ArrayDeque` (`data/board/FolderChoices.kt:77`, `ProfileVocabulary.kt:26`, `BoardDao.kt:735`) : sûr, c'est la méthode membre d'`ArrayDeque`, pas le conflit de `MutableList` sous Android 14 et avant. Rien à faire.

## Échéances Google Play (jusqu'à mi-juin 2027)

Sources : page officielle « Upcoming deadlines » de developer.android.com (consultée le 2026-12-15), page Play de statut de commerçant (support.google.com), page Vérification des développeurs Android. Le relevé précédent citait le 15 juillet 2026 pour la vérification des développeurs : la page officielle ne donne pas cette date.

| Échéance | Date | Ce que ça bloque | État du projet |
|---|---|---|---|
| Vérification des développeurs Android : enregistrement des applis restantes dans la Play Console. Régions d'abord (Brésil, Indonésie, Singapour, Thaïlande), déploiement mondial en 2027 (repère mars 2027) | 2026-09-30, passée | Retrait mondial de Google Play si l'appli n'est pas enregistrée | Non vérifié. 99 % des applis sont enregistrées automatiquement ; Papotons à contrôler dans la Console (TODO-81) |
| Déclaration du statut de commerçant | 2027-02-01 | Blocage des mises à jour, retrait mondial si non déclaré | Déclaré d'après Franck (2026-11-30), selon le relevé précédent. Rien dans TODO.md, rien ajouté : fait. À confirmer dans la Console |
| Politique du 27 janvier 2027 : géorepérage en premier plan, Contacts, localisation (bouton de localisation pour Android 17), READ_CALL_LOG, abonnements à éligibilité | 2027-01-27 | Mise à jour refusée si l'appli a ces usages | Non concerné : aucune de ces autorisations, pas de localisation, pas de géorepérage, pas d'abonnement (manifeste lu) |
| Mémoire (RSS anonyme, swap, bitmaps au 90e percentile) et DEX (plus de 10 Mo : 25 % des seuils R8) | 2027-02-15 | Mise à jour refusée ou appli ralentie par le système | Concerné (toutes les applis) : TODO-82. Mesures non relevées ce jour |
| Politique Familles | en vigueur (mise à jour du 2026-08-26 : applis de discussion anonyme) | Mise à jour refusée si non conforme | Conforme en apparence : pas de pub, pas d'AAID (aucune bibliothèque n'en apporte), pas de localisation, pas de Contacts. Point ouvert : recherche ARASAAC (voir invariant 1) |
| targetSdk 36 minimum | exigé depuis 2026-08-31 | Mise à jour refusée | Conforme : targetSdk 37 |
| Prochaine marche targetSdk | non annoncée, attendue vers août 2027 | | Hors fenêtre |
| SYSTEM_ALERT_WINDOW et service de premier plan spécial | aucune échéance trouvée | | Non vérifié : la recherche n'a pas confirmé l'état actuel de la politique « Afficher par-dessus d'autres applis ». La déclaration du service est déjà dans TODO-68 |
| AppFunctions (2027-04-14), réseau local et Gestion des contacts (2027-08-25) | après la fenêtre | | Non concerné |
| Play Billing | | | Sans objet (aucun achat) |

## Suites

- Pas de montée faite ce jour (relevé seulement). Une montée Kotlin, AGP, KSP ou Gradle se décide pour les quatre projets à la fois.
- TODO.md : TODO-81 (vérification des développeurs) et TODO-82 (mémoire, échéance du 2027-02-15) ajoutés en dette ouverte, priorité haute.
