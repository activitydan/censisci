import { telaInBlob } from "./immagine";
import { arNativoDisponibile, nativo } from "./nativo";
import type { EstremiAr, Punto } from "./tipi";

/**
 * Misuratore in realtà aumentata (WebXR).
 * Il telefono riconosce le superfici e dà la posizione reale, in metri, del punto
 * al centro dello schermo: la misura è la distanza tra due di questi punti.
 * La scena della fotocamera la disegna il browser; qui si disegnano mirino,
 * linee e quote su una tela trasparente sopra l'immagine.
 */
type Vettore = [number, number, number];
type Segmento = { a: Vettore; b: Vettore };

export type StatoAR = { superficie: boolean; puntoAperto: boolean; segmenti: number; agganciato: boolean };
export type MisuraAR = { cm: number; circa?: boolean; a?: Punto; b?: Punto; spazio?: EstremiAr };
export type EsitoAR = { foto: Blob | null; larghezza: number; altezza: number; misure: MisuraAR[] };

/* eslint-disable @typescript-eslint/no-explicit-any */
type Xr = any;

export async function arDisponibile(): Promise<boolean> {
  // Nell'app installata il misuratore è quello del telefono (ARCore), non quello del browser
  if (nativo) return arNativoDisponibile();
  const xr: Xr = (navigator as Xr).xr;
  if (!xr?.isSessionSupported || !("XRWebGLLayer" in window)) return false;
  try {
    return await xr.isSessionSupported("immersive-ar");
  } catch {
    return false;
  }
}

const distanza = (a: Vettore, b: Vettore) => Math.hypot(a[0] - b[0], a[1] - b[1], a[2] - b[2]);

/** Prodotto di due matrici 4×4 scritte per colonne. */
function moltiplica(a: Float32Array, b: Float32Array) {
  const esito = new Float32Array(16);
  for (let c = 0; c < 4; c++) {
    for (let r = 0; r < 4; r++) {
      esito[c * 4 + r] = a[r] * b[c * 4] + a[4 + r] * b[c * 4 + 1] + a[8 + r] * b[c * 4 + 2] + a[12 + r] * b[c * 4 + 3];
    }
  }
  return esito;
}

const centimetri = (cm: number) => (cm < 99.95 ? `${cm.toFixed(1).replace(".", ",")} cm` : `${(cm / 100).toFixed(2).replace(".", ",")} m`);

export class MisuratoreAR {
  private finita = false;
  private mira: Vettore | null = null;
  private matriceMira: Float32Array | null = null;
  private agganciato = false;
  private aperto: Vettore | null = null;
  private segmenti: Segmento[] = [];
  private proiezione: Float32Array | null = null;
  private attesaScatto: ((e: EsitoAR) => void) | null = null;
  private ultimoStato = "";
  private readonly ctx: CanvasRenderingContext2D;

  private constructor(
    private readonly sessione: Xr,
    private readonly gl: WebGLRenderingContext,
    private readonly spazio: Xr,
    private readonly sorgente: Xr,
    private readonly legame: Xr,
    private readonly tela: HTMLCanvasElement,
    private readonly suStato: (s: StatoAR) => void,
    suFine: () => void,
  ) {
    this.ctx = tela.getContext("2d")!;
    sessione.addEventListener("end", () => {
      this.finita = true;
      this.ctx.clearRect(0, 0, tela.width, tela.height);
      suFine();
    });
    sessione.requestAnimationFrame(this.fotogramma);
  }

  /** Va chiamata dentro il tocco dell'utente: il browser apre la realtà aumentata solo così. */
  static async avvia(radice: HTMLElement, tela: HTMLCanvasElement, suStato: (s: StatoAR) => void, suFine: () => void) {
    const xr: Xr = (navigator as Xr).xr;
    const sessione = await xr.requestSession("immersive-ar", {
      requiredFeatures: ["hit-test", "dom-overlay"],
      optionalFeatures: ["camera-access"],
      domOverlay: { root: radice },
    });
    try {
      const telaGl = document.createElement("canvas");
      const gl = (telaGl.getContext("webgl2", { xrCompatible: true, alpha: true }) ?? telaGl.getContext("webgl", { xrCompatible: true, alpha: true })) as WebGLRenderingContext | null;
      if (!gl) throw new Error("WebGL non disponibile");
      await (gl as Xr).makeXRCompatible?.();
      const Strato = (window as Xr).XRWebGLLayer;
      sessione.updateRenderState({ baseLayer: new Strato(sessione, gl) });
      const spazio = await sessione.requestReferenceSpace("local");
      const spazioVista = await sessione.requestReferenceSpace("viewer");
      const sorgente = await sessione.requestHitTestSource({ space: spazioVista });
      let legame: Xr = null;
      try {
        const Legame = (window as Xr).XRWebGLBinding;
        if (Legame) legame = new Legame(sessione, gl);
      } catch {
        legame = null;
      }
      return new MisuratoreAR(sessione, gl, spazio, sorgente, legame, tela, suStato, suFine);
    } catch (errore) {
      await sessione.end().catch(() => undefined);
      throw errore;
    }
  }

