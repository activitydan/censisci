package it.rilievo.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import java.util.Locale;

/**
 * Mirino, linee e quote disegnati sopra l'immagine della fotocamera. Stesso disegno della versione web.
 * Riconosce anche il dito che prende un punto già fissato per spostarlo: il calcolo lo fa il misuratore.
 */
final class QuoteView extends View {

    /** Chi viene avvisato quando il dito prende, sposta e lascia un punto. Le posizioni sono in punti dello schermo. */
    interface Ascolto {
        void preso(int numero, float x, float y);

        void mosso(float x, float y);

        /** `quando` è l'istante del distacco, sull'orologio di SystemClock.uptimeMillis(). */
        void lasciato(boolean annullato, long quando);

        /** Due dita si sono allargate o strette: di quanto, rispetto a un attimo prima (più di uno se si allargano). */
        void pizzico(float fattore);
    }

    /** Raggio, in punti indipendenti dalla densità, entro cui il dito prende un punto. */
    private static final float PRESA = 30f;

    private static final int BIANCO = 0xFFFFFFFF;
    private static final int SCURO = 0x8C0B1226;
    private static final int QUOTA = 0xFF2B8CCE;
    private static final int TESTO = 0xFF16203A;

    private final float d;
    private final Paint contorno = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linea = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tratto = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pieno = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bordo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fondo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint testo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path percorso = new Path();
    private final RectF riquadro = new RectF();
    private volatile Scena scena;
    private Ascolto ascolto;
    /** Dito che sta spostando un punto: -1 se nessuno. */
    private int dito = -1;
    /** Strisce in alto e in basso occupate dalla riga di stato e dai pulsanti: le quote ne restano fuori. */
    private float sopra;
    private float sotto;
    private final Path buco = new Path();
    private final float[] taglio = new float[4];
    private final ScaleGestureDetector pizzico;

