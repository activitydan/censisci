package it.rilievo.app;

import android.Manifest;
import android.app.Activity;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.util.Base64;
import androidx.activity.result.ActivityResult;
import androidx.core.content.FileProvider;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import com.google.ar.core.ArCoreApk;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * Quello che l'app chiede al telefono e che una pagina web non può fare da sola:
 * il misuratore in realtà aumentata, il salvataggio del PDF tra i file scaricati e la condivisione.
 */
@CapacitorPlugin(
    name = "Rilievo",
    permissions = {
        @Permission(alias = "fotocamera", strings = { Manifest.permission.CAMERA }),
        @Permission(alias = "posizione", strings = { Manifest.permission.ACCESS_FINE_LOCATION }),
        @Permission(alias = "posizioneApprossimata", strings = { Manifest.permission.ACCESS_COARSE_LOCATION }),
        @Permission(alias = "archivio", strings = { Manifest.permission.WRITE_EXTERNAL_STORAGE })
    }
)
public class RilievoPlugin extends Plugin {

    private static final String PDF = "application/pdf";
    private final Handler principale = new Handler(Looper.getMainLooper());

    @PluginMethod
    public void dispositivo(PluginCall chiamata) {
        JSObject esito = new JSObject();
        esito.put("marca", Build.MANUFACTURER);
        esito.put("modello", Build.MODEL);
        esito.put("android", Build.VERSION.RELEASE);
        String versione = "";
        try {
            versione = getContext().getPackageManager().getPackageInfo(getContext().getPackageName(), 0).versionName;
        } catch (Exception e) {
            /* resta vuota */
        }
        esito.put("versione", versione);
        chiamata.resolve(esito);
    }

    // ---- Permessi ----

    /**
     * Fotocamera e posizione si chiedono qui, insieme e una volta sola, prima di aprire la fotocamera:
     * se le chiedesse la pagina, le due domande partirebbero nello stesso momento e una resterebbe senza risposta.
     */
    @PluginMethod
    public void chiediPermessi(PluginCall chiamata) {
        boolean fotocamera = getPermissionState("fotocamera") == PermissionState.GRANTED;
        boolean posizione = getPermissionState("posizioneApprossimata") == PermissionState.GRANTED;
        if (fotocamera && posizione) {
            dopoPermessi(chiamata);
            return;
        }
        requestPermissionForAliases(new String[] { "fotocamera", "posizione", "posizioneApprossimata" }, chiamata, "dopoPermessi");
    }

    @PermissionCallback
    private void dopoPermessi(PluginCall chiamata) {
        JSObject esito = new JSObject();
        esito.put("fotocamera", getPermissionState("fotocamera") == PermissionState.GRANTED);
        // Basta la posizione approssimata perché il telefono dia un punto
        esito.put("posizione", getPermissionState("posizioneApprossimata") == PermissionState.GRANTED);
        // Ma con la sola approssimata i satelliti restano spenti e il punto può cadere a chilometri
        esito.put("precisa", getPermissionState("posizione") == PermissionState.GRANTED);
        // Appena c'è il permesso la posizione resta accesa finché l'app è davanti (la spegne MainActivity.onStop)
        Localizzatore.avvia(getContext(), Localizzatore.APP);
        chiamata.resolve(esito);
    }

    // ---- Posizione ----

    /** Accende la lettura della posizione per la pagina della fotocamera: continua anche mentre è aperto il misuratore. */
    @PluginMethod
    public void avviaPosizione(PluginCall chiamata) {
        JSObject esito = new JSObject();
        esito.put("attivo", Localizzatore.avvia(getContext(), "pagina"));
        chiamata.resolve(esito);
    }

    @PluginMethod
    public void fermaPosizione(PluginCall chiamata) {
        Localizzatore.ferma("pagina");
        chiamata.resolve();
    }

    /** Il punto più preciso degli ultimi secondi, se c'è. */
    @PluginMethod
    public void posizione(PluginCall chiamata) {
        chiamata.resolve(conPunto(new JSObject(), Localizzatore.migliore()));
    }

