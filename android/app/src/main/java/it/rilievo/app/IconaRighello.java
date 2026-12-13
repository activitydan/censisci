package it.rilievo.app;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import androidx.core.graphics.PathParser;

/** Il righello: la stessa icona che la fotocamera dell'app mette accanto a «Misura AR». */
final class IconaRighello extends Drawable {

    /** Disegno in un riquadro di 24 unità: il corpo del righello e le sue quattro tacche. */
    private static final String DISEGNO =
        "M21.3 15.3a2.4 2.4 0 0 1 0 3.4l-2.6 2.6a2.4 2.4 0 0 1-3.4 0L2.7 8.7a2.41 2.41 0 0 1 0-3.4l2.6-2.6a2.41 2.41 0 0 1 3.4 0Z" +
        "M14.5 12.5l2-2M11.5 9.5l2-2M8.5 6.5l2-2M17.5 15.5l2-2";

    private final Paint segno = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path percorso = new Path();
    private final int lato;

    IconaRighello(float densita, int colore) {
        lato = Math.round(18 * densita);
        segno.setStyle(Paint.Style.STROKE);
        segno.setStrokeCap(Paint.Cap.ROUND);
        segno.setStrokeJoin(Paint.Join.ROUND);
        segno.setStrokeWidth(2f * lato / 24f);
        segno.setColor(colore);
        try {
            Path letto = PathParser.createPathFromPathData(DISEGNO);
            if (letto != null) {
                Matrix scala = new Matrix();
                scala.setScale(lato / 24f, lato / 24f);
                letto.transform(scala);
                percorso.set(letto);
            }
        } catch (RuntimeException e) {
            // Senza disegno resta la scritta da sola
        }
    }

    @Override
    public void draw(Canvas tela) {
        tela.save();
        tela.translate(getBounds().left, getBounds().top);
        tela.drawPath(percorso, segno);
        tela.restore();
    }

    @Override
    public int getIntrinsicWidth() {
        return lato;
    }

    @Override
    public int getIntrinsicHeight() {
        return lato;
    }

    @Override
    public void setAlpha(int alfa) {
        segno.setAlpha(alfa);
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter filtro) {
        segno.setColorFilter(filtro);
        invalidateSelf();
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
