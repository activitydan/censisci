package it.rilievo.app;

import android.content.Context;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;

/**
 * Verso dove guarda la fotocamera, in gradi da nord in senso orario.
 * La legge il misuratore mentre è aperto: la bussola della pagina in quel momento è ferma,
 * e darebbe la direzione che il telefono aveva prima di cominciare a misurare.
 */
final class Bussola implements SensorEventListener {

    /** Una lettura più vecchia di così non dice più dove si sta guardando. */
    private static final long SCADENZA = 2_000;

    private final SensorManager sensori;
    private final Sensor vettore;
    private final float[] rotazione = new float[9];
    private volatile float gradi = Float.NaN;
    private volatile long quando;

    Bussola(Context c) {
        sensori = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
        vettore = sensori == null ? null : sensori.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
    }

    void avvia() {
        if (vettore != null) sensori.registerListener(this, vettore, SensorManager.SENSOR_DELAY_UI);
    }

    void ferma() {
        if (vettore != null) sensori.unregisterListener(this);
    }

    @Override
    public void onSensorChanged(SensorEvent lettura) {
        try {
            SensorManager.getRotationMatrixFromVector(rotazione, lettura.values);
        } catch (IllegalArgumentException e) {
            return;
        }
        gradi = versoDoveGuarda(rotazione);
        quando = SystemClock.elapsedRealtime();
    }

    @Override
    public void onAccuracyChanged(Sensor sensore, int quanto) {}

    /**
     * La direzione di adesso rispetto al nord vero, oppure NaN se il telefono non la dà.
     * Il sensore dà il nord magnetico: con la posizione si aggiunge la declinazione del posto.
     */
    float direzione(Localizzatore.Punto dove) {
        float letta = gradi;
        if (Float.isNaN(letta) || SystemClock.elapsedRealtime() - quando > SCADENZA) return Float.NaN;
        if (dove != null) {
            float quota = dove.altitudine == null ? 0f : dove.altitudine.floatValue();
            letta += new GeomagneticField((float) dove.lat, (float) dove.lon, quota, System.currentTimeMillis()).getDeclination();
        }
        return ((letta % 360f) + 360f) % 360f;
    }

    /**
     * `r` porta dagli assi del telefono a quelli del mondo (x est, y nord, z alto), riga per riga.
     * La fotocamera guarda lungo -z del telefono. Separata dal sensore per poterla provare.
     */
    static float versoDoveGuarda(float[] r) {
        float est = -r[2];
        float nord = -r[5];
        // Telefono quasi piatto (si fotografa per terra, o verso l'alto): vale il lato alto del telefono
        if (est * est + nord * nord < 0.09f) {
            est = r[1];
            nord = r[4];
        }
        float gradi = (float) Math.toDegrees(Math.atan2(est, nord));
        return (gradi + 360f) % 360f;
    }
}
