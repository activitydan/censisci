import type { jsPDF } from "jspdf";
import { distanzaMetri, formatoCoefficiente, formatoCoordinate, formatoDataOra, formatoDirezione, formatoRiferimento, MISURE_FISSE, scriviMisura } from "./formato";
import { fotoAnnotata } from "./immagine";
import { mappaStatica } from "./mappa-statica";
import type { Calibrazione, GruppoFlag, Impostazioni, Misura, Progetto } from "./tipi";

/**
 * Foglio A4 in millimetri, sul modello delle schede DAT GeoCUP: fascia blu in alto con l'ente e il nome della
 * scheda, filetto rosso, categoria e titolo, le foto al centro una sotto l'altra con la loro didascalia e senza
 * linee di misura sopra, poi le tabelle a righe alterne e in fondo gli avvisi. Un progetto può avere più foto.
 */
const LARGO = 210;
const ALTO = 297;
const MARGINE = 18;
const UTILE = LARGO - MARGINE * 2;
/** La fascia blu e il filetto rosso sotto. */
const ALTO_FASCIA = 24;
const ALTO_FILETTO = 3;
/** Da dove si comincia a scrivere in ogni pagina, e fin dove si arriva: sotto c'è il piè di pagina. */
const CIMA = ALTO_FASCIA + ALTO_FILETTO + 10;
const FONDO = ALTO - 20;

type Rgb = [number, number, number];
const BLU: Rgb = [28, 53, 94];
const ROSSO: Rgb = [190, 60, 45];
const ARDESIA: Rgb = [98, 112, 138];
const TESTO: Rgb = [40, 48, 62];
const RIGA_TINTA: Rgb = [237, 241, 245];
const LINEA: Rgb = [214, 221, 230];
const BIANCO: Rgb = [255, 255, 255];

/** I caratteri di serie del PDF coprono l'alfabeto latino: il resto si porta al segno più vicino. */
function pulisci(testo: string) {
  return testo
    .replace(/[‘’‚]/g, "'")
    .replace(/[“”„]/g, '"')
    .replace(/[–—−]/g, "-")
    .replace(/…/g, "...")
    .replace(/€/g, "EUR")
    .replace(/≈/g, "ca.")
    .replace(/ /g, " ")
    .replace(/[^\n\x20-\x7e¡-ÿ]/g, "");
}

