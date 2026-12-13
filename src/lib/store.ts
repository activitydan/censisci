import { create } from "zustand";
import { archivio } from "./archivio";
import { miniatura } from "./immagine";
import type { Calibrazione, FotoAggiunta, GruppoFlag, Impostazioni, Metadati, Misura, Progetto, VistaAr } from "./tipi";
import { nuovoId } from "./utils";

const IMPOSTAZIONI_INIZIALI: Impostazioni = { ente: "", operatore: "", contatore: 0, vista: "griglia", formato: "intero" };

type NuovoProgetto = {
  foto: Blob;
  meta: Metadati;
  misure?: Misura[];
  calibrazione?: Calibrazione;
  vistaAr?: VistaAr;
};

type Stato = {
  pronto: boolean;
  errore: string | null;
  progetti: Progetto[];
  gruppi: GruppoFlag[];
  impostazioni: Impostazioni;
  carica: () => Promise<void>;
  creaProgetto: (dati: NuovoProgetto) => Promise<Progetto>;
  /** Aggiunge una foto a un progetto che c'è già. Nullo se il progetto non c'è più. */
  aggiungiFoto: (id: string, dati: NuovoProgetto) => Promise<FotoAggiunta | null>;
  togliFoto: (id: string, aggiunta: string) => Promise<void>;
  aggiornaProgetto: (id: string, modifiche: Partial<Progetto>) => Promise<void>;
  aggiornaMiniatura: (id: string) => Promise<void>;
  duplicaProgetto: (id: string) => Promise<Progetto | null>;
  eliminaProgetto: (id: string) => Promise<void>;
  salvaGruppo: (g: GruppoFlag) => Promise<void>;
  eliminaGruppo: (id: string) => Promise<void>;
  salvaImpostazioni: (modifiche: Partial<Impostazioni>) => Promise<void>;
};

const codice = (n: number) => `CS-${String(n).padStart(4, "0")}`;

