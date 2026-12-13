import L from "leaflet";
import "leaflet/dist/leaflet.css";
import { LocateFixed, Undo2 } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { distanzaMetri, formatoCoordinate, formatoMetri } from "@/lib/formato";
import { leggiPosizione } from "@/lib/posizione";
import type { Posizione } from "@/lib/tipi";
import { cn } from "@/lib/utils";
import { Avviso, Bottone, Finestra, Segmenti } from "./ui";

// La mappa principale è la foto dall'alto con sopra le vie e i loro nomi; quella stradale resta come seconda scelta
const SATELLITE = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}";
const VIE = "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Transportation/MapServer/tile/{z}/{y}/{x}";
const STRADE = "https://tile.openstreetmap.org/{z}/{x}/{y}.png";

/** Oltre il livello 19 le immagini non ci sono: si ingrandiscono quelle, così il punto si mette con più cura. */
const INGRANDIMENTO = { maxNativeZoom: 19, maxZoom: 21 };

function satelliteConVie() {
  return L.layerGroup([L.tileLayer(SATELLITE, { ...INGRANDIMENTO, attribution: "Immagini © Esri" }), L.tileLayer(VIE, INGRANDIMENTO)]);
}

const SEGNAPOSTO = L.divIcon({
  className: "segnaposto",
  iconSize: [32, 42],
  iconAnchor: [16, 40],
  html: `<svg width="32" height="42" viewBox="0 0 32 42" xmlns="http://www.w3.org/2000/svg"><path d="M16 1C7.7 1 1 7.6 1 15.8 1 26.5 16 41 16 41s15-14.5 15-25.2C31 7.6 24.3 1 16 1Z" fill="#1d2e5f" stroke="#fff" stroke-width="2"/><circle cx="16" cy="15.5" r="5" fill="#fff"/></svg>`,
});

/** Riquadro con la mappa ferma sul punto: si tocca per aprire la correzione. */
export function MiniMappa({ posizione, className }: { posizione: Posizione; className?: string }) {
  const ref = useRef<HTMLDivElement>(null);
  const mappa = useRef<L.Map | null>(null);
  const segno = useRef<L.Marker | null>(null);

  useEffect(() => {
    if (!ref.current) return;
    const m = L.map(ref.current, {
      zoomControl: false,
      dragging: false,
      scrollWheelZoom: false,
      doubleClickZoom: false,
      touchZoom: false,
      boxZoom: false,
      keyboard: false,
    });
    m.attributionControl.setPrefix(false);
    satelliteConVie().addTo(m);
    mappa.current = m;
    return () => {
      m.remove();
      mappa.current = null;
      segno.current = null;
    };
  }, []);

  useEffect(() => {
    const m = mappa.current;
    if (!m) return;
    const punto: L.LatLngExpression = [posizione.lat, posizione.lon];
    m.setView(punto, 18, { animate: false });
    if (segno.current) segno.current.setLatLng(punto);
    else segno.current = L.marker(punto, { icon: SEGNAPOSTO, interactive: false, keyboard: false }).addTo(m);
  }, [posizione.lat, posizione.lon]);

  return (
    <div className={cn("pointer-events-none isolate", className)} aria-hidden="true">
      <div ref={ref} className="size-full" />
    </div>
  );
}

type Props = {
  aperta: boolean;
  posizione?: Posizione;
  originale?: Posizione;
  onSalva: (p: Posizione) => void;
  onChiudi: () => void;
};

export function MappaPosizione(props: Props) {
  return props.aperta ? <Correzione {...props} /> : null;
}

