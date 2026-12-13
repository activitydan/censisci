package it.rilievo.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.location.LocationRequest;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/**
 * La posizione letta direttamente dal telefono, senza passare dalla pagina.
 * Si accende quando l'app viene in primo piano e resta accesa finché ci resta, misuratore compreso:
 * così allo scatto i satelliti sono già agganciati. Ascolta satelliti e reti insieme
 * e dà il punto più preciso degli ultimi secondi: non il primo che arriva, né uno vecchio.
 */
final class Localizzatore {

    static final class Punto {
        final double lat;
        final double lon;
        /** Raggio d'errore dichiarato dal telefono, in metri. */
        final float precisione;
        /** Quota in metri, nulla se il telefono non la dà. */
        final Double altitudine;
        /** Quando è stato letto, in millisecondi dall'accensione del telefono. */
        final long quando;
        /** Vero se viene dalle sole reti (Wi-Fi, celle): dichiara spesso una precisione migliore di quella che ha. */
        final boolean daRete;

        Punto(double lat, double lon, float precisione, Double altitudine, long quando) {
            this(lat, lon, precisione, altitudine, quando, false);
        }

        Punto(double lat, double lon, float precisione, Double altitudine, long quando, boolean daRete) {
            this.lat = lat;
            this.lon = lon;
            this.precisione = precisione;
            this.altitudine = altitudine;
            this.quando = quando;
            this.daRete = daRete;
        }
    }

    /** Si sceglie tra i punti letti in questo intervallo: abbastanza corto da non pescare dove si era prima. */
    private static final long FINESTRA = 5_000;
    /** Oltre questa età un punto non vale più: meglio nessuna posizione che una sbagliata. */
    private static final long SCADENZA = 20_000;
    /** Un punto dei satelliti fino a questo errore batte qualunque punto delle reti. */
    private static final float BUONO = 25f;
    /**
     * Quando nessuno la chiede più, la posizione resta accesa ancora un momento: tra una schermata e l'altra
     * passa un attimo, e spegnere farebbe ripartire i satelliti da capo.
     */
    private static final long ATTESA_SPEGNIMENTO = 5_000;

    private static final Handler principale = new Handler(Looper.getMainLooper());
    private static final Runnable spegni = new Runnable() {
        @Override
        public void run() {
            spegniDavvero();
        }
    };

    /** Chi tiene accesa la posizione per tutta l'app, dal primo piano allo sfondo. */
    static final String APP = "app";

    private static final ArrayDeque<Punto> recenti = new ArrayDeque<>();
    private static final Set<String> chi = new HashSet<>();
    private static LocationManager servizio;

    private static final LocationListener ascolto = new LocationListener() {
        @Override
        public void onLocationChanged(Location letta) {
            ricevi(letta);
        }

        @Override
        public void onProviderEnabled(String fonte) {}

        @Override
        public void onProviderDisabled(String fonte) {}

        @Override
        public void onStatusChanged(String fonte, int stato, Bundle altro) {}
    };

    private Localizzatore() {}

    static boolean permesso(Context c) {
        return (
            preciso(c) || c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        );
    }

    /** Falso se al telefono è stata concessa solo la posizione approssimata: i satelliti restano spenti. */
    static boolean preciso(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    /** Accende l'ascolto per chi lo chiede; resta acceso finché almeno uno lo tiene. Falso se non si può. */
    static synchronized boolean avvia(Context contesto, String nome) {
        Context c = contesto.getApplicationContext();
        if (!permesso(c)) return false;
        principale.removeCallbacks(spegni);
        if (servizio != null) {
            chi.add(nome);
            return true;
        }
        LocationManager m = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);
        if (m == null) return false;
        boolean acceso = false;
        if (preciso(c)) acceso |= ascolta(c, m, LocationManager.GPS_PROVIDER);
        acceso |= ascolta(c, m, LocationManager.NETWORK_PROVIDER);
        // Da Android 12 c'è anche la posizione già fusa dal telefono: tra i palazzi regge meglio dei soli satelliti
        if (Build.VERSION.SDK_INT >= 31) acceso |= ascolta(c, m, LocationManager.FUSED_PROVIDER);
        if (!acceso) return false;
        servizio = m;
        chi.add(nome);
        return true;
    }