export const useArchivio = create<Stato>((set, get) => ({
  pronto: false,
  errore: null,
  progetti: [],
  gruppi: [],
  impostazioni: IMPOSTAZIONI_INIZIALI,

  async carica() {
    try {
      const [progetti, gruppi, impostazioni, ordine] = await Promise.all([
        archivio.progetti(),
        archivio.gruppi(),
        archivio.impostazioni(),
        archivio.ordineGruppi(),
      ]);
      const posto = (id: string) => {
        const i = (ordine ?? []).indexOf(id);
        return i < 0 ? Number.MAX_SAFE_INTEGER : i;
      };
      set({
        pronto: true,
        progetti,
        gruppi: gruppi.sort((a, b) => posto(a.id) - posto(b.id)),
        impostazioni: { ...IMPOSTAZIONI_INIZIALI, ...impostazioni },
      });
      // Chiede al telefono di non cancellare l'archivio quando lo spazio scarseggia
      void navigator.storage?.persist?.().catch(() => undefined);
    } catch {
      set({ pronto: true, errore: "L'archivio del telefono non si apre. Controlla che il browser non sia in navigazione privata." });
    }
  },

  async creaProgetto({ foto, meta, misure = [], calibrazione, vistaAr }) {
    const { impostazioni } = get();
    const contatore = impostazioni.contatore + 1;
    const adesso = new Date().toISOString();
    const progetto: Progetto = {
      id: nuovoId(),
      codice: codice(contatore),
      titolo: `Censimento ${contatore}`,
      luogo: "",
      note: "",
      creato: adesso,
      modificato: adesso,
      fotoId: nuovoId(),
      miniatura: await miniatura(foto, misure),
      misure,
      calibrazione,
      ...(vistaAr ? { vistaAr } : {}),
      flag: {},
      meta,
    };
    await archivio.salvaFoto(progetto.fotoId, foto);
    await archivio.salvaProgetto(progetto);
    const nuove = { ...impostazioni, contatore };
    await archivio.salvaImpostazioni(nuove);
    set({ progetti: [...get().progetti, progetto], impostazioni: nuove });
    return progetto;
  },

  async aggiungiFoto(id, { foto, meta, misure = [], calibrazione, vistaAr }) {
    if (!get().progetti.some((p) => p.id === id)) return null;
    const aggiunta: FotoAggiunta = { id: nuovoId(), fotoId: nuovoId(), didascalia: "", misure, calibrazione, ...(vistaAr ? { vistaAr } : {}), meta };
    await archivio.salvaFoto(aggiunta.fotoId, foto);
    const attuale = get().progetti.find((p) => p.id === id);
    if (!attuale) {
      await archivio.eliminaFoto(aggiunta.fotoId);
      return null;
    }
    await get().aggiornaProgetto(id, { altre: [...(attuale.altre ?? []), aggiunta] });
    return aggiunta;
  },

  async togliFoto(id, aggiunta) {
    const attuale = get().progetti.find((p) => p.id === id);
    const tolta = attuale?.altre?.find((a) => a.id === aggiunta);
    if (!attuale || !tolta) return;
    await get().aggiornaProgetto(id, { altre: (attuale.altre ?? []).filter((a) => a.id !== aggiunta) });
    await archivio.eliminaFoto(tolta.fotoId);
  },

  async aggiornaProgetto(id, modifiche) {
    const attuale = get().progetti.find((p) => p.id === id);
    if (!attuale) return;
    const nuovo: Progetto = { ...attuale, ...modifiche, modificato: new Date().toISOString() };
    set({ progetti: get().progetti.map((p) => (p.id === id ? nuovo : p)) });
    await archivio.salvaProgetto(nuovo);
  },

  async aggiornaMiniatura(id) {
    const p = get().progetti.find((x) => x.id === id);
    if (!p) return;
    const foto = await archivio.foto(p.fotoId);
    if (!foto) return;
    const nuova = await miniatura(foto, p.misure, p.calibrazione);
    const attuale = get().progetti.find((x) => x.id === id);
    if (!attuale) return;
    const aggiornato = { ...attuale, miniatura: nuova };
    set({ progetti: get().progetti.map((x) => (x.id === id ? aggiornato : x)) });
    await archivio.salvaProgetto(aggiornato);
  },

  async duplicaProgetto(id) {
    const origine = get().progetti.find((p) => p.id === id);
    if (!origine) return null;
    const foto = await archivio.foto(origine.fotoId);
    if (!foto) return null;
    const { impostazioni } = get();
    const contatore = impostazioni.contatore + 1;
    const adesso = new Date().toISOString();
    const copia: Progetto = {
      ...structuredClone(origine),
      id: nuovoId(),
      codice: codice(contatore),
      titolo: `${origine.titolo} (copia)`,
      fotoId: nuovoId(),
      creato: adesso,
      modificato: adesso,
    };
    // Anche le foto aggiunte si copiano: le due schede non devono dividersi gli stessi file
    const altre: FotoAggiunta[] = [];
    for (const a of copia.altre ?? []) {
      const sua = await archivio.foto(a.fotoId);
      if (!sua) continue;
      const nuova = { ...a, id: nuovoId(), fotoId: nuovoId() };
      await archivio.salvaFoto(nuova.fotoId, sua);
      altre.push(nuova);
    }
    if (copia.altre) copia.altre = altre;
    await archivio.salvaFoto(copia.fotoId, foto);
    await archivio.salvaProgetto(copia);
    const nuove = { ...impostazioni, contatore };
    await archivio.salvaImpostazioni(nuove);
    set({ progetti: [...get().progetti, copia], impostazioni: nuove });
    return copia;
  },

  async eliminaProgetto(id) {
    const p = get().progetti.find((x) => x.id === id);
    if (!p) return;
    set({ progetti: get().progetti.filter((x) => x.id !== id) });
    await archivio.eliminaProgetto(id);
    await archivio.eliminaFoto(p.fotoId);
    for (const a of p.altre ?? []) await archivio.eliminaFoto(a.fotoId);
  },

  async salvaGruppo(g) {
    const esiste = get().gruppi.some((x) => x.id === g.id);
    const gruppi = esiste ? get().gruppi.map((x) => (x.id === g.id ? g : x)) : [...get().gruppi, g];
    set({ gruppi });
    await archivio.salvaGruppo(g);
    await archivio.salvaOrdineGruppi(gruppi.map((x) => x.id));
  },

  async eliminaGruppo(id) {
    const gruppi = get().gruppi.filter((x) => x.id !== id);
    set({ gruppi });
    await archivio.eliminaGruppo(id);
    await archivio.salvaOrdineGruppi(gruppi.map((x) => x.id));
  },

  async salvaImpostazioni(modifiche) {
    const nuove = { ...get().impostazioni, ...modifiche };
    set({ impostazioni: nuove });
    await archivio.salvaImpostazioni(nuove);
  },
}));