    /** Una lettura fatta apposta: aspetta che il punto diventi preciso, al massimo per il tempo dato. */
    @PluginMethod
    public void leggiPosizione(PluginCall chiamata) {
        if (!Localizzatore.permesso(getContext())) {
            requestPermissionForAliases(new String[] { "posizione", "posizioneApprossimata" }, chiamata, "dopoPermessoPosizione");
            return;
        }
        cercaPosizione(chiamata);
    }

    @PermissionCallback
    private void dopoPermessoPosizione(PluginCall chiamata) {
        if (Localizzatore.permesso(getContext())) {
            cercaPosizione(chiamata);
            return;
        }
        JSObject esito = new JSObject();
        esito.put("negata", true);
        chiamata.resolve(esito);
    }

    private void cercaPosizione(final PluginCall chiamata) {
        final long attesa = Math.max(1000, Math.min(30000, chiamata.getInt("attesa", 12000)));
        final String nome = "lettura-" + chiamata.getCallbackId();
        if (!Localizzatore.avvia(getContext(), nome)) {
            chiamata.resolve(new JSObject());
            return;
        }
        final long inizio = SystemClock.elapsedRealtime();
        principale.postDelayed(
            new Runnable() {
                @Override
                public void run() {
                    Localizzatore.Punto p = Localizzatore.migliore();
                    long passato = SystemClock.elapsedRealtime() - inizio;
                    // Ci si ferma appena il punto è buono; se dopo un po' è solo discreto, ci si accontenta
                    boolean basta = p != null && (p.precisione <= 6f || (passato >= 5000 && p.precisione <= 12f));
                    if (basta || passato >= attesa) {
                        Localizzatore.ferma(nome);
                        chiamata.resolve(conPunto(new JSObject(), p));
                    } else {
                        principale.postDelayed(this, 500);
                    }
                }
            },
            500
        );
    }

    private static JSObject conPunto(JSObject esito, Localizzatore.Punto p) {
        if (p == null) return esito;
        JSObject punto = new JSObject();
        punto.put("lat", p.lat);
        punto.put("lon", p.lon);
        punto.put("precisione", (double) p.precisione);
        if (p.altitudine != null) punto.put("altitudine", p.altitudine.doubleValue());
        esito.put("punto", punto);
        return esito;
    }

    @Override
    protected void handleOnDestroy() {
        Localizzatore.ferma("pagina");
        super.handleOnDestroy();
    }

    // ---- Misuratore AR ----

    @PluginMethod
    public void arDisponibile(PluginCall chiamata) {
        verificaAr(chiamata, 0);
    }

    /** La prima risposta può essere "sto controllando": si richiede finché non è definitiva. */
    private void verificaAr(final PluginCall chiamata, final int giro) {
        ArCoreApk.Availability stato;
        try {
            stato = ArCoreApk.getInstance().checkAvailability(getContext());
        } catch (Throwable e) {
            JSObject esito = new JSObject();
            esito.put("disponibile", false);
            chiamata.resolve(esito);
            return;
        }
        if (stato.isTransient() && giro < 25) {
            principale.postDelayed(() -> verificaAr(chiamata, giro + 1), 200);
            return;
        }
        JSObject esito = new JSObject();
        esito.put("disponibile", stato.isSupported());
        esito.put("stato", stato.name());
        chiamata.resolve(esito);
    }

    @PluginMethod
    public void misuraAr(PluginCall chiamata) {
        if (getPermissionState("fotocamera") != PermissionState.GRANTED) {
            requestPermissionForAlias("fotocamera", chiamata, "dopoPermessoFotocamera");
            return;
        }
        apriMisuratore(chiamata);
    }

    @PermissionCallback
    private void dopoPermessoFotocamera(PluginCall chiamata) {
        if (getPermissionState("fotocamera") == PermissionState.GRANTED) apriMisuratore(chiamata);
        else chiamata.reject("L'app non ha il permesso di usare la fotocamera.");
    }

    private void apriMisuratore(PluginCall chiamata) {
        // Il formato della foto scelto l'ultima volta: il misuratore parte da quello
        Intent misuratore = new Intent(getContext(), MisuraArActivity.class);
        misuratore.putExtra(MisuraArActivity.FORMATO, chiamata.getString("formato"));
        startActivityForResult(chiamata, misuratore, "esitoMisura");
    }

