import type { Misura, Posizione } from "./tipi";

const numero = (cifre: number) => new Intl.NumberFormat("it-IT", { minimumFractionDigits: 0, maximumFractionDigits: cifre });
const N1 = numero(1);
const N2 = numero(2);
const N3 = numero(3);
const METRI = new Intl.NumberFormat("it-IT", { minimumFractionDigits: 2, maximumFractionDigits: 2 });

/** Sotto il metro in centimetri, sopra in metri. */
export function formatoMisura(cm: number) {
  if (!Number.isFinite(cm)) return "—";
  return cm < 99.95 ? `${N1.format(cm)} cm` : `${METRI.format(cm / 100)} m`;
}

/**
 * Una misura come va scritta. Quelle solo indicative portano il segno di «circa» davanti e non hanno i decimali
 * che non possono avere. Il PDF non ha il segno «≈» nel suo carattere: lì si passa «ca. ».
 */
export function scriviMisura(m: { cm: number; circa?: boolean }, segno = "≈ ") {
  if (!m.circa || !Number.isFinite(m.cm)) return formatoMisura(m.cm);
  return m.cm < 99.5 ? `${segno}${Math.round(m.cm)} cm` : `${segno}${N1.format(m.cm / 100)} m`;
}

/** La lunghezza del riferimento si scrive con due decimali: 8,56 cm. */
export function formatoRiferimento(mm: number) {
  if (!Number.isFinite(mm) || mm <= 0) return "—";
  return mm < 1000 ? `${N2.format(mm / 10)} cm` : `${N2.format(mm / 1000)} m`;
}

export function formatoCm(cm: number) {
  return Number.isFinite(cm) ? N1.format(cm) : "";
}

export function formatoCoefficiente(mmPerPx: number) {
  return `${N3.format(mmPerPx)} mm per pixel`;
}

export function formatoArea(m2: number) {
  return `${N2.format(m2)} m²`;
}

export function formatoCoordinate(p: Posizione) {
  const lat = `${Math.abs(p.lat).toFixed(6)}° ${p.lat >= 0 ? "N" : "S"}`;
  const lon = `${Math.abs(p.lon).toFixed(6)}° ${p.lon >= 0 ? "E" : "O"}`;
  return `${lat}, ${lon}`;
}

export function formatoMetri(m: number) {
  return m < 1000 ? `${Math.round(m)} m` : `${N1.format(m / 1000)} km`;
}

const GIORNO = new Intl.DateTimeFormat("it-IT", { day: "numeric", month: "long", year: "numeric" });
const ORA = new Intl.DateTimeFormat("it-IT", { hour: "2-digit", minute: "2-digit" });
const DATA = new Intl.DateTimeFormat("it-IT", { day: "numeric", month: "short", year: "numeric" });

export function formatoDataOra(iso: string) {
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? "—" : `${GIORNO.format(d)}, ${ORA.format(d)}`;
}

export function formatoData(iso: string) {
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? "—" : DATA.format(d);
}

/** "2 ore fa", come nell'elenco dei file. */
export function tempoFa(iso: string, adesso = Date.now()) {
  const secondi = Math.max(0, Math.round((adesso - new Date(iso).getTime()) / 1000));
  if (secondi < 60) return "adesso";
  const minuti = Math.round(secondi / 60);
  if (minuti < 60) return minuti === 1 ? "un minuto fa" : `${minuti} minuti fa`;
  const ore = Math.round(minuti / 60);
  if (ore < 24) return ore === 1 ? "un'ora fa" : `${ore} ore fa`;
  const giorni = Math.round(ore / 24);
  if (giorni < 7) return giorni === 1 ? "ieri" : `${giorni} giorni fa`;
  return formatoData(iso);
}

export function formatoPeso(byte: number) {
  if (byte < 1024 * 1024) return `${Math.max(1, Math.round(byte / 1024))} kB`;
  return `${N1.format(byte / 1024 / 1024)} MB`;
}

const VENTI = ["N", "NE", "E", "SE", "S", "SO", "O", "NO"];

export function formatoDirezione(gradi: number) {
  const g = ((Math.round(gradi) % 360) + 360) % 360;
  return `${g}° ${VENTI[Math.round(g / 45) % 8]}`;
}

/** Le tre misure di serie: i nomi che l'app dà alle prime tre, e le righe che nel PDF ci sono sempre. */
export const MISURE_FISSE = ["Larghezza", "Altezza", "Profondità"];

export const NOMI_ORIGINE: Record<Misura["origine"], string> = {
  ar: "Misuratore AR",
  calibrata: "Riferimento sulla foto",
  manuale: "Inserita a mano",
};

/** Se ci sono larghezza e altezza, la superficie in metri quadrati. */
export function superficie(misure: Misura[]) {
  const trova = (nome: string) => misure.find((m) => m.nome.trim().toLowerCase() === nome);
  const l = trova("larghezza");
  const h = trova("altezza");
  if (!l || !h) return null;
  return (l.cm / 100) * (h.cm / 100);
}

/** Vero se la superficie esce da misure solo indicative: allora è indicativa anche lei. */
export function superficieIndicativa(misure: Misura[]) {
  return misure.some((m) => m.circa === true && ["larghezza", "altezza"].includes(m.nome.trim().toLowerCase()));
}

/**
 * Dove mettere l'etichetta lungo ogni quota (0 = primo estremo, 1 = secondo).
 * Di norma a metà; se due quote si incrociano vicino alla metà, come larghezza e altezza
 * di un rettangolo, le etichette si spostano a un quarto, così non si coprono.
 */
export function posizioniQuote(quote: { a: { x: number; y: number }; b: { x: number; y: number } }[], rapporto: number) {
  const meta = quote.map((q) => ({ x: ((q.a.x + q.b.x) / 2) * rapporto, y: (q.a.y + q.b.y) / 2 }));
  return quote.map((_, i) => (meta.some((m, j) => j !== i && Math.hypot(m.x - meta[i].x, m.y - meta[i].y) < 0.16) ? 0.25 : 0.5));
}

/** Distanza in metri tra due punti sulla Terra. */
export function distanzaMetri(a: Posizione, b: Posizione) {
  const R = 6371000;
  const rad = (g: number) => (g * Math.PI) / 180;
  const dLat = rad(b.lat - a.lat);
  const dLon = rad(b.lon - a.lon);
  const s = Math.sin(dLat / 2) ** 2 + Math.cos(rad(a.lat)) * Math.cos(rad(b.lat)) * Math.sin(dLon / 2) ** 2;
  return 2 * R * Math.asin(Math.sqrt(s));
}

export function nomeFile(codice: string, titolo: string) {
  const pulito = titolo
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .replace(/[^a-zA-Z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "")
    .slice(0, 48);
  return `${codice}${pulito ? `-${pulito}` : ""}.pdf`;
}
