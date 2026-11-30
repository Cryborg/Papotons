---
last_updated: 2026-11-30
source: quick-wins
---

# Quick wins : dernier classement

_Passage du 2026-11-30. 14 retenus (7 autres ouverts hors du top), 8 écartés, 0 élagués._

### Palier 1 : tout petit, gros gain

**TODO-30** *(XS, haut)* : une erreur de lecture d'une photo ne refuse plus toute la restauration, `catch` à part autour de `readSquare`, `CellPhotos.kt:160-173`.
**TODO-21** *(XS, haut)* : la relecture de l'épinglage s'arrête en arrière-plan (`repeatOnLifecycle(STARTED)`), `ExitLock.kt:67-69`.
**TODO-24** *(XS, moyen-haut)* : l'export n'embarque plus les images non visées sans vraie copie, `if (copies.copyDirectories().isEmpty()) return`, `BoardBackup.kt:384`.
**TODO-17** *(S, haut)* : un picto ou une photo disparu pendant l'export ne lève plus après la troncature (entrée sautée, `damaged++`), boucles d'écriture de `BoardBackup.export`, test instrumenté.
**TODO-61** *(S, haut)* : une photo abîmée sur l'appareil est reprise de la sauvegarde (`isDisplayable` à la place de `isReadablePhoto`), `BoardBackup.kt:265` et `:523`.
**TODO-44** *(XS, moyen)* : la grille sort de l'arbre d'accessibilité pendant le carton du studio (`clearAndSetSemantics`), `MainActivity.kt:107-119`.
**TODO-50** *(XS, moyen)* : le glisser-déposer suit le doigt sur téléphone (`.cellDrag` avant `.minimumInteractiveComponentSize()`), `CommunicationGrid.kt:177-186`.

### Palier 2 : petit, gain moyen

**TODO-36** *(XS, moyen)* : un dossier de copies vide ne bloque plus le ménage des images, `BoardRepository.kt:595` (la ligne `BoardBackup.kt:384` est couverte par TODO-24, à livrer ensemble).
**TODO-54** *(S, moyen)* : une seule définition de « copie corrompue » (`hasCopies() = copyDirectories().isNotEmpty()`), plus de fausse alerte « grilles perdues », `CorruptedDatabaseCopies.kt:35`.
**TODO-22** *(XS, moyen)* : une réponse vide ne referme plus le contrôle parental (`answer.isNotBlank()`), `ParentalGateDialog.kt:50-56`.
**TODO-60** *(XS, moyen-bas)* : un verrou de processus autour de `markEdited`, plus d'écriture refusée pendant une restauration, `CorruptedDatabaseCopies.kt:44-56`.
**TODO-62** *(M, haut)* : un fichier de préférences abîmé est gardé en copie et signalé dans les Réglages, `PreferencesModule.kt:39-42`, chaîne neuve à voir à l'écran.
**TODO-25** *(S, moyen)* : un refus permanent (dossier qui ouvre encore l'écran, trop d'écrans ou d'utilisateurs) dit sa vraie raison au lieu de « Réessayez », `ScreensViewModel.kt:20`, `BoardDao.kt:234`.
**TODO-35** *(XS, bas)* : TalkBack ne s'arrête plus sur la rangée des onglets avant chaque onglet, `ScreenTabs.kt:55-56`.

Autres ouverts, hors du top 14, dans l'ordre : TODO-26 (XS, bas), TODO-58 (S, moyen-bas), TODO-51 (S, bas, avec TODO-22), TODO-28 (S, bas), TODO-27 (S, bas), TODO-56 (S, latent), TODO-52 (S, latent).

## Écartés

- **TODO-48** : geste de compte dans la Play Console, pas du code (priorité haute, échéance du 2027-02-01 : à faire à la main).
- **TODO-49** : décision, choix entre deux correctifs (ne pas effacer, ou réécrire les mots de la phrase).
- **TODO-57** : à livrer avec TODO-49, suit sa décision.
- **TODO-20** : décision, cache en ordre d'accès ou borne à l'import.
- **TODO-40** : mesurer d'abord, à éprouver sur une tablette sans voix française locale.
- **TODO-43** : gros chantier (trois découpes) ; les tranches 2 et 3 (S) passeraient seules, mais leur gain est faible.
- **MVP-6** : test fermé avec des familles, pas du code.
- **IDEE-1 à IDEE-7** : à concevoir.

## Élagués

- Aucun : les 27 entrées de la dette sont encore dans le code de `main` (52ef083).
