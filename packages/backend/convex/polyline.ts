// Encoded polyline (Google's algorithm) with six decimals, the most Tranzy
// sends, so a decoded point equals the stored one. Five would move some points
// by half a metre. The apps decode it; fixtures/polylines.json holds the cases
// all three implementations pass.
const PRECISION = 1e6;

export function encodePolyline(points: [lat: number, lon: number][]): string {
  let encoded = "";
  const append = (delta: number) => {
    let bits = delta < 0 ? ~(delta << 1) : delta << 1;
    while (bits >= 0x20) {
      encoded += String.fromCharCode((0x20 | (bits & 0x1f)) + 63);
      bits >>= 5;
    }
    encoded += String.fromCharCode(bits + 63);
  };
  let previousLat = 0;
  let previousLon = 0;
  for (const point of points) {
    const [lat, lon] = point.map((degrees) => Math.round(degrees * PRECISION));
    append(lat - previousLat);
    append(lon - previousLon);
    previousLat = lat;
    previousLon = lon;
  }
  return encoded;
}
