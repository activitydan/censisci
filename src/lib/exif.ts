import type { Posizione } from "./tipi";

/**
 * Lettura dei metadati EXIF di un JPEG (data, apparecchio, ottica, GPS).
 * Serve per le foto scelte dalla galleria; quelle scattate dall'app
 * prendono i dati direttamente dal telefono.
 */
export type DatiExif = {
  data?: string;
  posizione?: Posizione;
  direzione?: number;
  voci: Record<string, string>;
};

type Valore = number | string | number[];

export async function leggiExif(file: Blob): Promise<DatiExif> {
  const vuoto: DatiExif = { voci: {} };
  try {
    const vista = new DataView(await file.slice(0, 512 * 1024).arrayBuffer());
    if (vista.byteLength < 4 || vista.getUint16(0) !== 0xffd8) return vuoto;
    let p = 2;
    while (p + 4 < vista.byteLength) {
      const segno = vista.getUint16(p);
      const lungo = vista.getUint16(p + 2);
      if (segno === 0xffe1 && vista.getUint32(p + 4) === 0x45786966) return interpreta(vista, p + 10);
      if ((segno & 0xff00) !== 0xff00 || segno === 0xffda) break;
      p += 2 + lungo;
    }
  } catch {
    /* file illeggibile: nessun metadato */
  }
  return vuoto;
}

function interpreta(v: DataView, base: number): DatiExif {
  const piccolo = v.getUint16(base) === 0x4949;
  const u16 = (o: number) => v.getUint16(o, piccolo);
  const u32 = (o: number) => v.getUint32(o, piccolo);

  function cartella(inizio: number) {
    const voci = new Map<number, Valore>();
    if (inizio <= 0 || base + inizio + 2 > v.byteLength) return voci;
    const quante = u16(base + inizio);
    for (let i = 0; i < quante; i++) {
      const o = base + inizio + 2 + i * 12;
      if (o + 12 > v.byteLength) break;
      const etichetta = u16(o);
      const tipo = u16(o + 2);
      const n = u32(o + 4);
      const lato = [0, 1, 1, 2, 4, 8, 1, 1, 2, 4, 8][tipo] ?? 0;
      if (!lato) continue;
      const dove = lato * n > 4 ? base + u32(o + 8) : o + 8;
      if (dove + lato * n > v.byteLength) continue;
      if (tipo === 2) {
        let testo = "";
        for (let k = 0; k < n; k++) {
          const c = v.getUint8(dove + k);
          if (c === 0) break;
          testo += String.fromCharCode(c);
        }
        voci.set(etichetta, testo.trim());
        continue;
      }
      const numeri: number[] = [];
      for (let k = 0; k < n && k < 8; k++) {
        const q = dove + k * lato;
        if (tipo === 3) numeri.push(u16(q));
        else if (tipo === 4) numeri.push(u32(q));
        else if (tipo === 5) numeri.push(u32(q) / (u32(q + 4) || 1));
        else if (tipo === 10) numeri.push(v.getInt32(q, piccolo) / (v.getInt32(q + 4, piccolo) || 1));
        else numeri.push(v.getUint8(q));
      }
      voci.set(etichetta, numeri.length === 1 ? numeri[0] : numeri);
    }
    return voci;
  }

  const principale = cartella(u32(base + 4));
  const scatto = cartella(Number(principale.get(0x8769) ?? 0));
  const gps = cartella(Number(principale.get(0x8825) ?? 0));
  const esito: DatiExif = { voci: {} };
  const testo = (x: Valore | undefined) => (typeof x === "string" && x ? x : undefined);
  const num = (x: Valore | undefined) => (typeof x === "number" && Number.isFinite(x) ? x : undefined);

  const marca = testo(principale.get(0x010f));
  const modello = testo(principale.get(0x0110));
  if (marca || modello) esito.voci["Apparecchio"] = [marca, modello && marca && modello.startsWith(marca) ? modello.slice(marca.length).trim() : modello].filter(Boolean).join(" ");
  const obiettivo = testo(scatto.get(0xa434));
  if (obiettivo) esito.voci["Obiettivo"] = obiettivo;
  const focale = num(scatto.get(0x920a));
  const focale35 = num(scatto.get(0xa405));
  if (focale) esito.voci["Focale"] = `${Math.round(focale * 10) / 10} mm${focale35 ? ` (${focale35} mm equivalenti)` : ""}`;
  const diaframma = num(scatto.get(0x829d));
  if (diaframma) esito.voci["Diaframma"] = `f/${Math.round(diaframma * 10) / 10}`;
  const tempo = num(scatto.get(0x829a));
  if (tempo) esito.voci["Tempo di posa"] = tempo >= 1 ? `${tempo} s` : `1/${Math.round(1 / tempo)} s`;
  const iso = scatto.get(0x8827);
  const isoN = Array.isArray(iso) ? iso[0] : num(iso);
  if (isoN) esito.voci["ISO"] = String(isoN);

  const quando = testo(scatto.get(0x9003)) ?? testo(principale.get(0x0132));
  const m = quando?.match(/^(\d{4}):(\d{2}):(\d{2}) (\d{2}):(\d{2}):(\d{2})/);
  if (m) {
    const d = new Date(+m[1], +m[2] - 1, +m[3], +m[4], +m[5], +m[6]);
    if (!Number.isNaN(d.getTime())) esito.data = d.toISOString();
  }

  const gradi = (x: Valore | undefined) => (Array.isArray(x) && x.length >= 3 ? x[0] + x[1] / 60 + x[2] / 3600 : undefined);
  const lat = gradi(gps.get(2));
  const lon = gradi(gps.get(4));
  if (lat !== undefined && lon !== undefined && (lat !== 0 || lon !== 0)) {
    const quota = num(gps.get(6));
    const sotto = num(gps.get(5)) === 1;
    esito.posizione = {
      lat: gps.get(1) === "S" ? -lat : lat,
      lon: gps.get(3) === "W" ? -lon : lon,
      precisione: num(gps.get(0x1f)),
      altitudine: quota === undefined ? null : sotto ? -quota : quota,
    };
  }
  const verso = num(gps.get(0x11));
  if (verso !== undefined) esito.direzione = verso;
  return esito;
}