  /** Fissa un punto dove si trova il mirino: il primo apre la misura, il secondo la chiude. */
  segna() {
    if (!this.mira) return;
    const punto: Vettore = [...this.mira];
    if (!this.aperto) this.aperto = punto;
    else {
      if (distanza(this.aperto, punto) > 0.002) this.segmenti.push({ a: this.aperto, b: punto });
      this.aperto = null;
    }
    navigator.vibrate?.(12);
  }

  /** Toglie il punto aperto, oppure l'ultima misura. */
  annulla() {
    if (this.aperto) this.aperto = null;
    else this.segmenti.pop();
  }

  /** Scatta al prossimo fotogramma, così foto e quote appartengono allo stesso istante. */
  scatta(): Promise<EsitoAR> {
    return new Promise((risolvi) => {
      this.attesaScatto = risolvi;
      setTimeout(() => {
        if (this.attesaScatto === risolvi) {
          this.attesaScatto = null;
          risolvi({ foto: null, larghezza: 0, altezza: 0, misure: this.segmenti.map((s) => ({ cm: distanza(s.a, s.b) * 100 })) });
        }
      }, 1500);
    });
  }

  termina() {
    if (this.finita) return;
    this.finita = true;
    try {
      this.sorgente?.cancel?.();
    } catch {
      /* già chiusa */
    }
    void this.sessione.end().catch(() => undefined);
  }

  private proietta(p: Vettore): Punto | null {
    const m = this.proiezione;
    if (!m) return null;
    const w = m[3] * p[0] + m[7] * p[1] + m[11] * p[2] + m[15];
    if (w <= 0.0001) return null;
    const x = (m[0] * p[0] + m[4] * p[1] + m[8] * p[2] + m[12]) / w;
    const y = (m[1] * p[0] + m[5] * p[1] + m[9] * p[2] + m[13]) / w;
    return { x: x * 0.5 + 0.5, y: 1 - (y * 0.5 + 0.5) };
  }

  private fotogramma = (_tempo: number, quadro: Xr) => {
    if (this.finita) return;
    this.sessione.requestAnimationFrame(this.fotogramma);
    const gl = this.gl;
    const strato = this.sessione.renderState.baseLayer;
    gl.bindFramebuffer(gl.FRAMEBUFFER, strato.framebuffer);
    gl.clearColor(0, 0, 0, 0);
    gl.clear(gl.COLOR_BUFFER_BIT);

    const posa = quadro.getViewerPose(this.spazio);
    if (!posa) {
      this.mira = null;
      this.disegna();
      return;
    }
    const vista = posa.views[0];
    this.proiezione = moltiplica(vista.projectionMatrix, vista.transform.inverse.matrix);

    const colpi = quadro.getHitTestResults(this.sorgente);
    const colpo = colpi.length ? colpi[0].getPose(this.spazio) : null;
    if (colpo) {
      const t = colpo.transform;
      this.mira = [t.position.x, t.position.y, t.position.z];
      this.matriceMira = t.matrix;
    } else {
      this.mira = null;
      this.matriceMira = null;
    }

    // Aggancio: se il centro dello schermo è vicino a un punto già fissato, il mirino ci salta sopra
    this.agganciato = false;
    if (this.mira) {
      const largo = this.tela.clientWidth;
      const alto = this.tela.clientHeight;
      const fissati = this.segmenti.flatMap((s) => [s.a, s.b]);
      for (const punto of fissati) {
        if (punto === this.aperto) continue;
        const s = this.proietta(punto);
        if (s && Math.hypot((s.x - 0.5) * largo, (s.y - 0.5) * alto) < 22) {
          this.mira = punto;
          this.agganciato = true;
          break;
        }
      }
    }

    this.disegna();
    if (this.attesaScatto) this.cattura(vista, strato);

    const stato: StatoAR = { superficie: !!this.mira, puntoAperto: !!this.aperto, segmenti: this.segmenti.length, agganciato: this.agganciato };
    const firma = JSON.stringify(stato);
    if (firma !== this.ultimoStato) {
      this.ultimoStato = firma;
      this.suStato(stato);
    }
  };

