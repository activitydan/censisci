/** Punto sulla foto, in frazioni della larghezza e dell'altezza (da 0 a 1). */
export type Punto = { x: number; y: number };

/** Da dove viene una misura: realtà aumentata, riferimento sulla foto, scritta a mano. */
export type Origine = "ar" | "calibrata" | "manuale";

/** Punto o direzione nello spazio rilevato dal telefono, in metri. */
export type Vettore3 = [number, number, number];

/**
 * I due estremi di una misura presa in realtà aumentata, nello spazio.
 * `na` e `nb` dicono com'è girata la superficie sotto ciascun estremo: senza, il punto non si sa su che piano scorre.
 */
export type EstremiAr = { a: Vettore3; b: Vettore3; na?: Vettore3; nb?: Vettore3 };

/** Come il telefono guardava la scena allo scatto: matrice 4×4 per colonne che porta un punto dello spazio sulla foto. */
export type VistaAr = { vp: number[] };

export type Misura = {
  id: string;
  nome: string;
  cm: number;
  /**
   * Misura solo indicativa: un cartello riconosciuto da lontano, di cui il telefono non conosceva bene la distanza.
   * Si scrive con «≈» davanti. Torna una misura come le altre quando il valore viene scritto a mano.
   */
  circa?: boolean;
  a?: Punto;
  b?: Punto;
  origine: Origine;
  /** Solo per le misure AR: serve a ricalcolare la lunghezza quando un estremo viene spostato sulla foto. */
  ar?: EstremiAr;
};

/** Riferimento di lunghezza nota segnato sulla foto: da qui esce il coefficiente. */
export type Calibrazione = {
  a: Punto;
  b: Punto;
  riferimento: string;
  mm: number;
  /** Coefficiente: millimetri reali per ogni pixel della foto. */
  mmPerPx: number;
};

export type Posizione = {
  lat: number;
  lon: number;
  precisione?: number;
  altitudine?: number | null;
};

export type OrigineFoto = "fotocamera" | "ar" | "galleria";

export type Metadati = {
  scattata: string;
  origineFoto: OrigineFoto;
  larghezza: number;
  altezza: number;
  peso: number;
  dispositivo: string;
  browser: string;
  fotocamera?: string;
  /** Gradi dalla bussola: 0 nord, 90 est. */
  direzione?: number;
  posizione?: Posizione;
  /** La posizione letta dal GPS, tenuta quando l'operatore sposta il punto. */
  posizioneOriginale?: Posizione;
  /** Voci lette dal file quando la foto arriva dalla galleria. */
  exif?: Record<string, string>;
};

/**
 * Una foto in più dello stesso progetto: un altro elemento dello stesso oggetto (l'insegna laterale, il cartello
 * del passo carrabile…), con le sue misure. Nel PDF sta sotto la foto principale, con la sua didascalia.
 */
export type FotoAggiunta = {
  id: string;
  fotoId: string;
  didascalia: string;
  misure: Misura[];
  calibrazione?: Calibrazione;
  vistaAr?: VistaAr;
  meta: Metadati;
};

export type Progetto = {
  id: string;
  codice: string;
  titolo: string;
  luogo: string;
  note: string;
  creato: string;
  modificato: string;
  fotoId: string;
  miniatura: string;
  misure: Misura[];
  calibrazione?: Calibrazione;
  /** Presente se la foto viene dal misuratore AR del telefono. */
  vistaAr?: VistaAr;
  /** Per ogni menu a tendina, le voci scelte. */
  flag: Record<string, string[]>;
  meta: Metadati;
  /** Che cosa mostra la foto principale: nel PDF sta sotto la foto, e dà il nome al suo elemento. */
  didascalia?: string;
  /** Vero se sulle foto, nella scheda e nel PDF, si vedono le linee delle misure con i loro valori. Di norma no. */
  conLinee?: boolean;
  /** Le altre foto dello stesso progetto, nell'ordine in cui sono state aggiunte. */
  altre?: FotoAggiunta[];
};

/** Un menu a tendina creato nella sezione Flag. */
export type GruppoFlag = {
  id: string;
  nome: string;
  opzioni: string[];
  multipla: boolean;
  /**
   * Per le voci che ne hanno uno, l'avviso scritto da chi ha creato il menu («Maggiorazione del 100%»):
   * quando la voce è scelta in un progetto, l'avviso compare nella scheda e nel PDF.
   */
  avvisi?: Record<string, string>;
};

/** Formato dello scatto: quanta parte dell'immagine finisce nella foto. "intero" è tutto quello che si vede. */
export type FormatoScatto = "3:4" | "9:16" | "1:1" | "intero";

export type Impostazioni = {
  ente: string;
  /** Il rilevatore: il suo nome sta nell'intestazione del PDF, sotto l'ente. */
  operatore: string;
  /** La riga piccola sotto il nome dell'ente, nella fascia in alto del PDF. */
  sottoEnte?: string;
  /** Il nome della scheda, in alto a destra nel PDF: per esempio «Scheda oggetto CUP». */
  tipoScheda?: string;
  contatore: number;
  vista: "griglia" | "elenco";
  /** Il formato scelto l'ultima volta: vale per il misuratore e per la fotocamera. */
  formato: FormatoScatto;
};