    @ActivityCallback
    private void esitoMisura(PluginCall chiamata, ActivityResult risultato) {
        if (chiamata == null) return;
        Intent dati = risultato.getData();
        if (risultato.getResultCode() != Activity.RESULT_OK || dati == null) {
            String errore = dati == null ? null : dati.getStringExtra(MisuraArActivity.ERRORE);
            if (errore != null) {
                chiamata.reject(errore);
                return;
            }
            JSObject esito = new JSObject();
            esito.put("annullato", true);
            // Il formato può essere cambiato anche da chi poi esce senza scattare
            if (dati != null && dati.getStringExtra(MisuraArActivity.FORMATO) != null) esito.put("formato", dati.getStringExtra(MisuraArActivity.FORMATO));
            chiamata.resolve(esito);
            return;
        }
        try {
            File file = new File(dati.getStringExtra(MisuraArActivity.FOTO));
            byte[] foto = leggi(file);
            file.delete();
            JSObject esito = new JSObject();
            esito.put("annullato", false);
            esito.put("foto", Base64.encodeToString(foto, Base64.NO_WRAP));
            esito.put("larghezza", dati.getIntExtra(MisuraArActivity.LARGHEZZA, 0));
            esito.put("altezza", dati.getIntExtra(MisuraArActivity.ALTEZZA, 0));
            if (dati.getStringExtra(MisuraArActivity.FORMATO) != null) esito.put("formato", dati.getStringExtra(MisuraArActivity.FORMATO));
            esito.put("misure", new JSArray(dati.getStringExtra(MisuraArActivity.MISURE)));
            // Come il telefono guardava la scena: serve a ritoccare le misure sulla foto. Manca se allo scatto non lo sapeva.
            String vista = dati.getStringExtra(MisuraArActivity.VISTA);
            if (vista != null) esito.put("vista", new JSArray(vista));
            // La posizione letta dal telefono al momento dello scatto: latitudine, longitudine, precisione, quota
            double[] dove = dati.getDoubleArrayExtra(MisuraArActivity.POSIZIONE);
            if (dove != null && dove.length == 4) {
                Double quota = Double.isNaN(dove[3]) ? null : dove[3];
                conPunto(esito, new Localizzatore.Punto(dove[0], dove[1], (float) dove[2], quota, 0L));
            }
            // Verso dove guardava la fotocamera allo scatto, in gradi da nord
            float direzione = dati.getFloatExtra(MisuraArActivity.DIREZIONE, Float.NaN);
            if (!Float.isNaN(direzione)) esito.put("direzione", Math.round(direzione) % 360);
            chiamata.resolve(esito);
        } catch (Exception e) {
            chiamata.reject("La foto non è stata salvata.", e);
        }
    }

    private static byte[] leggi(File file) throws Exception {
        try (InputStream ingresso = new FileInputStream(file); ByteArrayOutputStream uscita = new ByteArrayOutputStream()) {
            byte[] pezzo = new byte[64 * 1024];
            int letti;
            while ((letti = ingresso.read(pezzo)) > 0) uscita.write(pezzo, 0, letti);
            return uscita.toByteArray();
        }
    }

    // ---- PDF ----

    @PluginMethod
    public void salvaPdf(PluginCall chiamata) {
        // Fino ad Android 9 per scrivere tra i file scaricati serve il permesso; da Android 10 no
        if (Build.VERSION.SDK_INT < 29 && getPermissionState("archivio") != PermissionState.GRANTED) {
            requestPermissionForAlias("archivio", chiamata, "dopoPermessoArchivio");
            return;
        }
        scriviPdf(chiamata);
    }

    @PermissionCallback
    private void dopoPermessoArchivio(PluginCall chiamata) {
        if (getPermissionState("archivio") == PermissionState.GRANTED) scriviPdf(chiamata);
        else chiamata.reject("L'app non ha il permesso di salvare file sul telefono.");
    }

