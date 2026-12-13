import { ArrowLeft, Download, LoaderCircle, Minus, Plus, Share2, SquarePen } from "lucide-react";
import * as pdfjs from "pdfjs-dist/legacy/build/pdf.mjs";
import urlLavoratore from "pdfjs-dist/legacy/build/pdf.worker.min.mjs?url";
import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { Avviso, Bottone, BottoneIcona, classiBottone } from "@/components/ui";
import { archivio } from "@/lib/archivio";
import { nomeFile } from "@/lib/formato";
import { apriPdfNativo, condividiPdfNativo, nativo, salvaPdfNativo } from "@/lib/nativo";
import { generaPdf } from "@/lib/pdf";
import { useArchivio } from "@/lib/store";
import { cn } from "@/lib/utils";

pdfjs.GlobalWorkerOptions.workerSrc = urlLavoratore;

type Stato = { fase: "lavoro" } | { fase: "errore" } | { fase: "pronto"; pdf: Blob; pagine: string[] };

const ZOOM = [1, 1.5, 2, 3];

export default function PaginaVisore() {
  const { id } = useParams();
  const p = useArchivio((s) => s.progetti.find((x) => x.id === id));
  const [stato, setStato] = useState<Stato>({ fase: "lavoro" });
  const [zoom, setZoom] = useState(0);
  const [avviso, setAvviso] = useState("");
  const [salvato, setSalvato] = useState("");
  const versione = p ? `${p.id}:${p.modificato}` : "";

  useEffect(() => {
    if (!versione) return;
    let vivo = true;
    const indirizzi: string[] = [];
    setStato({ fase: "lavoro" });
    (async () => {
      const { progetti, gruppi, impostazioni } = useArchivio.getState();
      const progetto = progetti.find((x) => x.id === id);
      if (!progetto) throw new Error("progetto");
      const foto = await archivio.foto(progetto.fotoId);
      if (!foto) throw new Error("foto");
      // Le foto aggiunte: se una non c'è più nell'archivio, la scheda si fa lo stesso senza di lei
      const altre = await Promise.all((progetto.altre ?? []).map((a) => archivio.foto(a.fotoId).catch(() => undefined)));
      const pdf = await generaPdf(progetto, foto, altre, gruppi, impostazioni);
      const documento = await pdfjs.getDocument({ data: new Uint8Array(await pdf.arrayBuffer()) }).promise;
      for (let n = 1; n <= documento.numPages; n++) {
        const pagina = await documento.getPage(n);
        const vista = pagina.getViewport({ scale: 2 });
        const tela = document.createElement("canvas");
        tela.width = Math.round(vista.width);
        tela.height = Math.round(vista.height);
        await pagina.render({ canvas: tela, canvasContext: tela.getContext("2d")!, viewport: vista }).promise;
        const immagine = await new Promise<Blob | null>((risolvi) => tela.toBlob(risolvi, "image/png"));
        if (!immagine) throw new Error("pagina");
        indirizzi.push(URL.createObjectURL(immagine));
      }
      void documento.destroy();
      if (vivo) setStato({ fase: "pronto", pdf, pagine: [...indirizzi] });
    })().catch(() => vivo && setStato({ fase: "errore" }));
    return () => {
      vivo = false;
      setTimeout(() => indirizzi.forEach((u) => URL.revokeObjectURL(u)), 0);
    };
  }, [versione, id]);

  if (!p)
    return (
      <div className="p-6">
        <p className="text-base text-tenue">Questo progetto non è più nell'archivio del telefono.</p>
        <Link to="/" className={classiBottone("secondario", "mt-4")}>
          Torna ai progetti
        </Link>
      </div>
    );

  const nome = nomeFile(p.codice, p.titolo);
  const pdf = stato.fase === "pronto" ? stato.pdf : null;
  const file = pdf ? new File([pdf], nome, { type: "application/pdf" }) : null;
  const condivisibile = !!file && (nativo || (typeof navigator.canShare === "function" && navigator.canShare({ files: [file] })));

  const scarica = async () => {
    if (!pdf) return;
    if (nativo) {
      // Nell'app il PDF va tra i file scaricati del telefono, nella cartella Censisci
      try {
        const esito = await salvaPdfNativo(pdf, nome);
        setSalvato(esito.uri);
        setAvviso(`Salvato in ${esito.cartella}: ${esito.nome}`);
      } catch (e) {
        setSalvato("");
        setAvviso(e instanceof Error && e.message ? e.message : "Il PDF non è stato salvato.");
      }
      return;
    }
    const url = URL.createObjectURL(pdf);
    const a = document.createElement("a");
    a.href = url;
    a.download = nome;
    document.body.append(a);
    a.click();
    a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 30000);
    setAvviso(`Scaricato: ${nome}`);
  };

  const condividi = async () => {
    if (!file || !pdf) return;
    try {
      if (nativo) await condividiPdfNativo(pdf, nome, p.titolo || p.codice);
      else await navigator.share({ files: [file], title: p.titolo });
    } catch (e) {
      // Nel browser l'errore è quasi sempre la finestra chiusa dall'utente: lì si tace
      if (nativo) setAvviso(e instanceof Error && e.message ? e.message : "Il PDF non è stato condiviso.");
    }
  };

  return (
    <div className="px-sicuro fixed inset-0 flex flex-col bg-fondo-3">
      <header className="pt-sicuro shrink-0 border-b border-bordo bg-white">
        <div className="flex h-16 items-center gap-1 px-4 lg:px-6">
          <Link to="/" aria-label="Torna ai progetti" className="-ml-2 inline-flex size-11 shrink-0 pointer-coarse:size-12 items-center justify-center rounded-md text-testo-2 transition-colors duration-150 hover:bg-fondo-3 hover:text-testo">
            <ArrowLeft className="size-5" />
          </Link>
          <div className="min-w-0 flex-1">
            <h1 className="truncate text-lg font-semibold">{p.titolo || p.codice}</h1>
            <p className="cifre truncate text-xs text-tenue">
              {nome}
              {stato.fase === "pronto" ? ` · ${stato.pagine.length} ${stato.pagine.length === 1 ? "pagina" : "pagine"}` : ""}
            </p>
          </div>
          <Link to={`/progetto/${p.id}`} aria-label="Modifica i dati" title="Modifica i dati" className="inline-flex size-9 shrink-0 items-center justify-center rounded-md text-testo-2 transition-colors duration-150 hover:bg-fondo-3 hover:text-testo pointer-coarse:size-12">
            <SquarePen className="size-[18px]" />
          </Link>
          {condivisibile && (
            <BottoneIcona nome="Condividi il PDF" onClick={() => void condividi()}>
              <Share2 />
            </BottoneIcona>
          )}
          <Bottone variante="primario" className="ml-1" disabled={!pdf} onClick={() => void scarica()}>
            <Download /> Scarica
          </Bottone>
        </div>
      </header>

      <main className="relative min-h-0 flex-1 overflow-auto">
        {stato.fase === "lavoro" && (
          <div role="status" aria-label="Composizione del PDF" className="flex h-full items-center justify-center text-tenue">
            <LoaderCircle className="size-8 animate-spin" />
          </div>
        )}
        {stato.fase === "errore" && (
          <div className="mx-auto max-w-sm p-6">
            <Avviso tono="errore">Il PDF non è stato composto. Controlla che la foto del progetto sia ancora nell'archivio.</Avviso>
          </div>
        )}
        {stato.fase === "pronto" && (
          <div className={cn("grid gap-4 px-4 pt-4 pb-[calc(6rem+var(--sicuro-basso))] lg:px-6 lg:pt-6", zoom === 0 && "mx-auto max-w-[52rem]")} style={zoom === 0 ? undefined : { width: `${ZOOM[zoom] * 100}%` }}>
            {stato.pagine.map((url, i) => (
              <img key={url} src={url} alt={`Pagina ${i + 1} di ${stato.pagine.length}`} className="w-full animate-compare border border-bordo bg-white" />
            ))}
          </div>
        )}
      </main>

      {stato.fase === "pronto" && (
        <div className="pb-sicuro px-sicuro pointer-events-none fixed inset-x-0 bottom-0">
          <div className="flex flex-col items-center gap-2 p-4">
          {avviso && (
            <p role="status" className="pointer-events-auto flex max-w-full items-center gap-3 rounded-md bg-white px-3 py-2 text-sm text-testo shadow-sospeso">
              <span className="min-w-0 break-words">{avviso}</span>
              {salvato && (
                <button type="button" onClick={() => void apriPdfNativo(salvato).catch(() => setAvviso("Sul telefono non c'è un'app per aprire i PDF."))} className="-my-2 -mr-2 inline-flex min-h-12 shrink-0 items-center rounded-sm px-2 font-semibold text-azione underline underline-offset-2">
                  Apri
                </button>
              )}
            </p>
          )}
          <div role="group" aria-label="Ingrandimento" className="pointer-events-auto inline-flex items-center rounded-md border border-bordo-forte bg-white shadow-mappa">
            <BottoneIcona nome="Riduci" disabled={zoom === 0} onClick={() => setZoom((z) => Math.max(0, z - 1))} className="rounded-r-none">
              <Minus />
            </BottoneIcona>
            <span className="cifre w-14 border-x border-bordo-forte text-center text-sm font-medium text-testo-2">{Math.round(ZOOM[zoom] * 100)}%</span>
            <BottoneIcona nome="Ingrandisci" disabled={zoom === ZOOM.length - 1} onClick={() => setZoom((z) => Math.min(ZOOM.length - 1, z + 1))} className="rounded-l-none">
              <Plus />
            </BottoneIcona>
          </div>
          </div>
        </div>
      )}
    </div>
  );
}
