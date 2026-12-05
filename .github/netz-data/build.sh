#!/usr/bin/env bash
# Orte und Eisenbahntunnel aus dem Deutschland-Auszug von OpenStreetMap (Geofabrik) als Kacheln bauen.
# Aufruf: .github/netz-data/build.sh <zielordner>   (braucht osmium-tool und node)
set -euo pipefail
out="$1"
work="${RUNNER_TEMP:-/tmp}/netz-data"
mkdir -p "$work"
if [ ! -s "$work/de.osm.pbf" ]; then
  curl -sSL --retry 3 -o "$work/de.osm.pbf" https://download.geofabrik.de/europe/germany-latest.osm.pbf
fi
ls -lh "$work/de.osm.pbf"
osmium tags-filter --overwrite "$work/de.osm.pbf" n/place=city,town,village,suburb w/railway=rail,light_rail,subway,narrow_gauge -o "$work/f.osm.pbf"
osmium export --overwrite "$work/f.osm.pbf" -f geojsonseq --geometry-types=point,linestring -o "$work/f.geojsonseq"
node "$(dirname "$0")/build.mjs" "$work/f.geojsonseq" "$out"
du -sh "$out"
