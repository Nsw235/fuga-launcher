#!/usr/bin/env bash
# Télécharge la base LEGI complète puis ses mises à jour quotidiennes, et ne garde que les codes utiles.
set -euo pipefail
U=https://echanges.dila.gouv.fr/OPENDATA/LEGI/
here=$(cd "$(dirname "$0")" && pwd)
mkdir -p work && cd work
get() { curl -fsS --retry 5 --retry-delay 10 --retry-all-errors "$@"; }
get "$U" -o index.html
grep -oE 'Freemium_legi_global_[0-9]{8}-[0-9]{6}\.tar\.gz|LEGI_[0-9]{8}-[0-9]{6}\.tar\.gz' index.html | sort -u > names
full=$(grep Freemium names | tail -1)
since=$(grep -oE '[0-9]{8}-[0-9]{6}' <<< "$full")
pat=$(grep -oE 'LEGITEXT[0-9]{12}' "$here/build.py" | sort -u | sed 's#.*#*/&/*#')
get "$U$full" -o full.tgz
mkdir -p all
tar xzf full.tgz -C all --wildcards $pat
rm full.tgz
last=${since%%-*}
for f in $(grep '^LEGI_' names); do
  s=$(grep -oE '[0-9]{8}-[0-9]{6}' <<< "$f")
  [[ "$s" > "$since" ]] || continue
  get "$U$f" -o d.tgz
  rm -rf d && mkdir d
  tar xzf d.tgz -C d --wildcards $pat '*liste_suppression*' 2> /dev/null || true
  # suppressions d'abord, puis nouveaux fichiers
  find d -name 'liste_suppression*' -exec cat {} + | tr -d '\r' | while read -r p; do
    [[ -n "$p" && "$p" != *..* ]] && rm -f "all/$p" "all/$p.xml" || true
  done
  for r in $(find d -type d -name legi -prune); do cp -r "$r" all/; done
  last=${s%%-*}
done
echo "$last" > date
find all -name '*.xml' | wc -l
