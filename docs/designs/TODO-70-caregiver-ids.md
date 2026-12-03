# TODO-70 : un id d'accompagnant ne revient jamais

(L'ID TODO-70 a d'abord servi au menu Plus, `TODO-70.md` ; celui-ci est le constat de la tranche tournante du 2026-12-02.)

## Contrat et fichiers touchés

Un accompagnant ajouté ne reprend jamais l'id d'un accompagnant supprimé : une séance du mode accompagnant ouverte par l'accompagnant supprimé ne passe plus pour « ouverte par » le nouveau.

- `caregiver/CaregiverRepository.kt` : clé `last_caregiver_id` (`longPreferencesKey`) écrite dans le même `edit` que l'ajout ; id ajouté = `maxOf(dernier id, plus grand id présent) + 1` (un fichier d'avant la clé repart du plus grand présent).
- `caregiver/CaregiverRepositoryTest.kt`.

Invariant 4 : la clé s'ajoute, rien n'est réécrit ; un fichier d'avant se lit comme avant.

## Envisagé et écarté

- Des UUID : changerait le type `Long` de l'id partout (séance, ViewModels, tests).
- Fermer la séance à la suppression de son accompagnant : décision d'UI, et un id qui revient resterait un piège.
- Fichier remis à zéro (TODO-62) : clé et liste repartent ensemble ; laissé, même cas que TODO-63.

## Observabilité

Le `Log.i` « Caregiver N added » donne l'id ; rien d'autre ne peut échouer de neuf.

## Retries et limites

Sans objet.

## Plan de test

1. Marie et Paul ajoutés, Paul (le plus haut) supprimé, Jean ajouté : l'id de Jean n'est pas celui de Paul. Rougit sans la clé.
2. Tous supprimés puis un ajout : l'id ne revient pas à 1.
3. Fichier d'avant la clé (un accompagnant d'id 3) : l'ajout prend 4. Rougit si on ne part que de la clé.
