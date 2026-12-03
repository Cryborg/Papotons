# TODO-26 : version de sauvegarde fractionnaire refusée

## Contrat et fichiers touchés

Un manifeste dont `ext_papotons_backup` vaut `2.5` (ou une chaîne, un nombre géant) est refusé comme « pas une sauvegarde de Papotons » au lieu de passer pour un format 2.

- `backup/BackupArchive.kt` (`readManifest`) : la version n'est acceptée qu'en `Int` d'org.json (un `Long` sortirait de toute façon de la plage des formats), puis gardée en `Long` (les `toLong()` répétés disparaissent).
- `backup/BackupArchiveTest.kt`.

## Envisagé et écarté

- `longOrNull` : accepte une chaîne `"2"` et refuse en `Invalid`, alors qu'une marque qui n'est pas un entier dit « pas à nous » (`NotPapotons`).

## Observabilité

Le refus journalise sa raison (« No backup mark ») et l'écran dit « pas une sauvegarde de Papotons », comme une marque absente.

## Retries et limites

Sans objet.

## Plan de test

`2.5` et `"2"` refusés `NotPapotons`. Rougit avec l'ancien `as? Number` (2.5 passe pour 2). Les tests existants (versions 1 et 2 entières) restent verts.
