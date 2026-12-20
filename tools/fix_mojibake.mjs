import fs from 'node:fs';

const map = [
  ['\u00e2\u20ac\u201d', '\u2014'], // em dash
  ['\u00e2\u20ac\u201c', '\u2013'], // en dash
  ['\u00e2\u2020\u2019', '\u2192'], // arrow
  ['\u00e2\u02c6\u2212', '\u2212'], // minus
  ['\u00c2\u00b7', '\u00b7'],       // middle dot
  ['\u00e2\u20ac\u00a2', '\u2022'], // bullet
  ['\u00e2\u20ac\u00a6', '\u2026'], // ellipsis
  ['\u00f0\u0178\u0161\u201a', '\ud83d\ude82'], // train emoji (fixed per-file later)
];

const files = [
  'app/src/main/java/com/ticketreminder/ui/nav/AppNavHost.kt',
  'app/src/main/java/com/ticketreminder/ui/routes/HomeMapScreen.kt',
  'app/src/main/java/com/ticketreminder/ui/routes/RouteCard.kt',
  'app/src/main/java/com/ticketreminder/ui/tracking/TrackingListScreen.kt',
  'app/src/main/res/values/strings.xml',
];

for (const f of files) {
  let t = fs.readFileSync(f, 'utf8');
  for (const [bad, good] of map) t = t.split(bad).join(good);
  fs.writeFileSync(f, t, 'utf8');
}
console.log('mojibake cleanup done');
