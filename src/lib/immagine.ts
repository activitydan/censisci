import { formatoRiferimento, posizioniQuote, scriviMisura } from "./formato";
import type { Calibrazione, Misura } from "./tipi";

/** Colori delle quote sulla foto: sono segni sull'immagine, non interfaccia. */
const QUOTA = "#2b8cce";
const SCURO = "rgba(11, 18, 38, 0.6)";
const TESTO = "#16203a";

export async function caricaImmagine(blob: Blob): Promise<HTMLImageElement> {
  const url = URL.createObjectURL(blob);
  try {
    const img = new Image();
    img.decoding = "async";
    img.src = url;
    await img.decode();
    return img;
  } finally {
    // L'immagine decodificata resta in memoria anche dopo la revoca dell'indirizzo
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }
}

export function telaInBlob(tela: HTMLCanvasElement, qualita = 0.9): Promise<Blob> {
  return new Promise((risolvi, rifiuta) => {
    tela.toBlob((b) => (b ? risolvi(b) : rifiuta(new Error("Immagine non creata"))), "image/jpeg", qualita);
  });
}

/** Porta una foto scelta dalla galleria a un JPEG dritto, con il lato lungo entro il limite. */
export async function normalizza(file: Blob, latoMassimo = 3840) {
  const img = await caricaImmagine(file);
  const scala = Math.min(1, latoMassimo / Math.max(img.naturalWidth, img.naturalHeight));
  const larghezza = Math.round(img.naturalWidth * scala);
  const altezza = Math.round(img.naturalHeight * scala);
  const tela = document.createElement("canvas");
  tela.width = larghezza;
  tela.height = altezza;
  tela.getContext("2d")!.drawImage(img, 0, 0, larghezza, altezza);
  return { blob: await telaInBlob(tela), larghezza, altezza };
}

function etichetta(ctx: CanvasRenderingContext2D, testo: string, ax: number, ay: number, bx: number, by: number, u: number, L: number, H: number, lungo = 0.5) {
  const x = ax + (bx - ax) * lungo;
  const y = ay + (by - ay) * lungo;
  const verticale = Math.abs(by - ay) > Math.abs(bx - ax);
  const corpo = 13 * u;
  ctx.font = `600 ${corpo}px "Inter Variable", system-ui, sans-serif`;
  const largo = ctx.measureText(testo).width + 12 * u;
  const alto = corpo + 9 * u;
  // Sopra la linea se è orizzontale, di fianco se è verticale: non copre estremi, oggetto e altre quote
  const sopra = alto / 2 + 9 * u;
  const fianco = largo / 2 + 9 * u;
  const dx = verticale ? (x + fianco + largo / 2 > L ? -fianco : fianco) : 0;
  const dy = verticale ? 0 : y - sopra < alto / 2 + 2 * u ? sopra : -sopra;
  const cx = Math.min(Math.max(x + dx, largo / 2 + 2 * u), L - largo / 2 - 2 * u);
  const cy = Math.min(Math.max(y + dy, alto / 2 + 2 * u), H - alto / 2 - 2 * u);
  ctx.fillStyle = "#fff";
  ctx.strokeStyle = SCURO;
  ctx.lineWidth = u;
  ctx.beginPath();
  ctx.roundRect(cx - largo / 2, cy - alto / 2, largo, alto, 3 * u);
  ctx.fill();
  ctx.stroke();
  ctx.fillStyle = TESTO;
  ctx.textAlign = "center";
  ctx.textBaseline = "middle";
  ctx.fillText(testo, cx, cy + u * 0.5);
}

function segmento(ctx: CanvasRenderingContext2D, ax: number, ay: number, bx: number, by: number, u: number, tratteggio: boolean) {
  ctx.lineCap = "round";
  ctx.setLineDash([]);
  ctx.strokeStyle = SCURO;
  ctx.lineWidth = 5 * u;
  ctx.beginPath();
  ctx.moveTo(ax, ay);
  ctx.lineTo(bx, by);
  ctx.stroke();
  ctx.strokeStyle = tratteggio ? QUOTA : "#fff";
  ctx.lineWidth = 2.5 * u;
  if (tratteggio) ctx.setLineDash([7 * u, 6 * u]);
  ctx.beginPath();
  ctx.moveTo(ax, ay);
  ctx.lineTo(bx, by);
  ctx.stroke();
  ctx.setLineDash([]);
  for (const [x, y] of [
    [ax, ay],
    [bx, by],
  ]) {
    ctx.beginPath();
    ctx.arc(x, y, 4.5 * u, 0, Math.PI * 2);
    ctx.fillStyle = "#fff";
    ctx.fill();
    ctx.lineWidth = 2 * u;
    ctx.strokeStyle = QUOTA;
    ctx.stroke();
  }
}

/** Disegna le quote sopra la foto: linea, estremi ed etichetta con il valore. */
export function disegnaMisure(ctx: CanvasRenderingContext2D, L: number, H: number, misure: Misura[], calibrazione?: Calibrazione) {
  const u = Math.max(L, H) / 640;
  if (calibrazione) {
    const { a, b } = calibrazione;
    segmento(ctx, a.x * L, a.y * H, b.x * L, b.y * H, u, true);
    etichetta(ctx, `Rif. ${formatoRiferimento(calibrazione.mm)}`, a.x * L, a.y * H, b.x * L, b.y * H, u, L, H);
  }
  for (const m of misure) {
    if (!m.a || !m.b) continue;
    segmento(ctx, m.a.x * L, m.a.y * H, m.b.x * L, m.b.y * H, u, false);
  }
  const segnate = misure.filter((m) => m.a && m.b);
  const lungo = posizioniQuote(segnate.map((m) => ({ a: m.a!, b: m.b! })), L / H);
  segnate.forEach((m, i) => etichetta(ctx, scriviMisura(m), m.a!.x * L, m.a!.y * H, m.b!.x * L, m.b!.y * H, u, L, H, lungo[i]));
}

/** La foto con le quote disegnate sopra, pronta per il PDF. */
export async function fotoAnnotata(foto: Blob, misure: Misura[], calibrazione: Calibrazione | undefined, latoMassimo: number) {
  const img = await caricaImmagine(foto);
  const scala = Math.min(1, latoMassimo / Math.max(img.naturalWidth, img.naturalHeight));
  const larghezza = Math.round(img.naturalWidth * scala);
  const altezza = Math.round(img.naturalHeight * scala);
  const tela = document.createElement("canvas");
  tela.width = larghezza;
  tela.height = altezza;
  const ctx = tela.getContext("2d")!;
  ctx.drawImage(img, 0, 0, larghezza, altezza);
  disegnaMisure(ctx, larghezza, altezza, misure, calibrazione);
  return { tela, larghezza, altezza };
}

export async function miniatura(foto: Blob, misure: Misura[], calibrazione?: Calibrazione) {
  const { tela } = await fotoAnnotata(foto, misure, calibrazione, 560);
  return tela.toDataURL("image/jpeg", 0.78);
}