  private disegna() {
    const tela = this.tela;
    const densita = window.devicePixelRatio || 1;
    const L = tela.clientWidth;
    const H = tela.clientHeight;
    if (tela.width !== Math.round(L * densita) || tela.height !== Math.round(H * densita)) {
      tela.width = Math.round(L * densita);
      tela.height = Math.round(H * densita);
    }
    const c = this.ctx;
    c.setTransform(densita, 0, 0, densita, 0, 0);
    c.clearRect(0, 0, L, H);
    c.lineCap = "round";
    c.lineJoin = "round";

    const linea = (a: Punto, b: Punto, tratteggio: boolean) => {
      c.setLineDash([]);
      c.strokeStyle = "rgba(11,18,38,0.55)";
      c.lineWidth = 5;
      c.beginPath();
      c.moveTo(a.x * L, a.y * H);
      c.lineTo(b.x * L, b.y * H);
      c.stroke();
      c.strokeStyle = "#fff";
      c.lineWidth = 2.5;
      if (tratteggio) c.setLineDash([8, 7]);
      c.beginPath();
      c.moveTo(a.x * L, a.y * H);
      c.lineTo(b.x * L, b.y * H);
      c.stroke();
      c.setLineDash([]);
    };
    const pallino = (p: Punto) => {
      c.beginPath();
      c.arc(p.x * L, p.y * H, 5, 0, Math.PI * 2);
      c.fillStyle = "#fff";
      c.fill();
      c.lineWidth = 2;
      c.strokeStyle = "#2b8cce";
      c.stroke();
    };
    const quota = (a: Punto, b: Punto, testo: string) => {
      c.font = '600 14px "Inter Variable", system-ui, sans-serif';
      const largo = c.measureText(testo).width + 14;
      const verticale = Math.abs(b.y - a.y) * H > Math.abs(b.x - a.x) * L;
      const mx = ((a.x + b.x) / 2) * L;
      const my = ((a.y + b.y) / 2) * H;
      const x = verticale ? (mx + largo + 14 > L ? mx - largo / 2 - 12 : mx + largo / 2 + 12) : mx;
      const y = verticale ? my : my < 40 ? my + 24 : my - 24;
      c.fillStyle = "#fff";
      c.beginPath();
      c.roundRect(x - largo / 2, y - 12, largo, 24, 3);
      c.fill();
      c.fillStyle = "#16203a";
      c.textAlign = "center";
      c.textBaseline = "middle";
      c.fillText(testo, x, y + 0.5);
    };

    for (const s of this.segmenti) {
      const a = this.proietta(s.a);
      const b = this.proietta(s.b);
      if (!a || !b) continue;
      linea(a, b, false);
      pallino(a);
      pallino(b);
      quota(a, b, centimetri(distanza(s.a, s.b) * 100));
    }

    if (this.aperto) {
      const a = this.proietta(this.aperto);
      const b = this.mira ? this.proietta(this.mira) : null;
      if (a && b && this.mira) {
        linea(a, b, true);
        quota(a, b, centimetri(distanza(this.aperto, this.mira) * 100));
      }
      if (a) pallino(a);
    }

    // Mirino: un cerchio di 3 cm appoggiato sulla superficie trovata
    if (this.mira && this.matriceMira && !this.agganciato) {
      const m = this.matriceMira;
      c.beginPath();
      let primo = true;
      for (let i = 0; i <= 36; i++) {
        const angolo = (i / 36) * Math.PI * 2;
        const lx = Math.cos(angolo) * 0.03;
        const lz = Math.sin(angolo) * 0.03;
        const p = this.proietta([m[0] * lx + m[8] * lz + m[12], m[1] * lx + m[9] * lz + m[13], m[2] * lx + m[10] * lz + m[14]]);
        if (!p) continue;
        if (primo) c.moveTo(p.x * L, p.y * H);
        else c.lineTo(p.x * L, p.y * H);
        primo = false;
      }
      c.strokeStyle = "rgba(11,18,38,0.55)";
      c.lineWidth = 4.5;
      c.stroke();
      c.strokeStyle = "#fff";
      c.lineWidth = 2;
      c.stroke();
    }
    if (this.mira) {
      const centro = this.proietta(this.mira);
      if (centro) {
        c.beginPath();
        c.arc(centro.x * L, centro.y * H, this.agganciato ? 9 : 3.5, 0, Math.PI * 2);
        c.fillStyle = this.agganciato ? "#2b8cce" : "#fff";
        c.fill();
        if (this.agganciato) {
          c.lineWidth = 2.5;
          c.strokeStyle = "#fff";
          c.stroke();
        }
      }
    } else {
      // Nessuna superficie: croce tenue al centro
      c.strokeStyle = "rgba(255,255,255,0.7)";
      c.lineWidth = 1.5;
      c.beginPath();
      c.moveTo(L / 2 - 10, H / 2);
      c.lineTo(L / 2 + 10, H / 2);
      c.moveTo(L / 2, H / 2 - 10);
      c.lineTo(L / 2, H / 2 + 10);
      c.stroke();
    }
  }

