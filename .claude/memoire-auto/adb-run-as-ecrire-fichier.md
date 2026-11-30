---
name: adb-run-as-ecrire-fichier
description: Écrire un fichier dans les données de l'appli par adb (ex. abîmer un DataStore pour tester) : guillemets doubles autour de toute la commande, chemin absolu
metadata:
  type: reference
---

Pour écrire dans les données de Papotons depuis le poste (abîmer `caregivers.preferences_pb` pour voir l'avis de TODO-62, par exemple), la commande donnée à Franck doit :

- tenir entière entre doubles guillemets après `adb shell` : sinon `adb shell` recolle les arguments et le `>` est exécuté par le shell de l'appareil, sans `run-as`, depuis `/` (« /system/bin/sh: can't create … ») ;
- viser le chemin absolu `/data/data/com.wobblebot.papotons/files/datastore/…` avec `mkdir -p` : le dossier courant de `run-as` n'est pas forcément celui de l'appli, et `files/datastore` n'existe qu'après une première écriture.

Forme vérifiée sur l'appareil de Franck le 2026-11-30 (appli arrêtée avant, build de debug installé) :

```
adb shell "run-as com.wobblebot.papotons sh -c 'mkdir -p /data/data/com.wobblebot.papotons/files/datastore && printf \"\\377\\377\\377\\377\" > /data/data/com.wobblebot.papotons/files/datastore/caregivers.preferences_pb'"
```

Voir aussi [[tests-instrumentes-emulateur-seul]].
