package it.rilievo.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Fa vedere che cosa entra nella foto: scurisce quello che il formato scelto lascia fuori. Se la si chiede, disegna la griglia dei terzi. */
final class Cornice extends View {

    private int formato = Formato.INTERO;
    private final Paint velo = new Paint();
    private final Paint filo = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint riga = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int[] r = new int[4];
    private final float spessore;
    private boolean griglia;

    Cornice(Context contesto) {
        super(contesto);
        spessore = getResources().getDisplayMetrics().density;
        velo.setStyle(Paint.Style.FILL);
        velo.setColor(0x990B1226);
        filo.setStyle(Paint.Style.STROKE);
        filo.setStrokeWidth(spessore);
        filo.setColor(0xB3FFFFFF);
        riga.setStyle(Paint.Style.STROKE);
        riga.setStrokeWidth(spessore);
        riga.setColor(0x80FFFFFF);
    }

    boolean griglia() {
        return griglia;
    }

    /** La griglia dei terzi aiuta a tenere dritta l'inquadratura: sta dentro il riquadro della foto. */
    void griglia(boolean si) {
        if (griglia == si) return;
        griglia = si;
        invalidate();
    }

    void formato(int quale) {
        if (formato == quale) return;
        formato = quale;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas tela) {
        int w = getWidth();
        int h = getHeight();
        Formato.riquadro(formato, w, h, r);
        if (r[2] < w || r[3] < h) {
            if (r[1] > 0) {
                tela.drawRect(0, 0, w, r[1], velo);
                tela.drawRect(0, r[1] + r[3], w, h, velo);
            }
            if (r[0] > 0) {
                tela.drawRect(0, r[1], r[0], r[1] + r[3], velo);
                tela.drawRect(r[0] + r[2], r[1], w, r[1] + r[3], velo);
            }
            float m = spessore / 2f;
            tela.drawRect(r[0] + m, r[1] + m, r[0] + r[2] - m, r[1] + r[3] - m, filo);
        }
        if (griglia) {
            for (int i = 1; i <= 2; i++) {
                float x = r[0] + r[2] * i / 3f;
                float y = r[1] + r[3] * i / 3f;
                tela.drawLine(x, r[1], x, r[1] + r[3], riga);
                tela.drawLine(r[0], y, r[0] + r[2], y, riga);
            }
        }
    }
}
