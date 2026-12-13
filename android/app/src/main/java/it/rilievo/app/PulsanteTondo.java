package it.rilievo.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Pulsante tondo del misuratore, con l'icona disegnata a mano: gli stessi della fotocamera dell'app. */
final class PulsanteTondo extends View {

    static final int CHIUDI = 0;
    static final int ANNULLA = 1;
    static final int PIU = 2;
    static final int SCATTO = 3;
    static final int TORCIA = 4;
    static final int FORMATO = 5;
    static final int GRIGLIA = 6;

    private static final int CAMERA = 0xB30B1226;
    private static final int BIANCO = 0xFFFFFFFF;
    private static final int TESTO = 0xFF16203A;

    private final int tipo;
    private final float d;
    /** Per la torcia e la griglia: accesa. */
    private boolean acceso;
    private final Paint fondo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint segno = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path percorso = new Path();
    private final RectF arco = new RectF();

    PulsanteTondo(Context contesto, int tipo, String nome) {
        super(contesto);
        this.tipo = tipo;
        d = getResources().getDisplayMetrics().density;
        fondo.setStyle(Paint.Style.FILL);
        segno.setStyle(Paint.Style.STROKE);
        segno.setStrokeCap(Paint.Cap.ROUND);
        segno.setStrokeJoin(Paint.Join.ROUND);
        setContentDescription(nome);
        setClickable(true);
        setFocusable(true);
    }

    @Override
    public void setEnabled(boolean attivo) {
        super.setEnabled(attivo);
        setAlpha(attivo ? 1f : 0.4f);
    }

    /** La torcia accesa si riconosce a colpo d'occhio: il pulsante diventa bianco con la saetta piena. */
    void acceso(boolean si) {
        if (acceso == si) return;
        acceso = si;
        invalidate();
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas tela) {
        float w = getWidth();
        float h = getHeight();
        float cx = w / 2f;
        float cy = h / 2f;
        float r = Math.min(w, h) / 2f;
        boolean premuto = isPressed();

        if (tipo == SCATTO) {
            // Anello bianco con il disco dentro, come il pulsante di scatto
            segno.setColor(BIANCO);
            segno.setStrokeWidth(4 * d);
            tela.drawCircle(cx, cy, r - 2 * d, segno);
            fondo.setColor(BIANCO);
            tela.drawCircle(cx, cy, (premuto ? r - 10 * d : r - 8 * d), fondo);
            return;
        }

        if (tipo == PIU) {
            fondo.setColor(premuto ? 0xFFE3E6EC : BIANCO);
            tela.drawCircle(cx, cy, r, fondo);
            segno.setColor(TESTO);
            segno.setStrokeWidth(2.5f * d);
            float m = 14 * d;
            tela.drawLine(cx - m, cy, cx + m, cy, segno);
            tela.drawLine(cx, cy - m, cx, cy + m, segno);
            return;
        }

        boolean chiaro = (tipo == TORCIA || tipo == GRIGLIA) && acceso;
        if (chiaro) fondo.setColor(premuto ? 0xFFE3E6EC : BIANCO);
        else fondo.setColor(premuto ? 0xFF0B1226 : CAMERA);
        tela.drawCircle(cx, cy, r, fondo);
        segno.setColor(chiaro ? TESTO : BIANCO);
        segno.setStrokeWidth(2 * d);
        // Le icone sono disegnate in un riquadro di 24 unità, largo 20 dp
        float u = 20 * d / 24f;
        float ox = cx - 12 * u;
        float oy = cy - 12 * u;
        percorso.rewind();
        if (tipo == CHIUDI) {
            percorso.moveTo(ox + 6 * u, oy + 6 * u);
            percorso.lineTo(ox + 18 * u, oy + 18 * u);
            percorso.moveTo(ox + 18 * u, oy + 6 * u);
            percorso.lineTo(ox + 6 * u, oy + 18 * u);
        } else if (tipo == TORCIA) {
            // Saetta, il segno del flash
            percorso.moveTo(ox + 13 * u, oy + 2 * u);
            percorso.lineTo(ox + 3 * u, oy + 14 * u);
            percorso.lineTo(ox + 12 * u, oy + 14 * u);
            percorso.lineTo(ox + 11 * u, oy + 22 * u);
            percorso.lineTo(ox + 21 * u, oy + 10 * u);
            percorso.lineTo(ox + 12 * u, oy + 10 * u);
            percorso.close();
            if (acceso) {
                fondo.setColor(TESTO);
                tela.drawPath(percorso, fondo);
            }
        } else if (tipo == GRIGLIA) {
            // Un riquadro diviso in terzi
            arco.set(ox + 3 * u, oy + 3 * u, ox + 21 * u, oy + 21 * u);
            percorso.addRoundRect(arco, 2 * u, 2 * u, Path.Direction.CW);
            percorso.moveTo(ox + 9 * u, oy + 3 * u);
            percorso.lineTo(ox + 9 * u, oy + 21 * u);
            percorso.moveTo(ox + 15 * u, oy + 3 * u);
            percorso.lineTo(ox + 15 * u, oy + 21 * u);
            percorso.moveTo(ox + 3 * u, oy + 9 * u);
            percorso.lineTo(ox + 21 * u, oy + 9 * u);
            percorso.moveTo(ox + 3 * u, oy + 15 * u);
            percorso.lineTo(ox + 21 * u, oy + 15 * u);
        } else if (tipo == FORMATO) {
            // Due riquadri incrociati, uno in piedi e uno coricato: il formato della foto
            arco.set(ox + 6 * u, oy + 2 * u, ox + 18 * u, oy + 22 * u);
            percorso.addRoundRect(arco, 2 * u, 2 * u, Path.Direction.CW);
            arco.set(ox + 2 * u, oy + 6 * u, ox + 22 * u, oy + 18 * u);
            percorso.addRoundRect(arco, 2 * u, 2 * u, Path.Direction.CW);
        } else {
            // Freccia che torna indietro
            percorso.moveTo(ox + 9 * u, oy + 14 * u);
            percorso.lineTo(ox + 4 * u, oy + 9 * u);
            percorso.lineTo(ox + 9 * u, oy + 4 * u);
            percorso.moveTo(ox + 4 * u, oy + 9 * u);
            percorso.lineTo(ox + 14.5f * u, oy + 9 * u);
            arco.set(ox + 9 * u, oy + 9 * u, ox + 20 * u, oy + 20 * u);
            percorso.arcTo(arco, -90, 180);
            percorso.lineTo(ox + 11 * u, oy + 20 * u);
        }
        tela.drawPath(percorso, segno);
    }
}