    QuoteView(Context contesto) {
        super(contesto);
        d = getResources().getDisplayMetrics().density;
        float sp = getResources().getDisplayMetrics().scaledDensity;

        contorno.setStyle(Paint.Style.STROKE);
        contorno.setStrokeCap(Paint.Cap.ROUND);
        contorno.setColor(SCURO);
        linea.setStyle(Paint.Style.STROKE);
        linea.setStrokeCap(Paint.Cap.ROUND);
        linea.setColor(BIANCO);
        tratto.setStyle(Paint.Style.STROKE);
        tratto.setStrokeCap(Paint.Cap.ROUND);
        tratto.setColor(BIANCO);
        tratto.setStrokeWidth(2.5f * d);
        tratto.setPathEffect(new DashPathEffect(new float[] { 8 * d, 7 * d }, 0));
        pieno.setStyle(Paint.Style.FILL);
        pieno.setColor(BIANCO);
        bordo.setStyle(Paint.Style.STROKE);
        bordo.setColor(QUOTA);
        fondo.setStyle(Paint.Style.FILL);
        fondo.setColor(BIANCO);
        fondo.setShadowLayer(4 * d, 0, d, 0x40000000);
        testo.setColor(TESTO);
        testo.setTextSize(14 * sp);
        testo.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        testo.setFontFeatureSettings("tnum");
        testo.setTextAlign(Paint.Align.CENTER);

        pizzico = new ScaleGestureDetector(contesto, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector chi) {
                float fattore = chi.getScaleFactor();
                if (ascolto != null && dito < 0 && fattore > 0f && !Float.isNaN(fattore) && !Float.isInfinite(fattore)) ascolto.pizzico(fattore);
                return true;
            }
        });
    }

    void mostra(Scena s) {
        scena = s;
        postInvalidateOnAnimation();
    }

    void ascolta(Ascolto a) {
        ascolto = a;
    }

    /** Quanto spazio prendono, in alto e in basso, la riga di stato e i pulsanti. */
    void margini(float alto, float basso) {
        sopra = alto;
        sotto = basso;
        invalidate();
    }

    /** Numero del punto fissato più vicino al dito, 0 se nessuno è abbastanza vicino. */
    private static int vicino(Scena s, float x, float y, float raggio) {
        int scelto = 0;
        float migliore = raggio;
        for (int i = 0; i < s.quanti; i++) {
            int k = i * 6;
            int vista = (int) s.segmenti[k + 5];
            // Un estremo fuori dalla vista non si prende: sullo schermo c'è solo il punto in cui la linea esce
            float da = (vista & Scena.VERO_A) == 0 ? raggio : (float) Math.hypot(s.segmenti[k] - x, s.segmenti[k + 1] - y);
            if (da < migliore) {
                migliore = da;
                scelto = s.numeri[i * 2];
            }
            float db = (vista & Scena.VERO_B) == 0 ? raggio : (float) Math.hypot(s.segmenti[k + 2] - x, s.segmenti[k + 3] - y);
            if (db < migliore) {
                migliore = db;
                scelto = s.numeri[i * 2 + 1];
            }
        }
        if (s.aperto && s.apertoVisibile && Math.hypot(s.apertoX - x, s.apertoY - y) < migliore) scelto = s.numeroAperto;
        return scelto;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        // Due dita che si allargano o si stringono cambiano lo zoom; non mentre un punto è in mano
        if (dito < 0) pizzico.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                Scena s = scena;
                if (s == null || ascolto == null) return false;
                // Il tocco si tiene anche se non prende un punto: può essere il primo di due dita
                if (!s.segue || s.sposta) return true;
                int numero = vicino(s, e.getX(), e.getY(), PRESA * d);
                if (numero == 0) return true;
                dito = e.getPointerId(0);
                ascolto.preso(numero, e.getX(), e.getY());
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (dito < 0) return true;
                int i = e.findPointerIndex(dito);
                if (i >= 0) ascolto.mosso(e.getX(i), e.getY(i));
                return true;
            }
            case MotionEvent.ACTION_POINTER_UP:
                // Un secondo dito che si alza non conta: conta solo quello che tiene il punto
                if (dito >= 0 && e.getPointerId(e.getActionIndex()) == dito) lascia(false, e.getEventTime());
                return true;
            case MotionEvent.ACTION_UP:
                lascia(false, e.getEventTime());
                return true;
            case MotionEvent.ACTION_CANCEL:
                lascia(true, e.getEventTime());
                return true;
            default:
                return true;
        }
    }

    private void lascia(boolean annullato, long quando) {
        if (dito < 0) return;
        dito = -1;
        if (ascolto != null) ascolto.lasciato(annullato, quando);
    }

    static String misura(float cm) {
        if (cm < 99.95f) return String.format(Locale.ITALY, "%.1f cm", cm);
        return String.format(Locale.ITALY, "%.2f m", cm / 100f);
    }

    /** Una misura solo indicativa: senza decimali che non ha, e con il segno di «circa» davanti. */
    static String circa(float cm) {
        if (cm < 99.5f) return "≈ " + Math.round(cm) + " cm";
        return String.format(Locale.ITALY, "≈ %.1f m", cm / 100f);
    }

    @Override
    protected void onDraw(Canvas tela) {
        Scena s = scena;
        if (s == null) return;

        // La lente è disegnata sotto questa vista: linee, punti e quote non devono passarle sopra
        boolean conLente = s.sposta && s.lenteRaggio > 0f;
        if (conLente) {
            tela.save();
            buco.rewind();
            buco.addCircle(s.lenteX, s.lenteY, s.lenteRaggio + 2 * d, Path.Direction.CW);
            tela.clipOutPath(buco);
        }

        // Linee delle misure chiuse
        for (int i = 0; i < s.quanti; i++) {
            int k = i * 6;
            if (s.segmenti[k + 5] == 0) continue;
            traccia(tela, s.segmenti[k], s.segmenti[k + 1], s.segmenti[k + 2], s.segmenti[k + 3]);
        }
        // Bordi del cartello riconosciuti attorno al mirino: tratteggiati finché non si prendono
        if (s.sagoma != null && !s.sposta) {
            percorso.rewind();
            percorso.moveTo(s.sagoma[0], s.sagoma[1]);
            for (int i = 1; i < 4; i++) percorso.lineTo(s.sagoma[i * 2], s.sagoma[i * 2 + 1]);
            percorso.close();
            float[] giro = s.contorno;
            if (giro != null && giro.length >= 6) {
                // Un tondo, un triangolo: il riquadro che ne dà larghezza e altezza resta sottile, e tratteggiato
                // è il contorno vero dell'oggetto
                contorno.setStrokeWidth(3.5f * d);
                linea.setStrokeWidth(1.5f * d);
                linea.setAlpha(170);
                tela.drawPath(percorso, contorno);
                tela.drawPath(percorso, linea);
                linea.setAlpha(255);
                percorso.rewind();
                percorso.moveTo(giro[0], giro[1]);
                for (int i = 2; i + 1 < giro.length; i += 2) percorso.lineTo(giro[i], giro[i + 1]);
                percorso.close();
            }
            contorno.setStrokeWidth(5 * d);
            tela.drawPath(percorso, contorno);
            tela.drawPath(percorso, tratto);
        }
        // Misura in corso: dal primo punto al mirino
        if (s.aperto && s.apertoVisibile && s.mira && !s.sposta) {
            contorno.setStrokeWidth(5 * d);
            tela.drawLine(s.apertoX, s.apertoY, s.miraX, s.miraY, contorno);
            tela.drawLine(s.apertoX, s.apertoY, s.miraX, s.miraY, tratto);
        }
        // Estremi
        for (int i = 0; i < s.quanti; i++) {
            int k = i * 6;
            int vista = (int) s.segmenti[k + 5];
            if ((vista & Scena.VERO_A) != 0) estremo(tela, s.segmenti[k], s.segmenti[k + 1]);
            if ((vista & Scena.VERO_B) != 0) estremo(tela, s.segmenti[k + 2], s.segmenti[k + 3]);
        }
        if (s.aperto && s.apertoVisibile) estremo(tela, s.apertoX, s.apertoY);

        if (s.sposta) spostato(tela, s);
        else mirino(tela, s);

        // Le quote stanno sopra tutto il resto
        for (int i = 0; i < s.quanti; i++) {
            int k = i * 6;
            if (s.segmenti[k + 5] == 0) continue;
            quota(tela, s.segmenti[k], s.segmenti[k + 1], s.segmenti[k + 2], s.segmenti[k + 3], misura(s.segmenti[k + 4]));
        }
        if (s.aperto && s.apertoVisibile && s.mira && !s.sposta && s.cmAperto >= 0.05f) {
            quota(tela, s.apertoX, s.apertoY, s.miraX, s.miraY, misura(s.cmAperto));
        }
        // Larghezza e altezza della forma proposta: sul lato in basso e su quello a sinistra
        if (s.sagoma != null && s.sagomaPronta && !s.sposta) {
            quota(tela, s.sagoma[0], s.sagoma[1], s.sagoma[2], s.sagoma[3], s.sagomaCirca ? circa(s.sagomaLargo) : misura(s.sagomaLargo));
            quota(tela, s.sagoma[0], s.sagoma[1], s.sagoma[6], s.sagoma[7], s.sagomaCirca ? circa(s.sagomaAlto) : misura(s.sagomaAlto));
        }
        if (conLente) tela.restore();
    }

    private void traccia(Canvas tela, float ax, float ay, float bx, float by) {
        contorno.setStrokeWidth(5 * d);
        linea.setStrokeWidth(2.5f * d);
        tela.drawLine(ax, ay, bx, by, contorno);
        tela.drawLine(ax, ay, bx, by, linea);
    }

    private void estremo(Canvas tela, float x, float y) {
        bordo.setStrokeWidth(2 * d);
        tela.drawCircle(x, y, 5 * d, pieno);
        tela.drawCircle(x, y, 5 * d, bordo);
    }

    /** Il punto che segue il dito: più grande degli altri, con il cerchio disteso sulla superficie che ha sotto. */
    private void spostato(Canvas tela, Scena s) {
        if (s.anello != null && s.spostaSuSuperficie && !s.spostaAgganciato) cerchio(tela, s.anello);
        bordo.setStrokeWidth(3 * d);
        pieno.setAlpha(s.spostaSuSuperficie ? 255 : 140);
        tela.drawCircle(s.spostaX, s.spostaY, 8 * d, pieno);
        pieno.setAlpha(255);
        tela.drawCircle(s.spostaX, s.spostaY, 8 * d, bordo);
    }

    private void cerchio(Canvas tela, float[] punti) {
        percorso.rewind();
        percorso.moveTo(punti[0], punti[1]);
        for (int i = 2; i < punti.length; i += 2) percorso.lineTo(punti[i], punti[i + 1]);
        percorso.close();
        contorno.setStrokeWidth(4.5f * d);
        linea.setStrokeWidth(2 * d);
        tela.drawPath(percorso, contorno);
        tela.drawPath(percorso, linea);
    }

    private void mirino(Canvas tela, Scena s) {
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;
        if (!s.mira) {
            // Nessuna superficie sotto il mirino: cerchio spento al centro
            contorno.setStrokeWidth(4.5f * d);
            linea.setStrokeWidth(2 * d);
            linea.setAlpha(140);
            tela.drawCircle(cx, cy, 16 * d, contorno);
            tela.drawCircle(cx, cy, 16 * d, linea);
            linea.setAlpha(255);
            return;
        }
        if (s.anello != null) {
            // Superficie solo stimata: il cerchio si attenua, per dire che il punto è meno sicuro
            if (s.avviso == Scena.AVVISO_INCERTA) linea.setAlpha(140);
            cerchio(tela, s.anello);
            linea.setAlpha(255);
        }
        if (s.agganciato) {
            bordo.setStrokeWidth(3 * d);
            tela.drawCircle(s.miraX, s.miraY, 8 * d, pieno);
            tela.drawCircle(s.miraX, s.miraY, 8 * d, bordo);
        } else {
            contorno.setStrokeWidth(2 * d);
            tela.drawCircle(s.miraX, s.miraY, 3.5f * d, pieno);
            tela.drawCircle(s.miraX, s.miraY, 3.5f * d, contorno);
        }
    }

    /**
     * Etichetta con il valore: sopra la linea se è orizzontale, di fianco se è verticale.
     * Sta a metà del tratto che si vede nell'area libera dai comandi: di una misura lunga vista da vicino un estremo
     * cade molto fuori dallo schermo, e la metà della linea intera sarebbe fuori anche lei.
     */
    private void quota(Canvas tela, float ax, float ay, float bx, float by, String valore) {
        float alto = sopra;
        float basso = getHeight() - sotto;
        boolean libero = Ritaglio.segmento(ax, ay, bx, by, 0f, alto, getWidth(), basso, taglio);
        if (!libero) {
            // La linea passa solo dietro i comandi: l'etichetta le resta comunque accanto
            if (!Ritaglio.segmento(ax, ay, bx, by, 0f, 0f, getWidth(), getHeight(), taglio)) return;
            alto = 0f;
            basso = getHeight();
        }
        float mx = (taglio[0] + taglio[2]) / 2f;
        float my = (taglio[1] + taglio[3]) / 2f;
        float larghezza = testo.measureText(valore) + 16 * d;
        float altezza = 26 * d;
        boolean orizzontale = Math.abs(bx - ax) >= Math.abs(by - ay);
        float x = orizzontale ? mx : mx + larghezza / 2f + 10 * d;
        float y = orizzontale ? my - altezza / 2f - 10 * d : my;
        // L'etichetta non esce dallo schermo né finisce sotto i comandi
        x = Math.max(larghezza / 2f + 6 * d, Math.min(getWidth() - larghezza / 2f - 6 * d, x));
        y = Math.max(alto + altezza / 2f + 6 * d, Math.min(basso - altezza / 2f - 6 * d, y));
        riquadro.set(x - larghezza / 2f, y - altezza / 2f, x + larghezza / 2f, y + altezza / 2f);
        tela.drawRoundRect(riquadro, 5 * d, 5 * d, fondo);
        Paint.FontMetrics m = testo.getFontMetrics();
        tela.drawText(valore, x, y - (m.ascent + m.descent) / 2f, testo);
    }
}
