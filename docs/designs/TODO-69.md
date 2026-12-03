# TODO-69 : une restauration incomplète le dit

## Contrat et fichiers touchés

Après une restauration `.obz` où des cases reviennent sans image (entrée absente de l'archive, photo illisible au décodage complet, photo de l'appareil abîmée et absente de l'archive), l'adulte lit « Les grilles ont été restaurées, mais des images manquaient… » au lieu de « Les grilles ont été restaurées. ». Une récupération de copie abîmée garde son message (elle ne lit aucune image).

- `backup/BoardBackup.kt` : `BackupStore.restore` rend un `Int` (cases revenues sans image), comme `export` rend ses images laissées de côté ; `restoreImages` rend son compteur au lieu de seulement le journaliser ; `restoreLocked` rend 0 pour une récupération.
- `backup/BackupViewModel.kt` : `BackupMessage.RestoredWithoutSomeImages` ; `onConfirmRestore` choisit le message après `restore`, comme `onSaveDocument` après `export` (`work(success = null)`).
- `backup/BackupSection.kt` : la chaîne du nouveau message. `res/values/strings_backup.xml` : `backup_restored_without_some_images`.
- Tests : `BackupViewModelTest` (faux magasin), `BoardBackupTest` (instrumenté, compte rendu).

Invariant 4 : rien ne change dans ce qui est écrit, seul le message change.

## Envisagé et écarté

- Une `data class` de résultat : un seul nombre, comme `export`.
- Un message différent pour « absente » et « illisible » : l'adulte fait la même chose (choisir une image), une seule chaîne.

## Observabilité

Le `Log.w` du compte reste ; il est désormais visible à l'écran.

## Retries et limites

Sans objet.

## Plan de test

1. `BackupViewModelTest` : restauration à 2 images manquantes : message `RestoredWithoutSomeImages` ; rougit si le ViewModel ignore le compte. Le test « restaure » existant (0) garde `Restored`.
2. `BackupViewModelTest` : récupération d'une copie abîmée, même avec un compte non nul du faux : `Recovered`.
3. `BoardBackupTest` (instrumenté) : les tests existants vérifient le compte rendu, asymétrique, au-delà des deux images que le jeu de test perd avant toute sauvegarde (`IMAGES_MISSING_BEFORE`) : 0 (sauvegarde complète), 1 (photo illisible à la restauration ; picto abîmé laissé de côté), 2 (photo et picto disparus après ouverture). Rougit si `restoreImages` rend 0.

Relecture du plan (niveau standard, Franck : aucun vrai utilisateur) : appelants de `BackupStore.restore` = `BackupViewModel` et les deux tests ; `pictograms.isOnDevice` couvre les embarqués (pas comptés manquants) ; aucun retéléchargement d'un picto manquant (`PictogramImages.ensureLoaded`), donc « sans image » est exact.
