import { lazy, Suspense, useEffect } from "react";
import { Navigate, Route, Routes } from "react-router-dom";
import { useArchivio } from "@/lib/store";
import { Guscio } from "./guscio";
import { PaginaFlag } from "./pagina-flag";
import { PaginaImpostazioni } from "./pagina-impostazioni";
import { PaginaProgetti } from "./pagina-progetti";
import { PaginaScatta } from "./pagina-scatta";
import { PaginaScheda } from "./pagina-scheda";

// Il visore porta con sé il lettore di PDF: si carica solo quando serve
const PaginaVisore = lazy(() => import("./pagina-visore"));

export function Attesa({ testo }: { testo: string }) {
  return (
    <div role="status" className="flex min-h-dvh items-center justify-center p-6 text-sm text-tenue">
      {testo}
    </div>
  );
}

export default function App() {
  const pronto = useArchivio((s) => s.pronto);
  const errore = useArchivio((s) => s.errore);
  const carica = useArchivio((s) => s.carica);

  useEffect(() => {
    void carica();
  }, [carica]);

  if (!pronto) return <Attesa testo="Apertura dell'archivio" />;
  if (errore)
    return (
      <div role="alert" className="mx-auto flex min-h-dvh max-w-sm items-center p-6 text-base text-testo">
        {errore}
      </div>
    );

  return (
    <Routes>
      <Route element={<Guscio />}>
        <Route index element={<PaginaProgetti />} />
        <Route path="flag" element={<PaginaFlag />} />
        <Route path="impostazioni" element={<PaginaImpostazioni />} />
        <Route path="progetto/:id" element={<PaginaScheda />} />
      </Route>
      <Route path="scatta" element={<PaginaScatta />} />
      <Route
        path="progetto/:id/pdf"
        element={
          <Suspense fallback={<Attesa testo="Apertura del visore" />}>
            <PaginaVisore />
          </Suspense>
        }
      />
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  );
}
