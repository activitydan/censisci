import type { EstremiAr, Punto, Vettore3, VistaAr } from "./tipi";

/**
 * Geometria delle misure prese in realtà aumentata.
 * Allo scatto il telefono consegna, per ogni estremo, il punto nello spazio (in metri) e com'è girata
 * la superficie su cui poggia, più la matrice con cui guardava la scena. Con questi dati un estremo si
 * può spostare sulla foto: il punto nuovo è dove la retta che passa per quel pixel incontra la stessa superficie.
 */

/** Sotto questo coseno la retta sfiora la superficie (meno di 3 gradi): l'incontro non è affidabile. */
const RADENTE = 0.05;
/** Oltre questa distanza dal telefono, in metri, il punto non è credibile. */
const LONTANO = 60;

const sottrai = (a: Vettore3, b: Vettore3): Vettore3 => [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
const scalare = (a: Vettore3, b: Vettore3) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
const lunghezza = (a: Vettore3) => Math.hypot(a[0], a[1], a[2]);

/** Distanza in metri tra due punti dello spazio. */
export function distanza3(a: Vettore3, b: Vettore3) {
  return lunghezza(sottrai(a, b));
}

/** Inversa di una matrice 4×4. Nulla se la matrice non si può invertire. */
export function inversa4(m: ArrayLike<number>): number[] | null {
  if (m.length !== 16) return null;
  const i = new Array<number>(16);
  i[0] = m[5] * m[10] * m[15] - m[5] * m[11] * m[14] - m[9] * m[6] * m[15] + m[9] * m[7] * m[14] + m[13] * m[6] * m[11] - m[13] * m[7] * m[10];
  i[4] = -m[4] * m[10] * m[15] + m[4] * m[11] * m[14] + m[8] * m[6] * m[15] - m[8] * m[7] * m[14] - m[12] * m[6] * m[11] + m[12] * m[7] * m[10];
  i[8] = m[4] * m[9] * m[15] - m[4] * m[11] * m[13] - m[8] * m[5] * m[15] + m[8] * m[7] * m[13] + m[12] * m[5] * m[11] - m[12] * m[7] * m[9];
  i[12] = -m[4] * m[9] * m[14] + m[4] * m[10] * m[13] + m[8] * m[5] * m[14] - m[8] * m[6] * m[13] - m[12] * m[5] * m[10] + m[12] * m[6] * m[9];
  i[1] = -m[1] * m[10] * m[15] + m[1] * m[11] * m[14] + m[9] * m[2] * m[15] - m[9] * m[3] * m[14] - m[13] * m[2] * m[11] + m[13] * m[3] * m[10];
  i[5] = m[0] * m[10] * m[15] - m[0] * m[11] * m[14] - m[8] * m[2] * m[15] + m[8] * m[3] * m[14] + m[12] * m[2] * m[11] - m[12] * m[3] * m[10];
  i[9] = -m[0] * m[9] * m[15] + m[0] * m[11] * m[13] + m[8] * m[1] * m[15] - m[8] * m[3] * m[13] - m[12] * m[1] * m[11] + m[12] * m[3] * m[9];
  i[13] = m[0] * m[9] * m[14] - m[0] * m[10] * m[13] - m[8] * m[1] * m[14] + m[8] * m[2] * m[13] + m[12] * m[1] * m[10] - m[12] * m[2] * m[9];
  i[2] = m[1] * m[6] * m[15] - m[1] * m[7] * m[14] - m[5] * m[2] * m[15] + m[5] * m[3] * m[14] + m[13] * m[2] * m[7] - m[13] * m[3] * m[6];
  i[6] = -m[0] * m[6] * m[15] + m[0] * m[7] * m[14] + m[4] * m[2] * m[15] - m[4] * m[3] * m[14] - m[12] * m[2] * m[7] + m[12] * m[3] * m[6];
  i[10] = m[0] * m[5] * m[15] - m[0] * m[7] * m[13] - m[4] * m[1] * m[15] + m[4] * m[3] * m[13] + m[12] * m[1] * m[7] - m[12] * m[3] * m[5];
  i[14] = -m[0] * m[5] * m[14] + m[0] * m[6] * m[13] + m[4] * m[1] * m[14] - m[4] * m[2] * m[13] - m[12] * m[1] * m[6] + m[12] * m[2] * m[5];
  i[3] = -m[1] * m[6] * m[11] + m[1] * m[7] * m[10] + m[5] * m[2] * m[11] - m[5] * m[3] * m[10] - m[9] * m[2] * m[7] + m[9] * m[3] * m[6];
  i[7] = m[0] * m[6] * m[11] - m[0] * m[7] * m[10] - m[4] * m[2] * m[11] + m[4] * m[3] * m[10] + m[8] * m[2] * m[7] - m[8] * m[3] * m[6];
  i[11] = -m[0] * m[5] * m[11] + m[0] * m[7] * m[9] + m[4] * m[1] * m[11] - m[4] * m[3] * m[9] - m[8] * m[1] * m[7] + m[8] * m[3] * m[5];
  i[15] = m[0] * m[5] * m[10] - m[0] * m[6] * m[9] - m[4] * m[1] * m[10] + m[4] * m[2] * m[9] + m[8] * m[1] * m[6] - m[8] * m[2] * m[5];
  const det = m[0] * i[0] + m[1] * i[4] + m[2] * i[8] + m[3] * i[12];
  if (!Number.isFinite(det) || Math.abs(det) < 1e-18) return null;
  return i.map((v) => v / det);
}

/** Applica una matrice 4×4 per colonne a un punto e divide per la quarta coordinata. */
function applica(m: ArrayLike<number>, x: number, y: number, z: number): Vettore3 | null {
  const w = m[3] * x + m[7] * y + m[11] * z + m[15];
  if (!Number.isFinite(w) || Math.abs(w) < 1e-12) return null;
  return [(m[0] * x + m[4] * y + m[8] * z + m[12]) / w, (m[1] * x + m[5] * y + m[9] * z + m[13]) / w, (m[2] * x + m[6] * y + m[10] * z + m[14]) / w];
}

/** Dove cade sulla foto un punto dello spazio. Nullo se sta dietro al telefono. */
export function sullaFoto(vp: ArrayLike<number>, p: Vettore3): Punto | null {
  const w = vp[3] * p[0] + vp[7] * p[1] + vp[11] * p[2] + vp[15];
  if (!(w > 1e-6)) return null;
  const x = (vp[0] * p[0] + vp[4] * p[1] + vp[8] * p[2] + vp[12]) / w;
  const y = (vp[1] * p[0] + vp[5] * p[1] + vp[9] * p[2] + vp[13]) / w;
  return { x: x * 0.5 + 0.5, y: 0.5 - y * 0.5 };
}

export type Retta = { origine: Vettore3; direzione: Vettore3 };

/** Retta che esce dal telefono passando per un punto della foto. `inversa` è l'inversa della matrice di vista. */
export function rettaDaFoto(inversa: ArrayLike<number>, p: Punto): Retta | null {
  const x = p.x * 2 - 1;
  const y = 1 - p.y * 2;
  // Due punti della stessa retta, uno vicino al telefono e uno poco più in là
  const vicino = applica(inversa, x, y, -1);
  const oltre = applica(inversa, x, y, 0);
  if (!vicino || !oltre) return null;
  const d = sottrai(oltre, vicino);
  const l = lunghezza(d);
  if (!(l > 1e-9)) return null;
  return { origine: vicino, direzione: [d[0] / l, d[1] / l, d[2] / l] };
}

/** Punto in cui una retta incontra il piano che passa per `punto` con normale `normale`. Nullo se lo sfiora o lo incontra alle spalle. */
export function incontro(r: Retta, punto: Vettore3, normale: Vettore3): Vettore3 | null {
  const n = lunghezza(normale);
  if (!(n > 1e-9)) return null;
  const coseno = scalare(r.direzione, normale) / n;
  if (!(Math.abs(coseno) >= RADENTE)) return null;
  const t = scalare(sottrai(punto, r.origine), normale) / n / coseno;
  if (!(t > 0 && t < LONTANO)) return null;
  return [r.origine[0] + r.direzione[0] * t, r.origine[1] + r.direzione[1] * t, r.origine[2] + r.direzione[2] * t];
}

/** Direzione in cui guardava il telefono: la retta che passa per il centro della foto. */
function versoLaScena(inversa: ArrayLike<number>): Vettore3 | null {
  return rettaDaFoto(inversa, { x: 0.5, y: 0.5 })?.direzione ?? null;
}

/**
 * Sposta sulla foto un estremo di una misura AR e ricalcola la lunghezza.
 * Il punto scorre sulla superficie rilevata sotto di lui; se il telefono non ne ha dato l'orientamento,
 * scorre su un piano rivolto verso il telefono, che per piccoli ritocchi è una buona approssimazione.
 * Nullo se in quel punto della foto la superficie non si incontra: l'estremo resta dov'era.
 */
export function spostaEstremo(inversa: ArrayLike<number>, ar: EstremiAr, estremo: "a" | "b", p: Punto): { ar: EstremiAr; cm: number } | null {
  const retta = rettaDaFoto(inversa, p);
  if (!retta) return null;
  const normale = (estremo === "a" ? ar.na : ar.nb) ?? versoLaScena(inversa);
  if (!normale) return null;
  const nuovo = incontro(retta, ar[estremo], normale);
  if (!nuovo) return null;
  const altro = estremo === "a" ? ar.b : ar.a;
  return { ar: { ...ar, [estremo]: nuovo }, cm: distanza3(nuovo, altro) * 100 };
}

const eVettore = (v: unknown): v is Vettore3 => Array.isArray(v) && v.length === 3 && v.every((n) => typeof n === "number" && Number.isFinite(n));

/** Controlla quello che arriva dal telefono: se manca qualcosa la misura resta valida, ma non si potrà spostare. */
export function estremiValidi(v: unknown): EstremiAr | undefined {
  if (!v || typeof v !== "object") return undefined;
  const o = v as Record<string, unknown>;
  if (!eVettore(o.a) || !eVettore(o.b)) return undefined;
  const esito: EstremiAr = { a: o.a, b: o.b };
  if (eVettore(o.na) && lunghezza(o.na) > 0.5) esito.na = o.na;
  if (eVettore(o.nb) && lunghezza(o.nb) > 0.5) esito.nb = o.nb;
  return esito;
}

export function vistaValida(v: unknown): VistaAr | undefined {
  if (!Array.isArray(v) || v.length !== 16 || !v.every((n) => typeof n === "number" && Number.isFinite(n))) return undefined;
  return inversa4(v) ? { vp: v } : undefined;
}