  /** Legge l'immagine della fotocamera dal fotogramma corrente, se il telefono la concede. */
  private cattura(vista: Xr, strato: Xr) {
    const risolvi = this.attesaScatto!;
    this.attesaScatto = null;
    const dentro = (p: Punto | null) => (p && p.x >= 0 && p.x <= 1 && p.y >= 0 && p.y <= 1 ? p : null);
    const misure: MisuraAR[] = this.segmenti.map((s) => {
      const a = dentro(this.proietta(s.a));
      const b = dentro(this.proietta(s.b));
      const cm = distanza(s.a, s.b) * 100;
      return a && b ? { cm, a, b } : { cm };
    });
    const senzaFoto = () => risolvi({ foto: null, larghezza: 0, altezza: 0, misure: misure.map((m) => ({ cm: m.cm })) });

    const camera = vista.camera;
    if (!camera || !this.legame?.getCameraImage) return senzaFoto();
    const gl = this.gl;
    try {
      const trama = this.legame.getCameraImage(camera);
      const largo: number = camera.width;
      const alto: number = camera.height;
      if (!trama || !largo || !alto) return senzaFoto();
      const cornice = gl.createFramebuffer();
      gl.bindFramebuffer(gl.FRAMEBUFFER, cornice);
      gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, trama, 0);
      const completa = gl.checkFramebufferStatus(gl.FRAMEBUFFER) === gl.FRAMEBUFFER_COMPLETE;
      const pixel = new Uint8Array(largo * alto * 4);
      if (completa) gl.readPixels(0, 0, largo, alto, gl.RGBA, gl.UNSIGNED_BYTE, pixel);
      gl.bindFramebuffer(gl.FRAMEBUFFER, strato.framebuffer);
      gl.deleteFramebuffer(cornice);
      if (!completa) return senzaFoto();

      // La lettura parte dal basso: si ribaltano le righe. Se è tutta nera, la lettura non è riuscita.
      const dritta = new Uint8ClampedArray(largo * alto * 4);
      let luce = 0;
      for (let riga = 0; riga < alto; riga++) {
        const da = (alto - 1 - riga) * largo * 4;
        dritta.set(pixel.subarray(da, da + largo * 4), riga * largo * 4);
      }
      for (let i = 0; i < dritta.length; i += 4) {
        dritta[i + 3] = 255;
        if (i % 4096 === 0) luce += dritta[i] + dritta[i + 1] + dritta[i + 2];
      }
      if (luce === 0) return senzaFoto();
      const tela = document.createElement("canvas");
      tela.width = largo;
      tela.height = alto;
      tela.getContext("2d")!.putImageData(new ImageData(dritta, largo, alto), 0, 0);
      telaInBlob(tela, 0.92).then(
        (foto) => risolvi({ foto, larghezza: largo, altezza: alto, misure }),
        () => senzaFoto(),
      );
    } catch {
      senzaFoto();
    }
  }
}
