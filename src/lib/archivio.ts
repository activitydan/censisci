import type { GruppoFlag, Impostazioni, Progetto } from "./tipi";

/**
 * Archivio sul telefono (IndexedDB): progetti, menu dei flag, foto e impostazioni.
 * Nessun dato lascia il dispositivo.
 */
const NOME = "rilievo";
const VERSIONE = 1;

let aperto: Promise<IDBDatabase> | null = null;

function apri(): Promise<IDBDatabase> {
  aperto ??= new Promise((risolvi, rifiuta) => {
    const richiesta = indexedDB.open(NOME, VERSIONE);
    richiesta.onupgradeneeded = () => {
      const db = richiesta.result;
      if (!db.objectStoreNames.contains("progetti")) db.createObjectStore("progetti", { keyPath: "id" });
      if (!db.objectStoreNames.contains("flag")) db.createObjectStore("flag", { keyPath: "id" });
      if (!db.objectStoreNames.contains("foto")) db.createObjectStore("foto");
      if (!db.objectStoreNames.contains("varie")) db.createObjectStore("varie");
    };
    richiesta.onsuccess = () => risolvi(richiesta.result);
    richiesta.onerror = () => rifiuta(richiesta.error);
  });
  return aperto;
}

type Deposito = "progetti" | "flag" | "foto" | "varie";

async function esegui<T>(deposito: Deposito, modo: IDBTransactionMode, azione: (s: IDBObjectStore) => IDBRequest<T>): Promise<T> {
  const db = await apri();
  return new Promise((risolvi, rifiuta) => {
    const transazione = db.transaction(deposito, modo);
    const richiesta = azione(transazione.objectStore(deposito));
    transazione.oncomplete = () => risolvi(richiesta.result);
    transazione.onerror = () => rifiuta(transazione.error);
    transazione.onabort = () => rifiuta(transazione.error);
  });
}

export const archivio = {
  progetti: () => esegui<Progetto[]>("progetti", "readonly", (s) => s.getAll()),
  salvaProgetto: (p: Progetto) => esegui("progetti", "readwrite", (s) => s.put(p)),
  eliminaProgetto: (id: string) => esegui("progetti", "readwrite", (s) => s.delete(id)),

  gruppi: () => esegui<GruppoFlag[]>("flag", "readonly", (s) => s.getAll()),
  salvaGruppo: (g: GruppoFlag) => esegui("flag", "readwrite", (s) => s.put(g)),
  eliminaGruppo: (id: string) => esegui("flag", "readwrite", (s) => s.delete(id)),

  foto: (id: string) => esegui<Blob | undefined>("foto", "readonly", (s) => s.get(id)),
  salvaFoto: (id: string, blob: Blob) => esegui("foto", "readwrite", (s) => s.put(blob, id)),
  eliminaFoto: (id: string) => esegui("foto", "readwrite", (s) => s.delete(id)),

  impostazioni: () => esegui<Impostazioni | undefined>("varie", "readonly", (s) => s.get("impostazioni")),
  salvaImpostazioni: (i: Impostazioni) => esegui("varie", "readwrite", (s) => s.put(i, "impostazioni")),
  ordineGruppi: () => esegui<string[] | undefined>("varie", "readonly", (s) => s.get("ordine-flag")),
  salvaOrdineGruppi: (ids: string[]) => esegui("varie", "readwrite", (s) => s.put(ids, "ordine-flag")),
};