    @SuppressLint("MissingPermission")
    private static boolean ascolta(Context c, LocationManager m, String fonte) {
        try {
            if (!m.getAllProviders().contains(fonte)) return false;
            if (Build.VERSION.SDK_INT >= 31) {
                LocationRequest come = new LocationRequest.Builder(1000)
                    .setQuality(LocationRequest.QUALITY_HIGH_ACCURACY)
                    .setMinUpdateIntervalMillis(500)
                    .build();
                m.requestLocationUpdates(fonte, come, c.getMainExecutor(), ascolto);
            } else {
                m.requestLocationUpdates(fonte, 1000L, 0f, ascolto, Looper.getMainLooper());
            }
            return true;
        } catch (SecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    static synchronized void ferma(String nome) {
        chi.remove(nome);
        if (!chi.isEmpty() || servizio == null) return;
        principale.removeCallbacks(spegni);
        principale.postDelayed(spegni, ATTESA_SPEGNIMENTO);
    }

    private static synchronized void spegniDavvero() {
        if (!chi.isEmpty() || servizio == null) return;
        try {
            servizio.removeUpdates(ascolto);
        } catch (Exception e) {
            /* già spento */
        }
        servizio = null;
        recenti.clear();
    }

    private static synchronized void ricevi(Location letta) {
        if (letta == null || !letta.hasAccuracy() || !(letta.getAccuracy() > 0f)) return;
        double lat = letta.getLatitude();
        double lon = letta.getLongitude();
        if (Double.isNaN(lat) || Double.isNaN(lon) || Math.abs(lat) > 90 || Math.abs(lon) > 180) return;
        Double quota = null;
        // Dove il telefono la sa, la quota è quella sul livello del mare; altrimenti quella dei satelliti
        if (Build.VERSION.SDK_INT >= 34 && letta.hasMslAltitude()) quota = letta.getMslAltitudeMeters();
        else if (letta.hasAltitude()) quota = letta.getAltitude();
        boolean daRete = LocationManager.NETWORK_PROVIDER.equals(letta.getProvider());
        // La velocità la danno bene solo i satelliti
        if (!daRete && letta.hasSpeed()) {
            // Con un punto impreciso, come al chiuso, anche la velocità è inventata: vale zero
            boolean credibile = letta.getAccuracy() <= 20f && !(letta.hasSpeedAccuracy() && letta.getSpeedAccuracyMetersPerSecond() > 1.5f);
            velocita = credibile ? letta.getSpeed() : 0f;
            quandoVelocita = letta.getElapsedRealtimeNanos() / 1_000_000L;
        }
        recenti.addLast(new Punto(lat, lon, letta.getAccuracy(), quota, letta.getElapsedRealtimeNanos() / 1_000_000L, daRete));
        long adesso = SystemClock.elapsedRealtime();
        while (!recenti.isEmpty() && (adesso - recenti.peekFirst().quando > 30_000 || recenti.size() > 120)) recenti.removeFirst();
    }

    private static volatile float velocita;
    private static volatile long quandoVelocita;

    /** Quanto in fretta si sta spostando il telefono, in metri al secondo. Zero se non lo si sa da qualche secondo. */
    static float velocita() {
        return SystemClock.elapsedRealtime() - quandoVelocita <= 4_000 ? velocita : 0f;
    }

    /** Il punto migliore degli ultimi secondi; se i satelliti tacciono da poco, l'ultimo letto; altrimenti nullo. */
    static synchronized Punto migliore() {
        return scegli(recenti, SystemClock.elapsedRealtime());
    }

    /** Separata dall'orologio del telefono per poterla provare. */
    static Punto scegli(Iterable<Punto> letti, long adesso) {
        Punto scelto = null;
        Punto ultimo = null;
        for (Punto p : letti) {
            long eta = adesso - p.quando;
            if (eta > SCADENZA) continue;
            if (ultimo == null || p.quando > ultimo.quando) ultimo = p;
            if (eta <= FINESTRA && meglio(p, scelto)) scelto = p;
        }
        return scelto != null ? scelto : ultimo;
    }

    /**
     * Un punto buono dei satelliti (o già fuso dal telefono) batte sempre uno delle sole reti,
     * anche se questo dichiara meno metri d'errore; negli altri casi vince chi dichiara l'errore più piccolo.
     */
    private static boolean meglio(Punto p, Punto scelto) {
        if (scelto == null) return true;
        boolean buono = !p.daRete && p.precisione <= BUONO;
        boolean buonoScelto = !scelto.daRete && scelto.precisione <= BUONO;
        if (buono != buonoScelto) return buono;
        return p.precisione < scelto.precisione;
    }
}