function Correzione({ posizione, originale, onSalva, onChiudi }: Props) {
  const ref = useRef<HTMLDivElement>(null);
  const mappa = useRef<L.Map | null>(null);
  const segno = useRef<L.Marker | null>(null);
  const strati = useRef<{ strade: L.Layer; satellite: L.Layer } | null>(null);
  const [punto, setPunto] = useState<Posizione | undefined>(posizione);
  const [base, setBase] = useState<"strade" | "satellite">("satellite");
  const [cerca, setCerca] = useState(false);
  const [avviso, setAvviso] = useState("");

  const metti = (lat: number, lon: number, centra = false) => {
    const m = mappa.current;
    if (!m) return;
    if (segno.current) segno.current.setLatLng([lat, lon]);
    else {
      segno.current = L.marker([lat, lon], { icon: SEGNAPOSTO, draggable: true, autoPan: true, keyboard: true, title: "Punto censito" }).addTo(m);
      segno.current.on("drag", () => {
        const p = segno.current!.getLatLng();
        setPunto({ lat: p.lat, lon: p.lng });
      });
    }
    if (centra) m.setView([lat, lon], Math.max(m.getZoom(), 19));
    setPunto({ lat, lon });
  };

  useEffect(() => {
    if (!ref.current) return;
    const m = L.map(ref.current, { zoomControl: true });
    m.attributionControl.setPrefix(false);
    const strade = L.tileLayer(STRADE, { ...INGRANDIMENTO, attribution: "© OpenStreetMap" });
    const satellite = satelliteConVie();
    satellite.addTo(m);
    strati.current = { strade, satellite };
    mappa.current = m;

    if (originale) {
      if (originale.precisione) {
        // Bordo bianco sotto e azzurro sopra: il cerchio si vede sia sulla foto dall'alto sia sulla mappa stradale
        L.circle([originale.lat, originale.lon], { radius: originale.precisione, color: "#fff", weight: 4, opacity: 0.85, fill: false, interactive: false }).addTo(m);
        L.circle([originale.lat, originale.lon], { radius: originale.precisione, color: "#2b8cce", weight: 2, fillOpacity: 0.12, interactive: false }).addTo(m);
      }
      L.circleMarker([originale.lat, originale.lon], { radius: 5, color: "#2b8cce", weight: 2, fillColor: "#fff", fillOpacity: 1, interactive: false }).addTo(m);
    }
    if (posizione) {
      m.setView([posizione.lat, posizione.lon], 19);
      metti(posizione.lat, posizione.lon);
    } else {
      m.setView([41.9, 12.5], 5);
    }
    m.on("click", (e) => metti(e.latlng.lat, e.latlng.lng));
    // La finestra prende misura dopo il primo disegno: la mappa va riallineata
    const timer = setTimeout(() => m.invalidateSize(), 80);
    return () => {
      clearTimeout(timer);
      m.remove();
      mappa.current = null;
      segno.current = null;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    const m = mappa.current;
    const s = strati.current;
    if (!m || !s) return;
    if (base === "satellite") {
      m.removeLayer(s.strade);
      s.satellite.addTo(m);
    } else {
      m.removeLayer(s.satellite);
      s.strade.addTo(m);
    }
  }, [base]);

  const attuale = async () => {
    setCerca(true);
    setAvviso("");
    const p = await leggiPosizione();
    setCerca(false);
    if (p) metti(p.lat, p.lon, true);
    else setAvviso("Il telefono non ha dato la posizione. Controlla che il GPS sia acceso e che la posizione sia permessa.");
  };

  const spostamento = punto && originale ? distanzaMetri(originale, punto) : 0;

  return (
    <Finestra
      aperta
      pieno
      titolo="Aggiusta la posizione"
      onChiudi={onChiudi}
      azioni={
        <>
          <Bottone variante="tenue" onClick={onChiudi}>
            Annulla
          </Bottone>
          <Bottone
            variante="primario"
            disabled={!punto}
            onClick={() => {
              if (!punto) return;
              // Se il punto torna sul GPS, tornano anche precisione e quota lette dal telefono
              const sulGps = originale && distanzaMetri(originale, punto) < 0.5;
              onSalva(sulGps ? originale : { lat: punto.lat, lon: punto.lon, altitudine: originale?.altitudine ?? null });
            }}
          >
            Salva la posizione
          </Bottone>
        </>
      }
    >
      <div className="flex h-full flex-col">
        <div className="relative min-h-0 flex-1">
          {/* Le classi che cambiano stanno sul contenitore: quelle del riquadro della mappa le gestisce Leaflet */}
          <div className={cn("isolate size-full", base === "strade" && "mappa-grigia")}>
            <div ref={ref} className="size-full" />
          </div>
          <Segmenti
            nome="Base della mappa"
            className="absolute top-3 right-3 z-[500] shadow-mappa"
            valore={base}
            onCambia={setBase}
            voci={[
              { id: "satellite", nome: "Satellite" },
              { id: "strade", nome: "Stradale" },
            ]}
          />
        </div>
        <div className="shrink-0 space-y-3 border-t border-bordo bg-white p-4">
          {avviso && <Avviso tono="errore">{avviso}</Avviso>}
          <div>
            <p className="cifre text-base font-semibold">{punto ? formatoCoordinate(punto) : "Nessun punto"}</p>
            <p className="text-sm text-tenue">
              {!punto
                ? "Tocca la mappa nel punto in cui si trova l'oggetto."
                : originale && spostamento >= 0.5
                  ? `Spostato di ${formatoMetri(spostamento)} dal punto GPS (cerchio azzurro).`
                  : "Trascina il segnaposto o tocca la mappa per spostarlo."}
            </p>
          </div>
          <div className="flex flex-wrap gap-2">
            <Bottone onClick={attuale} disabled={cerca}>
              <LocateFixed /> {cerca ? "Ricerca in corso" : "Posizione attuale"}
            </Bottone>
            {originale && spostamento >= 0.5 && (
              <Bottone onClick={() => metti(originale.lat, originale.lon, true)}>
                <Undo2 /> Torna al punto GPS
              </Bottone>
            )}
          </div>
        </div>
      </div>
    </Finestra>
  );
}
