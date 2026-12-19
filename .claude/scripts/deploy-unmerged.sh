#!/usr/bin/env bash
# Garde-fou de /deploy : les branches et les worktrees dont le travail n'est
# pas dans la branche publiée, à lire AVANT tout build.
#
# Pourquoi : une session voisine (worktree Claude, branche poussée par une
# session cloud) peut porter un correctif ou une fonctionnalité qu'on croit
# livré. La version partirait sans, sur un versionCode consommé pour toujours.
#
# « Mergé » veut dire « n'apporte rien à la base » : ancêtre de la base, OU
# fusion qui laisserait l'arbre de la base identique. Le second test couvre le
# squash et le rebase, que `git branch --merged` ne voit pas. Un conflit de
# fusion compte comme « apporte quelque chose ».
#
# Un worktree compte aussi s'il porte des modifications non commitées, même
# posé sur un commit déjà dans la base. Le worktree de release du déploiement
# (détaché sur un commit de la base) passe sans bruit : seuls ses fichiers
# suivis comptent, car deploy.sh y laisse des fichiers non suivis (notes Play,
# secrets copiés) à chaque version.
#
# Usage  : bash .claude/scripts/deploy-unmerged.sh [base, défaut main]
# Sortie : une ligne `NON MERGÉ ...` par élément, sinon une ligne qui dit que
#          tout est dans la base.
# Code   : 0 si rien, 1 si au moins un élément, 2 si la base est introuvable.
#
# Source : brique `deploiement` de l'atelier. Une amélioration se fait là-bas,
# puis se recopie dans chaque jeu.

set -uo pipefail

PROJECT_DIR="$(cd "$(dirname "$0")/../.." && pwd)"
BASE="${1:-main}"
RELEASE_WORKTREE="${DEPLOY_WORKTREE:-$(dirname "$PROJECT_DIR")/$(basename "$PROJECT_DIR")-release}"
g() { git -C "$PROJECT_DIR" "$@"; }

BASE_TREE="$(g rev-parse --verify --quiet "refs/heads/$BASE^{tree}")" ||
  { echo "NON VÉRIFIÉ : branche $BASE introuvable, branches et worktrees non contrôlés"; exit 2; }

# Une session cloud ne pousse que sur origin : sans fetch, on ne la verrait pas.
if ! timeout 30 git -C "$PROJECT_DIR" fetch --quiet --prune origin 2>/dev/null; then
  echo "(origin injoignable : branches distantes d'après le dernier fetch)"
fi

brings_nothing() {
  g merge-base --is-ancestor "$1" "$BASE" && return 0
  local tree
  tree="$(g merge-tree --write-tree "$BASE" "$1" 2>/dev/null | head -1)" || return 1
  [ "$tree" = "$BASE_TREE" ]
}

describe() {
  echo "$(g rev-list --count "$BASE..$1") commit(s) hors de $BASE, dernier le $(g log -1 --format='%cs « %s »' "$1")"
}

found=0
declare -A covered=()

# --- Worktrees -----------------------------------------------------------------
check_worktree() { # chemin, HEAD, branche (vide si détaché)
  local path="$1" head="$2" branch="$3" issues="" dirty untracked=all
  [ -n "$branch" ] && covered["$branch"]=1
  [ "$branch" = "$BASE" ] && return 0
  [ -d "$path" ] || return 0  # métadonnées orphelines : `git worktree prune`, pas du travail
  brings_nothing "$head" || issues="$(describe "$head")"
  [ "$path" = "$RELEASE_WORKTREE" ] && untracked=no
  dirty="$(git -C "$path" status --porcelain --untracked-files="$untracked" 2>/dev/null | wc -l)"
  if [ "$dirty" -gt 0 ]; then
    issues="${issues:+$issues ; }$dirty fichier(s) modifié(s) non commité(s)"
  fi
  if [ -n "$issues" ]; then
    echo "NON MERGÉ worktree $path [${branch:-détaché sur ${head:0:9}}] : $issues"
    found=1
  fi
}

path="" head="" branch=""
while IFS= read -r line; do
  case "$line" in
    "worktree "*) path="${line#worktree }"; head=""; branch="" ;;
    "HEAD "*) head="${line#HEAD }" ;;
    "branch "*) branch="${line#branch refs/heads/}" ;;
    "") [ -n "$path" ] && check_worktree "$path" "$head" "$branch"; path="" ;;
  esac
done < <(g worktree list --porcelain; echo)

# --- Branches locales ------------------------------------------------------------
while IFS= read -r b; do
  [ "$b" = "$BASE" ] || [ -n "${covered[$b]:-}" ] && continue
  if ! brings_nothing "refs/heads/$b"; then
    echo "NON MERGÉ branche $b : $(describe "refs/heads/$b")"
    found=1
  fi
done < <(g for-each-ref --format='%(refname:lstrip=2)' refs/heads/)

# --- Branches distantes ----------------------------------------------------------
while IFS= read -r name; do
  [ "$name" = "HEAD" ] || [ "$name" = "$BASE" ] && continue
  # Déjà examinée en local, au même commit : inutile de la lister deux fois.
  [ "$(g rev-parse --quiet --verify "refs/heads/$name" 2>/dev/null)" = "$(g rev-parse "refs/remotes/origin/$name")" ] && continue
  if ! brings_nothing "refs/remotes/origin/$name"; then
    echo "NON MERGÉ branche distante origin/$name : $(describe "refs/remotes/origin/$name")"
    found=1
  fi
done < <(g for-each-ref --format='%(refname:lstrip=3)' refs/remotes/origin/)

[ "$found" -eq 0 ] && echo "Branches et worktrees : tout est dans $BASE"
exit "$found"
