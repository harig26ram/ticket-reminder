// Merges the bundled station catalog (code/name/zone) with geocoded station
// data (coordinates, state, zone) from prasenjit-27/Indian-Railway-Data (MIT).
//
// Usage: node tools/enrich_stations.mjs <path-to-open-stations.json>
//   Download: https://raw.githubusercontent.com/prasenjit-27/Indian-Railway-Data/main/stations.json
//
// Existing code/name values are kept as-is; blank zones, state and valid
// India-bounds coordinates are filled in when the open dataset has them.
import fs from 'node:fs';

const sourcePath = process.argv[2];
if (!sourcePath) {
  console.error('Usage: node tools/enrich_stations.mjs <stations_open.json>');
  process.exit(1);
}

const assetPath = 'app/src/main/assets/stations.json';
const ours = JSON.parse(fs.readFileSync(assetPath, 'utf8'));
const open = JSON.parse(fs.readFileSync(sourcePath, 'utf8'));

const openByCode = new Map(
  open.map((s) => [String(s.code || '').toUpperCase(), s]),
);

function validCoord(lat, lng) {
  return (
    Number.isFinite(lat) &&
    Number.isFinite(lng) &&
    Math.abs(lat) > 0.001 &&
    Math.abs(lng) > 0.001 &&
    lat >= 5 &&
    lat <= 38 &&
    lng >= 65 &&
    lng <= 100
  );
}

let matched = 0;
let withCoords = 0;
let withZone = 0;
let withState = 0;

const merged = ours.map((station) => {
  const code = String(station.code || '').toUpperCase();
  const extra = openByCode.get(code);
  let zone = station.zone || '';
  let state = '';
  let lat = 0;
  let lng = 0;

  if (extra) {
    matched++;
    if (!zone && extra.zone) zone = String(extra.zone).trim();
    state = String(extra.state || '').trim();
    const coords = extra.coordinates || {};
    const cLat = Number(coords.latitude);
    const cLng = Number(coords.longitude);
    if (validCoord(cLat, cLng)) {
      lat = Math.round(cLat * 100000) / 100000;
      lng = Math.round(cLng * 100000) / 100000;
    }
  }

  if (lat !== 0 || lng !== 0) withCoords++;
  if (zone) withZone++;
  if (state) withState++;

  return {
    code: station.code,
    name: station.name,
    zone,
    state,
    lat,
    lng,
  };
});

fs.writeFileSync(assetPath, JSON.stringify(merged) + '\n', 'utf8');
console.log(
  JSON.stringify(
    { total: merged.length, matched, withCoords, withZone, withState },
    null,
    2,
  ),
);