    private void scriviPdf(PluginCall chiamata) {
        String nome = chiamata.getString("nome", "censimento.pdf");
        String dati = chiamata.getString("dati");
        if (dati == null) {
            chiamata.reject("Il PDF è vuoto.");
            return;
        }
        try {
            byte[] contenuto = Base64.decode(dati, Base64.DEFAULT);
            JSObject esito = new JSObject();
            if (Build.VERSION.SDK_INT >= 29) {
                ContentResolver archivio = getContext().getContentResolver();
                ContentValues voci = new ContentValues();
                voci.put(MediaStore.Downloads.DISPLAY_NAME, nome);
                voci.put(MediaStore.Downloads.MIME_TYPE, PDF);
                voci.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Censisci");
                voci.put(MediaStore.Downloads.IS_PENDING, 1);
                Uri uri = archivio.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, voci);
                if (uri == null) throw new IllegalStateException("Nessun posto dove scrivere");
                try (OutputStream uscita = archivio.openOutputStream(uri)) {
                    if (uscita == null) throw new IllegalStateException("File non apribile");
                    uscita.write(contenuto);
                }
                voci.clear();
                voci.put(MediaStore.Downloads.IS_PENDING, 0);
                archivio.update(uri, voci, null, null);
                // Se il nome c'era già il telefono ne sceglie uno nuovo: si riporta quello vero
                try (Cursor c = archivio.query(uri, new String[] { MediaStore.Downloads.DISPLAY_NAME }, null, null, null)) {
                    if (c != null && c.moveToFirst()) nome = c.getString(0);
                }
                esito.put("uri", uri.toString());
            } else {
                File cartella = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Censisci");
                if (!cartella.exists() && !cartella.mkdirs()) throw new IllegalStateException("Cartella non creata");
                File file = new File(cartella, nome);
                for (int n = 1; file.exists(); n++) file = new File(cartella, nome.replaceFirst("\\.pdf$", "") + " (" + n + ").pdf");
                try (OutputStream uscita = new FileOutputStream(file)) {
                    uscita.write(contenuto);
                }
                nome = file.getName();
                esito.put("uri", FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", file).toString());
            }
            esito.put("nome", nome);
            esito.put("cartella", "Download/Censisci");
            chiamata.resolve(esito);
        } catch (Exception e) {
            chiamata.reject("Il PDF non è stato salvato.", e);
        }
    }

    @PluginMethod
    public void apriPdf(PluginCall chiamata) {
        String uri = chiamata.getString("uri");
        if (uri == null) {
            chiamata.reject("Manca il file da aprire.");
            return;
        }
        try {
            Intent apri = new Intent(Intent.ACTION_VIEW);
            apri.setDataAndType(Uri.parse(uri), PDF);
            apri.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(Intent.createChooser(apri, "Apri il PDF").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            chiamata.resolve();
        } catch (Exception e) {
            chiamata.reject("Sul telefono non c'è un'app per aprire i PDF.", e);
        }
    }

    @PluginMethod
    public void condividiPdf(PluginCall chiamata) {
        String nome = chiamata.getString("nome", "censimento.pdf");
        String dati = chiamata.getString("dati");
        String titolo = chiamata.getString("titolo", "");
        if (dati == null) {
            chiamata.reject("Il PDF è vuoto.");
            return;
        }
        try {
            // Il file da condividere sta nella memoria temporanea dell'app: le altre app lo leggono solo per questo invio
            File cartella = new File(getContext().getCacheDir(), "condivisi");
            if (!cartella.exists() && !cartella.mkdirs()) throw new IllegalStateException("Cartella non creata");
            File[] vecchi = cartella.listFiles();
            if (vecchi != null) for (File v : vecchi) v.delete();
            File file = new File(cartella, nome);
            try (OutputStream uscita = new FileOutputStream(file)) {
                uscita.write(Base64.decode(dati, Base64.DEFAULT));
            }
            Uri uri = FileProvider.getUriForFile(getContext(), getContext().getPackageName() + ".fileprovider", file);
            Intent invio = new Intent(Intent.ACTION_SEND);
            invio.setType(PDF);
            invio.putExtra(Intent.EXTRA_STREAM, uri);
            invio.putExtra(Intent.EXTRA_SUBJECT, titolo);
            invio.setClipData(ClipData.newRawUri(nome, uri));
            invio.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent scelta = Intent.createChooser(invio, "Condividi il PDF");
            scelta.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            getActivity().startActivity(scelta);
            chiamata.resolve();
        } catch (Exception e) {
            chiamata.reject("Il PDF non è stato condiviso.", e);
        }
    }
}
