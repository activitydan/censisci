import { useEffect, useState } from "react";
import { archivio } from "@/lib/archivio";
import { formatoRiferimento, posizioniQuote, scriviMisura } from "@/lib/formato";
import type { Calibrazione, Misura, Punto } from "@/lib/tipi";
import { cn } from "@/lib/utils";

/** Legge la foto dall'archivio e ne dà l'indirizzo temporaneo per mostrarla. */
export function useFoto(fotoId: string | undefined) {
  const [stato, setStato] = useState<{ url: string | null; blob: Blob | null; mancante: boolean }>({ url: null, blob: null, mancante: false });

  useEffect(() => {
    if (!fotoId) return;
    let vivo = true;
    let url: string | null = null;
    archivio
      .foto(fotoId)
      .then((blob) => {
        if (!vivo) return;
        if (!blob) return setStato({ url: null, blob: null, mancante: true });
        url = URL.createObjectURL(blob);
        setStato({ url, blob, mancante: false });
      })
      .catch(() => vivo && setStato({ url: null, blob: null, mancante: true }));
    return () => {
      vivo = false;
      if (url) URL.revokeObjectURL(url);
    };
  }, [fotoId]);

  return stato;
}

/** La foto con le quote sopra: linee e valori restano della stessa misura a qualsiasi dimensione. */
export function FotoMisure({
  url,
  larghezza,
  altezza,
  misure,
  calibrazione,
  className,
}: {
  url: string | null;
  larghezza: number;
  altezza: number;
  misure: Misura[];
  calibrazione?: Calibrazione;
  className?: string;
}) {
  const segnate = misure.filter((m) => m.a && m.b);
  const lungo = posizioniQuote(segnate.map((m) => ({ a: m.a!, b: m.b! })), larghezza / altezza);
  return (
    <div className={cn("relative overflow-hidden bg-fondo-3", className)} style={{ aspectRatio: `${larghezza} / ${altezza}` }}>
      {url && <img src={url} alt="Foto del censimento" className="absolute inset-0 size-full" />}
      <svg viewBox="0 0 100 100" preserveAspectRatio="none" className="absolute inset-0 size-full" aria-hidden="true">
        {calibrazione && (
          <>
            <line x1={calibrazione.a.x * 100} y1={calibrazione.a.y * 100} x2={calibrazione.b.x * 100} y2={calibrazione.b.y * 100} stroke="rgb(11 18 38 / 0.6)" strokeWidth="5" strokeLinecap="round" vectorEffect="non-scaling-stroke" />
            <line x1={calibrazione.a.x * 100} y1={calibrazione.a.y * 100} x2={calibrazione.b.x * 100} y2={calibrazione.b.y * 100} className="stroke-quota" strokeWidth="2.5" strokeDasharray="7 6" strokeLinecap="round" vectorEffect="non-scaling-stroke" />
          </>
        )}
        {segnate.map((m) => (
          <g key={m.id}>
            <line x1={m.a!.x * 100} y1={m.a!.y * 100} x2={m.b!.x * 100} y2={m.b!.y * 100} stroke="rgb(11 18 38 / 0.6)" strokeWidth="5" strokeLinecap="round" vectorEffect="non-scaling-stroke" />
            <line x1={m.a!.x * 100} y1={m.a!.y * 100} x2={m.b!.x * 100} y2={m.b!.y * 100} stroke="#fff" strokeWidth="2.5" strokeLinecap="round" vectorEffect="non-scaling-stroke" />
          </g>
        ))}
      </svg>
      {segnate.flatMap((m) => [m.a!, m.b!]).map((p, i) => (
        <span key={i} className="absolute size-2.5 -translate-x-1/2 -translate-y-1/2 rounded-full border-2 border-quota bg-white" style={{ left: `${p.x * 100}%`, top: `${p.y * 100}%` }} />
      ))}
      {calibrazione && <Quota a={calibrazione.a} b={calibrazione.b} rapporto={larghezza / altezza} testo={`Rif. ${formatoRiferimento(calibrazione.mm)}`} />}
      {segnate.map((m, i) => (
        <Quota key={m.id} a={m.a!} b={m.b!} rapporto={larghezza / altezza} lungo={lungo[i]} testo={scriviMisura(m)} />
      ))}
    </div>
  );
}

/** Etichetta di una quota: sopra la linea se è orizzontale, di fianco se è verticale, così due quote che si incrociano non si coprono. */
export function Quota({ a, b, rapporto, testo, lungo = 0.5, className }: { a: Punto; b: Punto; rapporto: number; testo: string; lungo?: number; className?: string }) {
  const x = a.x + (b.x - a.x) * lungo;
  const y = a.y + (b.y - a.y) * lungo;
  const verticale = Math.abs(b.y - a.y) > Math.abs(b.x - a.x) * rapporto;
  const sposta = verticale
    ? x > 0.78
      ? "translate(calc(-100% - 10px), -50%)"
      : "translate(10px, -50%)"
    : y < 0.12
      ? "translate(-50%, 10px)"
      : "translate(-50%, calc(-100% - 10px))";
  return (
    <span
      className={cn("cifre pointer-events-none absolute rounded-sm bg-white px-1.5 py-0.5 text-xs font-semibold whitespace-nowrap text-testo shadow-mappa", className)}
      style={{ left: `${x * 100}%`, top: `${y * 100}%`, transform: sposta }}
    >
      {testo}
    </span>
  );
}
