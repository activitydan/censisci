/**
 * Ritaglio di mappa attorno a un punto, per il PDF: la foto dall'alto con sopra le vie e i loro nomi,
 * la stessa mappa che si vede nell'app.
 */
const LATO = 256;
const SATELLITE = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile";
const VIE = "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Transportation/MapServer/tile";

function tessera(base: string, z: number, x: number, y: number): Promise<HTMLImageElement> {
  return new Promise((risolvi, rifiuta) => {
    const img = new Image();
    img.crossOrigin = "anonymous";
    img.onload = () => risolvi(img);
    img.onerror = () => rifiuta(new Error("tessera"));
    img.src = `${base}/${z}/${y}/${x}`;
  });
}

export async function mappaStatica(lat: number, lon: number, larghezza = 640, altezza = 420, zoom = 18): Promise<string | null> {
  try {
    const n = 2 ** zoom;
    const px = ((lon + 180) / 360) * n * LATO;
    const rad = (lat * Math.PI) / 180;
    const py = ((1 - Math.log(Math.tan(rad) + 1 / Math.cos(rad)) / Math.PI) / 2) * n * LATO;
    const sinistra = px - larghezza / 2;
    const alto = py - altezza / 2;

    const tela = document.createElement("canvas");
    tela.width = larghezza;
    tela.height = altezza;
    const ctx = tela.getContext("2d")!;
    ctx.fillStyle = "#eef0f4";
    ctx.fillRect(0, 0, larghezza, altezza);

    const posti: { x: number; y: number; dx: number; dy: number }[] = [];
    for (let tx = Math.floor(sinistra / LATO); tx <= Math.floor((sinistra + larghezza) / LATO); tx++) {
      for (let ty = Math.floor(alto / LATO); ty <= Math.floor((alto + altezza) / LATO); ty++) {
        if (ty < 0 || ty >= n) continue;
        posti.push({ x: ((tx % n) + n) % n, y: ty, dx: Math.round(tx * LATO - sinistra), dy: Math.round(ty * LATO - alto) });
      }
    }
    const scadenza = new Promise<never>((_, rifiuta) => setTimeout(() => rifiuta(new Error("tempo")), 8000));
    // Le due serie si scaricano insieme ma si disegnano in ordine: prima la foto, poi le vie sopra.
    // Senza la foto non c'è mappa; se mancano le vie resta la foto.
    const foto = Promise.all(posti.map((p) => tessera(SATELLITE, zoom, p.x, p.y)));
    const vie = Promise.all(posti.map((p) => tessera(VIE, zoom, p.x, p.y).catch(() => null)));
    const [sotto, sopra] = await Promise.race([Promise.all([foto, vie]), scadenza]);
    posti.forEach((p, i) => ctx.drawImage(sotto[i], p.dx, p.dy));
    posti.forEach((p, i) => {
      const img = sopra[i];
      if (img) ctx.drawImage(img, p.dx, p.dy);
    });

    // Segnaposto al centro
    const cx = larghezza / 2;
    const cy = altezza / 2;
    ctx.beginPath();
    ctx.arc(cx, cy, 11, 0, Math.PI * 2);
    ctx.fillStyle = "#1d2e5f";
    ctx.fill();
    ctx.lineWidth = 4;
    ctx.strokeStyle = "#fff";
    ctx.stroke();

    ctx.font = "500 15px system-ui, sans-serif";
    const nota = "Immagini © Esri";
    const largo = ctx.measureText(nota).width + 12;
    ctx.fillStyle = "rgba(255,255,255,0.85)";
    ctx.fillRect(larghezza - largo, altezza - 24, largo, 24);
    ctx.fillStyle = "#39435c";
    ctx.textBaseline = "middle";
    ctx.fillText(nota, larghezza - largo + 6, altezza - 12);

    return tela.toDataURL("image/jpeg", 0.85);
  } catch {
    return null;
  }
}