const METRI = new Intl.NumberFormat("it-IT", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
/** La superficie con due decimali, come nelle schede: 12,00 m². */
const area2 = (m2: number) => `${METRI.format(m2)} m²`;
const norma = (nome: string) => nome.trim().toLowerCase();
const trova = (misure: Misura[], nome: string) => misure.find((m) => norma(m.nome) === nome && m.cm > 0);

/** Una foto del progetto con quello che di lei va scritto: didascalia e misure. */
type Elemento = { foto: Blob | undefined; didascalia: string; misure: Misura[]; calibrazione?: Calibrazione; larghezza: number; altezza: number };

/** «5,80 × 0,75 m» e la superficie, se la foto ha larghezza e altezza. */
function dimensioni(misure: Misura[]) {
  const l = trova(misure, "larghezza");
  const h = trova(misure, "altezza");
  if (!l || !h) return null;
  const circa = l.circa || h.circa ? "ca. " : "";
  return { testo: `${circa}${METRI.format(l.cm / 100)} × ${METRI.format(h.cm / 100)} m`, area: (l.cm / 100) * (h.cm / 100), circa: !!circa };
}

class Foglio {
  /** Dove si scrive adesso, nella pagina in corso. */
  y = CIMA;

  constructor(readonly doc: jsPDF) {}

  carattere(corpo: number, peso: "normal" | "bold", colore: Rgb) {
    this.doc.setFont("helvetica", peso);
    this.doc.setFontSize(corpo);
    this.doc.setTextColor(...colore);
  }

  righe(testo: string, larghezza: number) {
    return this.doc.splitTextToSize(pulisci(testo), larghezza) as string[];
  }

  /** Se sotto non ci sono `serve` millimetri, si passa alla pagina dopo. */
  spazio(serve: number) {
    if (this.y + serve <= FONDO) return;
    this.doc.addPage();
    this.y = CIMA;
  }

  /** Un paragrafo che va a capo da solo e, se serve, continua nella pagina dopo. */
  paragrafo(testo: string, corpo: number, colore: Rgb, peso: "normal" | "bold" = "normal") {
    const interlinea = corpo * 0.46;
    this.carattere(corpo, peso, colore);
    for (const riga of this.righe(testo, UTILE)) {
      this.spazio(interlinea);
      this.carattere(corpo, peso, colore);
      this.doc.text(riga, MARGINE, this.y + corpo * 0.3);
      this.y += interlinea;
    }
  }

  /**
   * Tabella a righe alterne. `quote` dice quanta parte della larghezza prende ogni colonna.
   * La riga dei titoli si ripete se la tabella continua nella pagina dopo.
   */
  tabella(titoli: string[], quote: number[], righe: string[][], forte?: number) {
    const dentro = 3;
    const interlinea = 4;
    const x = quote.map((_, i) => MARGINE + UTILE * quote.slice(0, i).reduce((a, b) => a + b, 0));
    const larghe = quote.map((q) => UTILE * q - dentro * 2);
    const testata = () => {
      this.doc.setFillColor(...RIGA_TINTA);
      this.doc.rect(MARGINE, this.y, UTILE, 7.4, "F");
      this.carattere(8.5, "normal", TESTO);
      titoli.forEach((t, i) => this.doc.text(t, x[i] + dentro, this.y + 4.8));
      this.y += 7.4;
      this.linea();
    };
    this.spazio(7.4 * 2);
    testata();
    righe.forEach((riga, n) => {
      const grassetto = forte === n;
      this.carattere(8.5, grassetto ? "bold" : "normal", TESTO);
      const celle = riga.map((cella, i) => this.righe(cella || "-", larghe[i]));
      const alta = 7.4 + (Math.max(...celle.map((c) => c.length)) - 1) * interlinea;
      if (this.y + alta > FONDO) {
        this.doc.addPage();
        this.y = CIMA;
        testata();
      }
      if (n % 2 === 1) {
        this.doc.setFillColor(...RIGA_TINTA);
        this.doc.rect(MARGINE, this.y, UTILE, alta, "F");
      }
      this.carattere(8.5, grassetto ? "bold" : "normal", TESTO);
      celle.forEach((linee, i) => linee.forEach((l, k) => this.doc.text(l, x[i] + dentro, this.y + 4.8 + k * interlinea)));
      this.y += alta;
      this.linea();
    });
  }

  private linea() {
    this.doc.setDrawColor(...LINEA);
    this.doc.setLineWidth(0.2);
    this.doc.line(MARGINE, this.y, LARGO - MARGINE, this.y);
  }
}

/** Fino a quanto può essere alta una foto, in millimetri, e quante ne stanno in una riga: dipende da quante sono. */
function misuraFoto(quante: number) {
  if (quante <= 1) return { alta: 84, perRiga: 1 };
  if (quante === 2) return { alta: 62, perRiga: 1 };
  if (quante === 3) return { alta: 45, perRiga: 1 };
  return { alta: 58, perRiga: 2 };
}

export async function generaPdf(p: Progetto, foto: Blob, altre: (Blob | undefined)[], gruppi: GruppoFlag[], impostazioni: Impostazioni): Promise<Blob> {
  const { jsPDF: Pdf } = await import("jspdf");
  const doc = new Pdf({ unit: "mm", format: "a4", compress: true });
  const titolo = pulisci(p.titolo).trim() || p.codice;
  const ente = pulisci(impostazioni.ente).trim();
  const sottoEnte = pulisci(impostazioni.sottoEnte ?? "").trim();
  const tipoScheda = pulisci(impostazioni.tipoScheda ?? "").trim() || "Scheda di censimento";
  const rilevatore = pulisci(impostazioni.operatore).trim();
  doc.setProperties({ title: `${p.codice} - ${titolo}`, subject: tipoScheda, author: rilevatore || ente || "Censisci", creator: "Censisci" });

  const f = new Foglio(doc);
  const m = p.meta;
  const scelte = gruppi.map((g) => ({ gruppo: g, voci: p.flag[g.id] ?? [] })).filter((s) => s.voci.length > 0);

  // Sopra il titolo, in piccolo: le voci dei primi due menu scelti («PUBBLICITÀ · Z2 ASSE COMMERCIALE»)
  const categoria = scelte.slice(0, 2).map((s) => s.voci.join(", ")).join(" · ");
  if (categoria) {
    f.carattere(8.5, "bold", ARDESIA);
    doc.text(f.righe(categoria.toUpperCase(), UTILE)[0], MARGINE, f.y);
    f.y += 5.6;
  }
  f.carattere(17, "bold", BLU);
  for (const riga of f.righe(titolo, UTILE).slice(0, 2)) {
    doc.text(riga, MARGINE, f.y + 1.6);
    f.y += 7.2;
  }
  // Le note della scheda fanno da descrizione, sotto il titolo
  if (p.note.trim()) {
    f.y += 0.6;
    f.paragrafo(p.note.trim(), 8.5, TESTO);
  }
  f.y += 4;

  // Le foto: intere, al centro, ognuna con la sua didascalia. Le linee di misura ci sono solo se la scheda le chiede
  const elementi: Elemento[] = [
    { foto, didascalia: p.didascalia ?? "", misure: p.misure, calibrazione: p.calibrazione, larghezza: m.larghezza, altezza: m.altezza },
    ...(p.altre ?? []).map((a, i) => ({ foto: altre[i], didascalia: a.didascalia, misure: a.misure, calibrazione: a.calibrazione, larghezza: a.meta.larghezza, altezza: a.meta.altezza })),
  ];
  const visibili = elementi.filter((e) => e.foto);
  const { alta, perRiga } = misuraFoto(visibili.length);
  const cella = (UTILE - (perRiga - 1) * 6) / perRiga;
  for (let i = 0; i < visibili.length; i += perRiga) {
    const fila = await Promise.all(
      visibili.slice(i, i + perRiga).map(async (e) => {
        const { tela, larghezza, altezza } = await fotoAnnotata(e.foto!, p.conLinee ? e.misure : [], p.conLinee ? e.calibrazione : undefined, 1600);
        const scala = Math.min(cella / larghezza, alta / altezza);
        f.carattere(7, "normal", ARDESIA);
        return { dati: tela.toDataURL("image/jpeg", 0.85), l: larghezza * scala, h: altezza * scala, righe: e.didascalia.trim() ? f.righe(e.didascalia.trim(), cella) : [] };
      }),
    );
    const altaFila = Math.max(...fila.map((x) => x.h));
    const altaScritta = Math.max(...fila.map((x) => x.righe.length)) * 3.1;
    f.spazio(altaFila + altaScritta + 3);
    // Una fila non piena resta al centro del foglio
    const inizio = MARGINE + (UTILE - (fila.length * cella + (fila.length - 1) * 6)) / 2;
    fila.forEach((x, k) => {
      const centro = inizio + k * (cella + 6) + cella / 2;
      doc.addImage(x.dati, "JPEG", centro - x.l / 2, f.y + (altaFila - x.h), x.l, x.h, undefined, "FAST");
      f.carattere(7, "normal", ARDESIA);
      x.righe.forEach((r, n) => doc.text(r, centro, f.y + altaFila + 3 + n * 3.1, { align: "center" }));
    });
    f.y += altaFila + altaScritta + 3.4;
  }
  f.y += 1.5;

  // Con più foto: una tabella degli elementi, uno per foto, con dimensioni e superficie, e il totale
  const piuFoto = elementi.length > 1;
  if (piuFoto) {
    const righe: string[][] = [];
    let totale = 0;
    let circa = false;
    elementi.forEach((e, i) => {
      const nome = e.didascalia.trim() || `Foto ${i + 1}`;
      const d = dimensioni(e.misure);
      if (d) {
        righe.push([nome, d.testo, `${d.circa ? "ca. " : ""}${area2(d.area)}`]);
        totale += d.area;
        circa ||= d.circa;
      }
      // Le misure che non fanno una superficie (una sola dimensione, la profondità, quelle con un nome proprio)
      for (const mis of e.misure) {
        if (!(mis.cm > 0) || (d && ["larghezza", "altezza"].includes(norma(mis.nome)))) continue;
        righe.push([`${nome} - ${pulisci(mis.nome).trim() || "Misura"}`, scriviMisura(mis, "ca. "), "-"]);
      }
    });
    if (righe.length) {
      const conTotale = totale > 0;
      if (conTotale) righe.push(["TOTALE", "-", `${circa ? "ca. " : ""}${area2(totale)}`]);
      f.tabella(["Elemento", "Dimensioni", "Superficie"], [0.43, 0.31, 0.26], righe, conTotale ? righe.length - 1 : undefined);
      f.y += 5;
    }
  }

  // La tabella dei dati: classificazione, misure (se la foto è una sola), luogo e posizione
  const dati: string[][] = [];
  for (const s of scelte) dati.push([s.gruppo.nome, s.voci.join(", ")]);
  if (!piuFoto) {
    const messe = new Set<string>();
    for (const nome of MISURE_FISSE) {
      const mis = p.misure.find((x) => norma(x.nome) === norma(nome));
      if (mis) messe.add(mis.id);
      // Larghezza e altezza ci sono sempre; la profondità solo se è stata presa
      if (mis && mis.cm > 0) dati.push([nome, scriviMisura(mis, "ca. ")]);
      else if (nome !== "Profondità") dati.push([nome, "-"]);
    }
    for (const mis of p.misure) if (!messe.has(mis.id) && mis.cm > 0) dati.push([pulisci(mis.nome).trim() || "Misura", scriviMisura(mis, "ca. ")]);
    const d = dimensioni(p.misure);
    if (d) dati.push(["Superficie (larghezza × altezza)", `${d.circa ? "ca. " : ""}${area2(d.area)}`]);
  }
  if (p.luogo.trim()) dati.push(["Ubicazione", p.luogo.trim()]);
  let mappa: string | null = null;
  if (m.posizione) {
    mappa = await mappaStatica(m.posizione.lat, m.posizione.lon);
    dati.push(["Coordinate (WGS84)", formatoCoordinate(m.posizione)]);
    const spostamento = m.posizioneOriginale ? distanzaMetri(m.posizioneOriginale, m.posizione) : 0;
    // La precisione vale solo per il punto letto dal GPS: se è stato spostato a mano non si scrive
    if (m.posizioneOriginale && spostamento < 0.5 && m.posizione.precisione != null) dati.push(["Precisione del GPS", `± ${Math.round(m.posizione.precisione)} m`]);
  } else {
    dati.push(["Coordinate", "Posizione non rilevata"]);
  }
  if (m.direzione !== undefined) dati.push(["Direzione di ripresa", formatoDirezione(m.direzione)]);
  dati.push(["Data del rilievo", formatoDataOra(m.scattata)]);
  if (rilevatore) dati.push(["Rilevatore", rilevatore]);
  f.tabella(["Dato oggetto", "Valore"], [0.48, 0.52], dati);
  f.y += 6;

  // Gli avvisi delle voci scelte, scritti da chi ha creato i menu, e le postille sulle misure
  for (const s of scelte) {
    for (const voce of s.voci) {
      const avviso = s.gruppo.avvisi?.[voce]?.trim();
      if (!avviso) continue;
      f.paragrafo(`${voce}: ${avviso}`, 8.5, TESTO);
      f.y += 2;
    }
  }
  const postille: string[] = [];
  const tutte = elementi.flatMap((e) => e.misure);
  if (tutte.some((x) => x.circa && x.cm > 0)) postille.push("Le misure precedute da «ca.» sono indicative: l'oggetto era lontano e vanno verificate.");
  if (p.calibrazione) postille.push(`Misure prese sulla foto con un riferimento di ${formatoRiferimento(p.calibrazione.mm)} (${formatoCoefficiente(p.calibrazione.mmPerPx)}).`);
  if (postille.length) f.paragrafo(postille.join(" "), 7.5, ARDESIA);

  // La mappa del punto, se c'è la posizione: piccola, in fondo
  if (mappa) {
    const largaMappa = 84;
    const altaMappa = largaMappa * (420 / 640);
    f.y += 4;
    f.spazio(altaMappa + 5);
    doc.addImage(mappa, "JPEG", MARGINE, f.y, largaMappa, altaMappa, undefined, "FAST");
    doc.setDrawColor(...LINEA);
    doc.setLineWidth(0.2);
    doc.rect(MARGINE, f.y, largaMappa, altaMappa);
    f.carattere(7, "normal", ARDESIA);
    doc.text("Posizione del rilievo.", MARGINE, f.y + altaMappa + 3.2);
    f.y += altaMappa + 5;
  }

  // Fascia in alto e piè di pagina, uguali in ogni pagina
  const pagine = doc.getNumberOfPages();
  for (let i = 1; i <= pagine; i++) {
    doc.setPage(i);
    doc.setFillColor(...BLU);
    doc.rect(0, 0, LARGO, ALTO_FASCIA, "F");
    doc.setFillColor(...ROSSO);
    doc.rect(0, ALTO_FASCIA, LARGO, ALTO_FILETTO, "F");
    f.carattere(13, "bold", BIANCO);
    doc.text(f.righe((ente || "Censisci").toUpperCase(), 108)[0], MARGINE - 2, sottoEnte ? 10.4 : 13.6);
    if (sottoEnte) {
      f.carattere(7, "normal", BIANCO);
      doc.text(f.righe(sottoEnte, 108)[0], MARGINE - 2, 17);
    }
    f.carattere(7.5, "bold", BIANCO);
    doc.text(`${tipoScheda.toUpperCase()} · ${p.codice}`, LARGO - MARGINE + 2, 10.4, { align: "right" });
    f.carattere(7, "normal", BIANCO);
    doc.text(formatoDataOra(m.scattata), LARGO - MARGINE + 2, 17, { align: "right" });

    doc.setDrawColor(...LINEA);
    doc.setLineWidth(0.25);
    doc.line(MARGINE - 2, ALTO - 13, LARGO - MARGINE + 2, ALTO - 13);
    f.carattere(7, "normal", ARDESIA);
    doc.text(`${p.codice} · ${titolo}`.slice(0, 90), MARGINE - 2, ALTO - 8.6);
    doc.text(`Pagina ${i} di ${pagine}`, LARGO - MARGINE + 2, ALTO - 8.6, { align: "right" });
  }

  return doc.output("blob");
}
