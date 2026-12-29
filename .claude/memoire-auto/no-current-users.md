---
name: no-current-users
description: "Au 2026-12-29, Papotons n'a aucun utilisateur : ne pas concevoir de migration, de legacy ni de rétrocompatibilité pour un changement"
metadata:
  type: project
---

Franck, le 2026-12-29 : « Il n'y a pas d'utilisateurs actuels, donc pas de migration, pas de legacy, pas de rétrocompatibilité. »

**Why:** l'appli est sur le Play Store, mais personne ne s'en sert encore ; un cas particulier pour des données existantes ne protégerait personne.

**How to apply:** pour un changement neuf, prendre la solution directe, sans branche pour d'anciennes installations. Redemander à Franck une fois le test fermé (MVP-6) lancé : le fait sera périmé. Ne vaut pas pour retirer du code de migration existant sans qu'il le demande.
