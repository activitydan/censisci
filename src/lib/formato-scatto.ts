import type { FormatoScatto } from "./tipi";

/**
 * Formati dello scatto. `rapporto` è il lato lungo diviso il lato corto; zero vuol dire l'immagine intera.
 * Gli stessi nomi e lo stesso conto stanno nel misuratore del telefono (`Formato.java`).
 */
export const FORMATI: { id: FormatoScatto; nome: string; rapporto: number }[] = [
  { id: "3:4", nome: "3:4", rapporto: 4 / 3 },
  { id: "9:16", nome: "9:16", rapporto: 16 / 9 },
  { id: "1:1", nome: "1:1", rapporto: 1 },
  { id: "intero", nome: "Intero", rapporto: 0 },
];

export function formatoValido(x: unknown): FormatoScatto | undefined {
  return FORMATI.find((f) => f.id === x)?.id;
}

/**
 * Riquadro della foto dentro un'immagine larga `l` e alta `a`: al centro, largo quanto il lato corto.
 * Un formato più lungo dell'immagine dà l'immagine intera.
 */
export function riquadro(formato: FormatoScatto, l: number, a: number): { x: number; y: number; l: number; a: number } {
  const rapporto = FORMATI.find((f) => f.id === formato)?.rapporto ?? 0;
  let larga = l;
  let alta = a;
  if (rapporto > 0) {
    if (a >= l) alta = Math.min(a, Math.round(l * rapporto));
    else larga = Math.min(l, Math.round(a * rapporto));
  }
  return { x: Math.floor((l - larga) / 2), y: Math.floor((a - alta) / 2), l: larga, a: alta };
}
