package it.rilievo.app;

import android.media.Image;
import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.PathShape;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.util.Size;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import com.google.ar.core.Anchor;
import com.google.ar.core.ArCoreApk;
import com.google.ar.core.Camera;
import com.google.ar.core.CameraConfig;
import com.google.ar.core.CameraConfigFilter;
import com.google.ar.core.Config;
import com.google.ar.core.Coordinates2d;
import com.google.ar.core.DepthPoint;
import com.google.ar.core.Frame;
import com.google.ar.core.HitResult;
import com.google.ar.core.Plane;
import com.google.ar.core.Point;
import com.google.ar.core.Pose;
import com.google.ar.core.Session;
import com.google.ar.core.Trackable;
import com.google.ar.core.TrackingFailureReason;
import com.google.ar.core.TrackingState;
import com.google.ar.core.exceptions.CameraNotAvailableException;
import com.google.ar.core.exceptions.UnavailableDeviceNotCompatibleException;
import com.google.ar.core.exceptions.UnavailableUserDeclinedInstallationException;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Misuratore in realtà aumentata (ARCore).
 * Il telefono riconosce le superfici e dà la posizione reale, in metri, del punto al centro
 * dello schermo: la misura è la distanza tra due di questi punti. Qui si disegna l'immagine della
 * fotocamera e la lente; mirino, linee e quote stanno in QuoteView, sopra.
 * Un punto già fissato si può prendere col dito e spostare. Allo scatto restituisce la foto e le
 * misure, con gli estremi in frazioni della foto e nello spazio, così si possono ritoccare anche dopo.
 *
 * Per la precisione: il punto si appoggia di preferenza a un piano riconosciuto, e alla mappa di
 * profondità solo dove davanti al piano c'è un oggetto; la distanza letta dalla profondità passa da un
 * filtro; il punto che si fissa è la media dei fotogrammi fermi di poco PRIMA che il dito tocchi lo
 * schermo, perché il tocco muove il telefono.
 */
public class MisuraArActivity extends Activity implements GLSurfaceView.Renderer, QuoteView.Ascolto {

    static final String FOTO = "foto";
    static final String LARGHEZZA = "larghezza";
    static final String ALTEZZA = "altezza";
    static final String MISURE = "misure";
    static final String VISTA = "vista";
    static final String ERRORE = "errore";
    /** Dove si trovava il telefono allo scatto: latitudine, longitudine, precisione e quota. */
    static final String POSIZIONE = "posizione";
    /** Il formato della foto: arriva dalla pagina e le torna indietro, così la scelta resta la stessa ovunque. */
    static final String FORMATO = "formato";
    /** Verso dove guardava la fotocamera allo scatto, in gradi da nord in senso orario. */
    static final String DIREZIONE = "direzione";

    private static final String TAG = "RilievoAR";
    private static final int LATI_ANELLO = 40;

    /** Su che cosa poggia un punto, dal più al meno sicuro. */
    private static final int SU_PIANO = 1;
    private static final int SU_PROFONDITA = 2;
    /** Piano riconosciuto, ma oltre il contorno che il telefono ne ha visto e senza conferma dalla profondità. */
    private static final int SU_PIANO_LARGO = 3;
    /** Punto caratteristico dell'immagine: è solo una stima. */
    private static final int SU_PUNTO = 4;

    /** Distanze, in metri, entro cui un punto è credibile. */
    private static final float PIU_VICINO = 0.08f;
    private static final float PIU_LONTANO = 12f;
    /** Raggio sullo schermo, in dp, entro cui il mirino o il punto spostato si agganciano a un punto esistente. */
    private static final float AGGANCIO = 18f;
    private static final float RAGGIO_LENTE = 56f;
    private static final float INGRANDIMENTO = 2.5f;
    /** Millisecondi: quanto prima del tocco si va a cercare il punto, e per quanto si fa la media. */
    private static final long PRIMA_DEL_TOCCO = 30;
    private static final long FINESTRA_MEDIA = 200;
    private static final long PRIMA_DEL_DISTACCO = 60;
    /** Fin dove ingrandisce lo zoom. Oltre, l'immagine sarebbe solo più sgranata. */
    private static final float ZOOM_MASSIMO = 6f;
    /** Millisecondi per cui una forma riconosciuta resta buona senza che una ricerca nuova la ritrovi. */
    private static final long FORMA_REGGE = 1200;
    /** Metri al secondo oltre i quali si è su un mezzo, non a piedi. */
    private static final float IN_VIAGGIO = 3f;

    private static final String PRECISIONE = "#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n";

    private static final String VERTICI =
        "attribute vec4 a_Posizione;\n" +
        "attribute vec2 a_Trama;\n" +
        "varying vec2 v_Trama;\n" +
        "void main() {\n" +
        "  gl_Position = a_Posizione;\n" +
        "  v_Trama = a_Trama;\n" +
        "}\n";

    private static final String FRAMMENTI =
        "#extension GL_OES_EGL_image_external : require\n" +
        PRECISIONE +
        "varying vec2 v_Trama;\n" +
        "uniform samplerExternalOES u_Camera;\n" +
        "void main() {\n" +
        "  gl_FragColor = texture2D(u_Camera, v_Trama);\n" +
        "}\n";

    private static final String VERTICI_LENTE =
        "attribute vec4 a_Posizione;\n" +
        "attribute vec2 a_Trama;\n" +
        "attribute vec2 a_Locale;\n" +
        "varying vec2 v_Trama;\n" +
        "varying vec2 v_Locale;\n" +
        "void main() {\n" +
        "  gl_Position = a_Posizione;\n" +
        "  v_Trama = a_Trama;\n" +
        "  v_Locale = a_Locale;\n" +
        "}\n";

    /** Lente: un cerchio dell'immagine ingrandita, con bordo bianco, croce sottile e un punto azzurro al centro. */
    private static final String FRAMMENTI_LENTE =
        "#extension GL_OES_EGL_image_external : require\n" +
        PRECISIONE +
        "varying vec2 v_Trama;\n" +
        "varying vec2 v_Locale;\n" +
        "uniform samplerExternalOES u_Camera;\n" +
        "uniform float u_Punto;\n" + // quanto vale un dp dentro il cerchio, che ha raggio 1
        "void main() {\n" +
        "  float r = length(v_Locale);\n" +
        "  if (r > 1.0) discard;\n" +
        "  vec3 colore = texture2D(u_Camera, v_Trama).rgb;\n" +
        "  float ax = abs(v_Locale.x);\n" +
        "  float ay = abs(v_Locale.y);\n" +
        "  float croce = max(step(ax, 0.75 * u_Punto), step(ay, 0.75 * u_Punto)) * step(9.0 * u_Punto, r);\n" +
        "  colore = mix(colore, vec3(1.0), 0.8 * croce);\n" +
        "  float anello = smoothstep(4.5 * u_Punto, 5.25 * u_Punto, r) * (1.0 - smoothstep(6.5 * u_Punto, 7.25 * u_Punto, r));\n" +
        "  colore = mix(colore, vec3(1.0), anello);\n" +
        "  float centro = 1.0 - smoothstep(1.25 * u_Punto, 2.0 * u_Punto, r);\n" +
        "  colore = mix(colore, vec3(0.169, 0.549, 0.808), centro);\n" +
        "  float bordo = smoothstep(1.0 - 3.5 * u_Punto, 1.0 - 2.75 * u_Punto, r);\n" +
        "  colore = mix(colore, vec3(1.0), bordo);\n" +
        "  float filo = smoothstep(1.0 - 1.0 * u_Punto, 1.0, r);\n" +
        "  colore = mix(colore, vec3(0.043, 0.071, 0.149), 0.6 * filo);\n" +
        "  gl_FragColor = vec4(colore, 1.0);\n" +
        "}\n";

    /** Punto fissato nello spazio: l'ancora lo tiene fermo mentre il telefono affina la mappa. */
    private static final class Punto3 {

        final int numero;
        Anchor ancora;
        int tipo;
        /** Piano a cui l'ancora è legata, se c'è. */
        Plane piano;
        final float[] p = new float[3];
        /** Com'è girata la superficie sotto il punto. */
        final float[] n = new float[3];
        /** Tiene il punto attaccato alla superficie vera mentre il telefono si sposta. Nullo se il punto non lo usa. */
        Aggancio aggancio;

        Punto3(int numero, Anchor ancora, int tipo, Plane piano) {
            this.numero = numero;
            this.ancora = ancora;
            this.tipo = tipo;
            this.piano = piano;
            aggiorna();
        }

        void aggiorna() {
            if (ancora.getTrackingState() == TrackingState.STOPPED) return;
            Pose posa = ancora.getPose();
            p[0] = posa.tx();
            p[1] = posa.ty();
            p[2] = posa.tz();
            posa.getTransformedAxis(1, 1f, n, 0);
        }
    }

    /**
     * Quello che una ricerca ha trovato: i quattro angoli, nello spazio, del rettangolo che dà larghezza e altezza
     * dell'oggetto (il cartello stesso, se ha quattro lati), e com'è girato.
     */
    private static final class Forma {

        boolean trovata;
        final float[] mondo = new float[12];
        final float[] normale = new float[3];
        /** Piano riconosciuto su cui sta, se c'è. */
        Plane piano;
        /** Le misure sono solo indicative: l'oggetto è lontano, o se ne conosce la distanza ma non com'è girato. */
        boolean circa;
        /** Il contorno vero dell'oggetto, quando non è un rettangolo (un tondo, un triangolo): terne x, y, z. */
        final float[] contorno = new float[Tinta.MAX_VERTICI * 3];
        int vertici;
        /** L'oggetto si riconosce, ma non si sa quanto è lontano. */
        boolean senzaDistanza;
    }

    /** Un punto trovato sotto il mirino o sotto il dito in un fotogramma, con la superficie su cui poggia. */
    private static final class Colpo {

        final float[] p = new float[3];
        /** Orientamento della superficie: l'asse Y è la sua normale. */
        final float[] q = new float[4];
        final float[] n = new float[3];
        int tipo;
        Plane piano;
        float distanza;
        /** Coseno tra la linea di mira e la normale: vicino a zero se la superficie è vista di taglio. */
        float coseno;

        // Solo per le voci della storia
        boolean valido;
        long quando;
        Punto3 agganciato;
        float ditoX;
        float ditoY;

        void copia(Colpo da) {
            System.arraycopy(da.p, 0, p, 0, 3);
            System.arraycopy(da.q, 0, q, 0, 4);
            System.arraycopy(da.n, 0, n, 0, 3);
            tipo = da.tipo;
            piano = da.piano;
            distanza = da.distanza;
            coseno = da.coseno;
        }
    }

    /** Gli ultimi fotogrammi, dal più recente: servono a tornare a poco prima di un tocco. */
    private static final class Storia {

        private final Colpo[] voci;
        private int prossimo;
        int quanti;

        Storia(int capienza) {
            voci = new Colpo[capienza];
            for (int i = 0; i < capienza; i++) voci[i] = new Colpo();
        }

        void azzera() {
            quanti = 0;
            prossimo = 0;
            for (Colpo v : voci) {
                v.valido = false;
                v.agganciato = null;
                v.piano = null;
            }
        }

        Colpo nuova() {
            Colpo v = voci[prossimo];
            prossimo = (prossimo + 1) % voci.length;
            if (quanti < voci.length) quanti++;
            v.valido = false;
            v.agganciato = null;
            v.piano = null;
            return v;
        }

        /** 0 è la voce più recente. */
        Colpo indietro(int i) {
            return voci[((prossimo - 1 - i) % voci.length + voci.length) % voci.length];
        }
    }

    /** Quello che il dito ha fatto, passato dal filo dell'interfaccia a quello del disegno. */
    private static final class Comando {

        static final int PRESO = 1;
        static final int MOSSO = 2;
        static final int LASCIATO = 3;

        final int tipo;
        final int numero;
        final float x;
        final float y;
        final boolean annullato;
        final long quando;

        Comando(int tipo, int numero, float x, float y, boolean annullato, long quando) {
            this.tipo = tipo;
            this.numero = numero;
            this.x = x;
            this.y = y;
            this.annullato = annullato;
            this.quando = quando;
        }
    }

    private GLSurfaceView superficie;
    private QuoteView quote;
    private TextView stato;
    private PulsanteTondo annulla;
    private PulsanteTondo piu;
    private PulsanteTondo scatto;
    private PulsanteTondo luce;
    private TextView forma;
    private TextView gps;
    private Cornice cornice;
    private PulsanteTondo tastoFormato;
    private TextView tastoZoom;
    private PulsanteTondo tastoGriglia;
    /** Quanto è ingrandita l'immagine: lo sceglie il dito, lo legge il filo del disegno. */
    private volatile float zoom = 1f;
    /** Il GPS dice che ci si sta spostando in fretta. */
    private volatile boolean inMovimento;
    private Bussola bussola;
    /** Quale parte dell'immagine finisce nella foto: lo legge anche il filo del disegno, allo scatto. */
    private volatile int formato = Formato.INTERO;
    private float densita;
    /** La fotocamera usata dal misuratore ha il flash, e la torcia è accesa. */
    private volatile boolean haTorcia;
    private volatile boolean torcia;

    private volatile Session sessione;
    private boolean installazioneChiesta;
    private volatile boolean inChiusura;
    private volatile boolean sessioneAttiva;
    private boolean inPrimoPiano;
    private boolean superficieAttiva;
    /** Sotto questa altezza, in punti dello schermo, la lente coprirebbe la riga in alto. */
    private volatile int margineAlto;

    // Da qui in giù: solo nel filo del disegno
    private int trama = -1;
    private int programma;
    private int postoPosizione;
    private int postoTrama;
    private int postoCamera;
    private int programmaLente;
    private int postoPosizioneLente;
    private int postoTramaLente;
    private int postoLocaleLente;
    private int postoCameraLente;
    private int postoPuntoLente;
    private FloatBuffer quadro;
    private FloatBuffer quadroTrama;
    /** Il pezzo di immagine che si vede con lo zoom in uso, nelle coordinate della fotocamera intera. */
    private FloatBuffer quadroVero;
    /** Lo zoom con cui è stato calcolato il fotogramma in corso. */
    private float zoomDisegno = 1f;
    private FloatBuffer lenteQuadro;
    private FloatBuffer lenteTrama;
    private FloatBuffer lenteLocale;
    private final float[] lenteDa = new float[8];
    private final float[] lenteA = new float[8];
    private boolean tramaPronta;
    private boolean geometriaCambiata = true;
    private int larghezza = 1;
    private int altezza = 1;
    private long ultimoTempo;
    private Scena ultimaScena;
    private int erroriDiFila;
    private final float[] vista = new float[16];
    private final float[] proiezione = new float[16];
    /** La proiezione della fotocamera senza lo zoom: serve a chi lavora sull'immagine intera. */
    private final float[] proiezioneVera = new float[16];
    private final float[] vp = new float[16];
    private final float[] occhio = new float[3];
    private final float[] p2 = new float[2];
    private final float[] q2 = new float[2];
    private final float[] r2 = new float[2];
    private final float[] ca = new float[3];
    private final float[] cb = new float[3];
    private final float[] linea4 = new float[4];
    private final float[] locale = new float[3];
    private final float[] mondo = new float[3];
    /** Dal telefono al punto che il telefono ha trovato, e direzione della linea di mira. */
    private final float[] versoPunto = new float[3];
    private final float[] versoMira = new float[3];
    private final float[] giro = new float[LATI_ANELLO * 3];
    /** Orientamento del cerchio sotto il mirino e sotto il punto che segue il dito, addolcito nel tempo. */
    private final Mira.Liscio liscioMira = new Mira.Liscio();
    private final Mira.Liscio liscioDito = new Mira.Liscio();
    private final ArrayList<Punto3[]> segmenti = new ArrayList<>();
    /**
     * Il valore di ogni misura, in centimetri, fermato quando la misura è stata presa. I punti nello spazio possono
     * spostarsi o perdersi (il telefono perde l'orientamento, ci si muove in auto): il valore preso resta quello.
     */
    private final IdentityHashMap<Punto3[], float[]> fermi = new IdentityHashMap<>();
    private Punto3 aperto;
    private int prossimoNumero = 1;
    /** L'immagine del fotogramma in corso, per Aggancio: si copia solo se serve, una volta per fotogramma. */
    private final Aggancio.Foto fotoOra = new Aggancio.Foto();
    private boolean fotoChiesta;
    private Frame fotogrammaInCorso;
    /**
     * Fermo immagine: mentre un punto è in mano non si chiede al telefono un fotogramma nuovo. L'immagine resta quella
     * di quando il dito ha toccato il punto, e con lei la posizione del telefono: la mano può tremare o abbassarsi,
     * il punto si appoggia con calma su un'immagine ferma.
     */
    private Frame fotogrammaFermo;
    private boolean gelo;
    /** La sessione è stata messa in pausa: il fotogramma tenuto fermo non vale più. */
    private volatile boolean scongela;
    /**
     * La forma riconosciuta, guardata da più punti: i suoi quattro angoli si seguono nell'immagine mentre il telefono
     * si sposta, e da lì si ricava di quanto la distanza presa all'inizio era sbagliata. Le misure si correggono di tanto.
     */
    private final Aggancio[] presaForma = new Aggancio[4];
    private boolean presaAvviata;
    private final float[] presaInizio = new float[12];
    private final float[] presaOcchio = new float[3];
    private float fattoreForma = 1f;
    private boolean fattoreCerto;
    private final float[] rapporti = new float[4];
    /** Calibrazione: l'ha chiesta il tasto, la porta avanti il filo del disegno. */
    private volatile boolean calibra;
    private long calibraFatta = -100000;
    private boolean calibraInCorso;
    private float calibraPercorso;
    private int calibraGiro;
    private final float[] calibraOcchio = new float[3];
    private TextView tastoCalibra;
    private final float[] cartaFoto = new float[6];
    private final float[] cartaFotoA = new float[6];
    private final float[] puntoNuovo = new float[3];
    private final float[] giroPunto = new float[4];
    /** Per quanti secondi di seguito il GPS ha dato una velocità da mezzo. */
    private int secondiInViaggio;
    private boolean eraAgganciato;
    private String chiaveComandi = "";
    private String testoProposto = "";
    private String testoMostrato = "";
    private int fotogrammiTesto;

    private final Colpo colpoMira = new Colpo();
    private final Colpo colpoDito = new Colpo();
    private final FiltroDistanza filtroMira = new FiltroDistanza(7);
    private final FiltroDistanza filtroDito = new FiltroDistanza(5);
    /** Un secondo abbondante di fotogrammi: anche chi tiene il dito sul + a lungo ritrova la mira di prima del tocco. */
    private final Storia storiaMira = new Storia(32);
    private final Storia storiaDito = new Storia(16);
    private final ArrayDeque<Comando> comandi = new ArrayDeque<>();
    /** Per quanti fotogrammi di seguito la profondità ha visto qualcosa poco davanti al piano: sotto il mirino e sotto il dito. */
    private final int[] davantiMira = new int[1];
    private final int[] davantiDito = new int[1];
    /** Per quanti fotogrammi di seguito il punto è caduto sul bordo sfumato di un oggetto: sotto il mirino e sotto il dito. */
    private final int[] bordoMira = new int[1];
    private final int[] bordoDito = new int[1];
    /** La profondità letta tutto attorno a un punto dello schermo: dice dove finiscono gli oggetti e come sono girate le superfici. */
    private final Bordo bordo = new Bordo();
    private volatile boolean conProfondita;
    private final float[] grigliaDa = new float[Bordo.NODI * 2];
    private final float[] grigliaA = new float[Bordo.NODI * 2];
    private final float[] scalaDa = new float[4];
    private final float[] scalaA = new float[4];
    private final float[] inversi = new float[Bordo.NODI];
    private final float[] pianoBordo = new float[3];
    private final float[] normaleBordo = new float[3];
    private final float[] avanti = new float[3];
    private final float[] miraDestra = new float[3];
    private final float[] miraSotto = new float[3];
    private float distanzaBordo;
    /** Quanto ci si fida della profondità letta qui: sale ogni volta che coincide con quella che il telefono dà sotto il punto. */
    private int fiducia;

    // Forma del cartello: i quattro bordi attorno al mirino, trovati da soli come fa uno scanner con un foglio

    /** Una ricerca alla volta, fuori dal filo del disegno: dura qualche decina di millisecondi. */
    private final ExecutorService cercatore = Executors.newSingleThreadExecutor();
    private final Sagoma sagoma = new Sagoma();
    /** Il riconoscimento dal colore: trova anche i cartelli tondi e a triangolo, e quelli piccoli perché lontani. */
    private final Tinta tinta = new Tinta();
    private volatile boolean cercaInCorso;
    private long ultimaCerca;
    private volatile long fineCerca;
    /** Quello che l'ultima ricerca ha trovato, in attesa che il filo del disegno lo prenda. */
    private volatile Forma formaNuova;
    /** La forma mostrata: gli angoli nello spazio, da quello in basso a sinistra in senso antiorario per chi guarda. */
    private final float[] formaMondo = new float[12];
    private final float[] formaNormale = new float[3];
    private Plane formaPiano;
    private boolean formaCirca;
    private final float[] formaContorno = new float[Tinta.MAX_VERTICI * 3];
    private int formaVertici;
    /** Ultimo istante in cui una ricerca ha visto un cartello senza poterne dire la distanza. */
    private long vistaSenzaDistanza;
    /** Quante ricerche di seguito hanno ritrovato la forma allo stesso posto, e quando è stata l'ultima. */
    private int formaConferme;
    private long formaVista;
    private volatile boolean chiediForma;
    // Quello che serve alla ricerca: il filo del disegno lo scrive solo quando nessuna ricerca è in corso
    private byte[] grigi = new byte[0];
    private int[] sommaGrigi = new int[0];
    /** L'immagine della fotocamera a colori: la luce a grandezza piena, i due colori a metà. */
    private byte[] lumi = new byte[0];
    private byte[] coloreU = new byte[0];
    private byte[] coloreV = new byte[0];
    private byte[] rigaColore = new byte[0];
    /** La profondità di tutto il fotogramma, in millimetri, e dove cadono in lei tre punti dell'immagine. */
    private short[] fondo = new short[0];
    private int fondoLargo;
    private int fondoAlto;
    private boolean conFondo;
    private final float[] fondoA = new float[6];
    private final float[] avantiCerca = new float[3];
    /** La distanza sotto il mirino viene da un punto solo stimato, o da oltre il limite a cui il mirino si appoggia. */
    private boolean distanzaIncerta;
    private int fiduciaCerca;
    private int grigiLarghi;
    private int grigiAlti;
    private int grigiPasso;
    private int immagineLarga;
    private int immagineAlta;
    private float semeX;
    private float semeY;
    /** Tre punti dell'immagine (l'origine e la fine dei due lati) portati sullo schermo: da qui passa ogni altro punto. */
    private final float[] cartaDa = new float[6];
    private final float[] cartaA = new float[6];
    private final float[] vistaCerca = new float[16];
    private final float[] proiezioneCerca = new float[16];
    private final float[] occhioCerca = new float[3];
    private final float[] miraCerca = new float[3];
    private float distanzaCerca;
    private int larghezzaCerca;
    private int altezzaCerca;
    private Plane pianoCerca;
    private final float[] puntoPiano = new float[3];
    private final float[] normalePiano = new float[3];
    /** Ultimo istante in cui il mirino poggiava su una superficie. */
    private long ultimaMira;

    /** Punto che il dito sta spostando. */
    private Punto3 spostato;
    /** Il dito si è mosso davvero: prima di allora il punto resta dov'è. */
    private boolean spostaAttivo;
    private boolean spostaSuSuperficie;
    private boolean spostaAgganciato;
    private float ditoX;
    private float ditoY;
    /** Dove il dito ha toccato lo schermo, e di quanto deve allontanarsene perché sia un trascinamento. */
    private float presaX;
    private float presaY;
    private float sogliaTrascino;
    /** Distanza tra il punto e il dito quando parte il trascinamento: il punto non salta sotto il dito. */
    private float scartoX;
    private float scartoY;
    private float bersaglioX;
    private float bersaglioY;
    /** L'ultimo posto buono trovato sotto il dito durante lo spostamento in corso. */
    private final Colpo ultimoBuono = new Colpo();
    /** Centro e raggio della lente, in punti dello schermo. */
    private float lenteX;
    private float lenteY;
    private float lenteR;

    // Richieste che arrivano dai pulsanti
    private volatile boolean chiediSegna;
    private volatile boolean chiediAnnulla;
    private volatile boolean chiediScatto;
    /** Istante in cui il dito ha toccato il +, sull'orologio di SystemClock.uptimeMillis(). */
    private volatile long tempoGiu;
    private volatile long tempoSegna;

    @Override
    protected void onCreate(Bundle salvato) {
        super.onCreate(salvato);
        bussola = new Bussola(this);
        densita = getResources().getDisplayMetrics().density;
        sogliaTrascino = ViewConfiguration.get(this).getScaledTouchSlop();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        // L'immagine della fotocamera arriva fin sotto la tacca dello schermo
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams finestra = getWindow().getAttributes();
            finestra.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(finestra);
        }

        final FrameLayout radice = new FrameLayout(this);
        radice.setBackgroundColor(Color.BLACK);
        int tutto = ViewGroup.LayoutParams.MATCH_PARENT;
        int quantoServe = ViewGroup.LayoutParams.WRAP_CONTENT;

        superficie = new GLSurfaceView(this);
        superficie.setPreserveEGLContextOnPause(true);
        superficie.setEGLContextClientVersion(2);
        superficie.setEGLConfigChooser(8, 8, 8, 8, 16, 0);
        superficie.setRenderer(this);
        superficie.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        radice.addView(superficie, new FrameLayout.LayoutParams(tutto, tutto));

        // Tra l'immagine e le quote: scurisce quello che il formato scelto lascia fuori dalla foto
        formato = Formato.daNome(getIntent().getStringExtra(FORMATO));
        cornice = new Cornice(this);
        cornice.formato(formato);
        radice.addView(cornice, new FrameLayout.LayoutParams(tutto, tutto));

        quote = new QuoteView(this);
        quote.ascolta(this);
        radice.addView(quote, new FrameLayout.LayoutParams(tutto, tutto));

        // In alto: chiudi e la riga che dice cosa fare
        final LinearLayout alto = new LinearLayout(this);
        alto.setOrientation(LinearLayout.HORIZONTAL);
        alto.setGravity(Gravity.TOP);
        PulsanteTondo chiudi = new PulsanteTondo(this, PulsanteTondo.CHIUDI, "Esci dal misuratore");
        alto.addView(chiudi, new LinearLayout.LayoutParams(dp(48), dp(48)));

        stato = new TextView(this);
        stato.setTextColor(Color.WHITE);
        stato.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        stato.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        stato.setGravity(Gravity.CENTER);
        stato.setPadding(dp(12), dp(8), dp(12), dp(8));
        GradientDrawable fondoStato = new GradientDrawable();
        fondoStato.setColor(0xB30B1226);
        fondoStato.setCornerRadius(dp(5));
        stato.setBackground(fondoStato);
        stato.setText("Avvio del misuratore");
        LinearLayout.LayoutParams postoStato = new LinearLayout.LayoutParams(0, quantoServe, 1f);
        postoStato.setMargins(dp(12), dp(4), dp(12), 0);
        alto.addView(stato, postoStato);
        // La torcia compare solo se la fotocamera del misuratore ha il flash; il posto resta, così la riga sta al centro
        luce = new PulsanteTondo(this, PulsanteTondo.TORCIA, "Accendi la torcia");
        luce.setVisibility(View.INVISIBLE);
        alto.addView(luce, new LinearLayout.LayoutParams(dp(48), dp(48)));
        radice.addView(alto, new FrameLayout.LayoutParams(tutto, quantoServe, Gravity.TOP));

        // Sotto la torcia: il formato della foto, con il suo menu a tendina
        tastoFormato = new PulsanteTondo(this, PulsanteTondo.FORMATO, "Formato della foto: " + Formato.ETICHETTE[formato]);
        final FrameLayout.LayoutParams postoFormato = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP | Gravity.END);
        radice.addView(tastoFormato, postoFormato);

        // Sotto il formato: lo zoom. Un tocco passa da 1× a 2× a 4×; con due dita sull'immagine si sceglie quello che si vuole
        tastoZoom = new TextView(this);
        tastoZoom.setText("1×");
        tastoZoom.setContentDescription("Zoom 1×: tocca per ingrandire");
        tastoZoom.setTextColor(Color.WHITE);
        tastoZoom.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tastoZoom.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tastoZoom.setFontFeatureSettings("tnum");
        tastoZoom.setGravity(Gravity.CENTER);
        GradientDrawable fondoZoom = new GradientDrawable();
        fondoZoom.setShape(GradientDrawable.OVAL);
        fondoZoom.setColor(new ColorStateList(new int[][] { { android.R.attr.state_pressed }, {} }, new int[] { 0xFF0B1226, 0xB30B1226 }));
        tastoZoom.setBackground(fondoZoom);
        tastoZoom.setClickable(true);
        tastoZoom.setFocusable(true);
        final FrameLayout.LayoutParams postoZoom = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP | Gravity.END);
        radice.addView(tastoZoom, postoZoom);

        // E sotto ancora: la griglia dei terzi, per tenere dritta l'inquadratura
        tastoGriglia = new PulsanteTondo(this, PulsanteTondo.GRIGLIA, "Mostra la griglia");
        final FrameLayout.LayoutParams postoGriglia = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP | Gravity.END);
        radice.addView(tastoGriglia, postoGriglia);

        // Ultimo della colonna: la calibrazione. Si gira il telefono per tutta la stanza, e il telefono impara lo spazio
        tastoCalibra = new TextView(this);
        tastoCalibra.setText("CAL");
        tastoCalibra.setContentDescription("Calibra: fai conoscere la stanza al telefono");
        tastoCalibra.setTextColor(Color.WHITE);
        tastoCalibra.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tastoCalibra.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        tastoCalibra.setGravity(Gravity.CENTER);
        GradientDrawable fondoCalibra = new GradientDrawable();
        fondoCalibra.setShape(GradientDrawable.OVAL);
        fondoCalibra.setColor(new ColorStateList(new int[][] { { android.R.attr.state_pressed }, { android.R.attr.state_selected }, {} }, new int[] { 0xFF0B1226, 0xFF2B8CCE, 0xB30B1226 }));
        tastoCalibra.setBackground(fondoCalibra);
        tastoCalibra.setClickable(true);
        tastoCalibra.setFocusable(true);
        final FrameLayout.LayoutParams postoCalibra = new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP | Gravity.END);
        radice.addView(tastoCalibra, postoCalibra);

        // In basso: annulla, fissa il punto, scatta
        final FrameLayout basso = new FrameLayout(this);
        annulla = new PulsanteTondo(this, PulsanteTondo.ANNULLA, "Annulla l'ultimo punto");
        piu = new PulsanteTondo(this, PulsanteTondo.PIU, "Fissa il punto");
        scatto = new PulsanteTondo(this, PulsanteTondo.SCATTO, "Scatta la foto con le misure");
        basso.addView(annulla, new FrameLayout.LayoutParams(dp(48), dp(48), Gravity.START | Gravity.CENTER_VERTICAL));
        basso.addView(piu, new FrameLayout.LayoutParams(dp(72), dp(72), Gravity.CENTER));
        basso.addView(scatto, new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.END | Gravity.CENTER_VERTICAL));
        radice.addView(basso, new FrameLayout.LayoutParams(tutto, quantoServe, Gravity.BOTTOM));

        // Al centro, sopra tutti: compare quando attorno al mirino si riconoscono i quattro bordi di un cartello
        forma = new TextView(this);
        forma.setText("Prendi questa forma");
        forma.setContentDescription("Prendi larghezza e altezza dai bordi riconosciuti");
        forma.setTextColor(Color.WHITE);
        forma.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        forma.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        forma.setGravity(Gravity.CENTER);
        forma.setPadding(dp(20), 0, dp(20), 0);
        GradientDrawable fondoForma = new GradientDrawable();
        fondoForma.setColor(new ColorStateList(new int[][] { { android.R.attr.state_pressed }, {} }, new int[] { 0xFF0B1226, 0xD90B1226 }));
        fondoForma.setStroke(Math.max(1, Math.round(densita)), 0xB3FFFFFF);
        fondoForma.setCornerRadius(dp(24));
        forma.setBackground(fondoForma);
        forma.setClickable(true);
        forma.setFocusable(true);
        forma.setVisibility(View.GONE);
        final FrameLayout.LayoutParams postoForma = new FrameLayout.LayoutParams(quantoServe, dp(48), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        radice.addView(forma, postoForma);

        // Dall'altra parte, sopra «annulla»: quanto è precisa la posizione in questo momento
        gps = new TextView(this);
        gps.setTextColor(Color.WHITE);
        gps.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        gps.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        gps.setPadding(dp(10), dp(6), dp(10), dp(6));
        GradientDrawable fondoGps = new GradientDrawable();
        fondoGps.setColor(0xB30B1226);
        fondoGps.setCornerRadius(dp(5));
        gps.setBackground(fondoGps);
        gps.setText("GPS in ricerca");
        gps.setVisibility(View.GONE);
        final FrameLayout.LayoutParams postoGps = new FrameLayout.LayoutParams(quantoServe, quantoServe, Gravity.BOTTOM | Gravity.START);
        radice.addView(gps, postoGps);

        annulla.setEnabled(false);
        piu.setEnabled(false);
        scatto.setEnabled(false);

        chiudi.setOnClickListener(v -> finish());
        luce.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            accendi(!torcia);
        });
        tastoFormato.setOnClickListener(v -> {
            if (inChiusura) return;
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            apriMenuFormato(v);
        });
        tastoZoom.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            float z = zoom;
            impostaZoom(z < 1.9f ? 2f : z < 3.9f ? 4f : 1f);
        });
        tastoGriglia.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            boolean si = !cornice.griglia();
            cornice.griglia(si);
            tastoGriglia.acceso(si);
            tastoGriglia.setContentDescription(si ? "Togli la griglia" : "Mostra la griglia");
        });
        tastoCalibra.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            // Un secondo tocco la interrompe
            calibra = !calibra;
            tastoCalibra.setSelected(calibra);
        });
        forma.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            chiediForma = true;
        });
        annulla.setOnClickListener(v -> chiediAnnulla = true);
        // Il punto va preso com'era un attimo prima che il dito toccasse lo schermo: si ricorda quando è successo
        piu.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) tempoGiu = e.getEventTime();
            return false;
        });
        piu.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            tempoSegna = tempoGiu;
            tempoGiu = 0;
            chiediSegna = true;
        });
        scatto.setOnClickListener(v -> {
            if (inChiusura) return;
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            chiediScatto = true;
        });

        // I comandi restano fuori dalla barra di stato, dalla tacca e dalla barra dei gesti
        ViewCompat.setOnApplyWindowInsetsListener(radice, (v, margini) -> {
            Insets b = margini.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            alto.setPadding(b.left + dp(12), b.top + dp(12), b.right + dp(12), 0);
            basso.setPadding(b.left + dp(24), 0, b.right + dp(24), b.bottom + dp(24));
            postoGps.setMargins(b.left + dp(24), 0, 0, b.bottom + dp(24) + dp(72) + dp(20));
            gps.setLayoutParams(postoGps);
            // «Prendi questa forma» sta una riga più su, al centro: non tocca il GPS
            postoForma.setMargins(b.left, 0, b.right, b.bottom + dp(24) + dp(72) + dp(12) + dp(48) + dp(12));
            forma.setLayoutParams(postoForma);
            postoFormato.setMargins(0, b.top + dp(12) + dp(48) + dp(8), b.right + dp(12), 0);
            tastoFormato.setLayoutParams(postoFormato);
            postoZoom.setMargins(0, b.top + dp(12) + 2 * (dp(48) + dp(8)), b.right + dp(12), 0);
            tastoZoom.setLayoutParams(postoZoom);
            postoGriglia.setMargins(0, b.top + dp(12) + 3 * (dp(48) + dp(8)), b.right + dp(12), 0);
            tastoGriglia.setLayoutParams(postoGriglia);
            postoCalibra.setMargins(0, b.top + dp(12) + 4 * (dp(48) + dp(8)), b.right + dp(12), 0);
            tastoCalibra.setLayoutParams(postoCalibra);
            margineAlto = b.top + dp(76);
            // Le quote restano nell'area libera, tra la riga in alto e i pulsanti in basso
            quote.margini(b.top + dp(76), b.bottom + dp(104));
            return margini;
        });

        setContentView(radice);
    }

    private int dp(float valore) {
        return Math.round(valore * densita);
    }

    /** Cambia lo zoom, tra 1× e il massimo, e lo scrive sul suo tasto. Si chiama dal filo dell'interfaccia. */
    private void impostaZoom(float z) {
        if (Float.isNaN(z)) return;
        z = Math.max(1f, Math.min(ZOOM_MASSIMO, z));
        zoom = z;
        boolean intero = Math.abs(z - Math.round(z)) < 0.05f;
        String testo = (intero ? String.valueOf(Math.round(z)) : String.format(Locale.ITALY, "%.1f", z)) + "×";
        if (testo.contentEquals(tastoZoom.getText())) return;
        tastoZoom.setText(testo);
        tastoZoom.setContentDescription("Zoom " + testo + ": tocca per cambiarlo");
    }

    @Override
    public void pizzico(float fattore) {
        impostaZoom(zoom * fattore);
    }

    /** Ogni risposta alla pagina porta con sé il formato scelto: la fotocamera semplice userà lo stesso. */
    private Intent conFormato() {
        return new Intent().putExtra(FORMATO, Formato.NOMI[formato]);
    }

    /** Menu a tendina sotto il tasto del formato: una riga per formato, con il segno su quello scelto. */
    private void apriMenuFormato(View ancora) {
        LinearLayout elenco = new LinearLayout(this);
        elenco.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable fondo = new GradientDrawable();
        fondo.setColor(0xF20B1226);
        fondo.setCornerRadius(dp(7));
        elenco.setBackground(fondo);
        elenco.setPadding(0, dp(4), 0, dp(4));
        final PopupWindow menu = new PopupWindow(elenco, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        // Con uno sfondo, anche trasparente, il menu si chiude toccando fuori
        menu.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        menu.setOutsideTouchable(true);
        for (int i = 0; i < Formato.NOMI.length; i++) {
            final int quale = i;
            boolean scelto = i == formato;
            TextView voce = new TextView(this);
            voce.setText(Formato.ETICHETTE[i]);
            voce.setContentDescription("Formato " + Formato.ETICHETTE[i] + (scelto ? ", scelto" : ""));
            voce.setTextColor(Color.WHITE);
            voce.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            voce.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            voce.setGravity(Gravity.CENTER_VERTICAL);
            voce.setPadding(dp(16), 0, dp(14), 0);
            voce.setMinWidth(dp(136));
            voce.setCompoundDrawablePadding(dp(16));
            if (scelto) voce.setCompoundDrawablesRelativeWithIntrinsicBounds(null, null, segnoScelto(), null);
            GradientDrawable premuto = new GradientDrawable();
            premuto.setColor(new ColorStateList(new int[][] { { android.R.attr.state_pressed }, {} }, new int[] { 0x33FFFFFF, Color.TRANSPARENT }));
            voce.setBackground(premuto);
            voce.setClickable(true);
            voce.setFocusable(true);
            voce.setOnClickListener(v -> {
                scegliFormato(quale);
                menu.dismiss();
            });
            elenco.addView(voce, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(48)));
        }
        menu.showAsDropDown(ancora, 0, dp(8), Gravity.END);
    }

    /** Il segno di spunta accanto al formato scelto. */
    private ShapeDrawable segnoScelto() {
        Path spunta = new Path();
        spunta.moveTo(4f, 12.5f);
        spunta.lineTo(9.5f, 18f);
        spunta.lineTo(20f, 6.5f);
        ShapeDrawable segno = new ShapeDrawable(new PathShape(spunta, 24f, 24f));
        segno.setIntrinsicWidth(dp(18));
        segno.setIntrinsicHeight(dp(18));
        Paint tratto = segno.getPaint();
        tratto.setAntiAlias(true);
        tratto.setStyle(Paint.Style.STROKE);
        tratto.setStrokeWidth(2.4f);
        tratto.setStrokeCap(Paint.Cap.ROUND);
        tratto.setStrokeJoin(Paint.Join.ROUND);
        tratto.setColor(Color.WHITE);
        return segno;
    }

    private void scegliFormato(int quale) {
        formato = quale;
        cornice.formato(quale);
        tastoFormato.setContentDescription("Formato della foto: " + Formato.ETICHETTE[quale]);
        // Chi esce senza scattare riporta comunque alla pagina il formato scelto
        if (!inChiusura) setResult(RESULT_CANCELED, conFormato());
    }

    /** Ogni secondo aggiorna la scritta della posizione: chi scatta vede quando il punto è diventato preciso. */
    private final Runnable ticGps = new Runnable() {
        @Override
        public void run() {
            Localizzatore.Punto p = Localizzatore.migliore();
            String testo;
            if (!Localizzatore.preciso(MisuraArActivity.this)) testo = "Posizione solo approssimata";
            else if (p == null) testo = "GPS in ricerca";
            else testo = "GPS ± " + Math.max(1, Math.round(p.precisione)) + " m";
            if (!testo.contentEquals(gps.getText())) gps.setText(testo);
            // Al chiuso il GPS ogni tanto dà una velocità che non c'è: ci si crede se dura tre secondi
            secondiInViaggio = Localizzatore.velocita() >= IN_VIAGGIO ? Math.min(secondiInViaggio + 1, 10) : 0;
            inMovimento = secondiInViaggio >= 3;
            gps.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        // La posizione si legge qui, mentre si misura: allo scatto il punto ha avuto il tempo di diventare preciso
        boolean conPosizione = Localizzatore.avvia(this, "misuratore");
        bussola.avvia();
        gps.setVisibility(conPosizione ? View.VISIBLE : View.GONE);
        gps.removeCallbacks(ticGps);
        if (conPosizione) gps.post(ticGps);
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            esci("L'app non ha il permesso di usare la fotocamera.");
            return;
        }
        if (sessione == null) {
            try {
                // Se mancano i servizi per la realtà aumentata, il telefono propone di installarli
                if (ArCoreApk.getInstance().requestInstall(this, !installazioneChiesta) == ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
                    installazioneChiesta = true;
                    return;
                }
                Session nuova = new Session(this);
                scegliFotocamera(nuova);
                Config scelte = new Config(nuova);
                scelte.setUpdateMode(Config.UpdateMode.LATEST_CAMERA_IMAGE);
                // La messa a fuoco è automatica. Con quella fissa, che ARCore usa se non gli si dice altro, l'inquadratura
                // restava sfocata: e da un'immagine sfocata il telefono ricava male anche le superfici.
                // Sui telefoni che non la consentono ARCore ignora la richiesta
                scelte.setFocusMode(Config.FocusMode.AUTO);
                scelte.setPlaneFindingMode(Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL);
                scelte.setLightEstimationMode(Config.LightEstimationMode.DISABLED);
                // Con la profondità il mirino poggia su qualunque oggetto, non solo su piani già riconosciuti
                boolean profonda = nuova.isDepthModeSupported(Config.DepthMode.AUTOMATIC);
                if (profonda) scelte.setDepthMode(Config.DepthMode.AUTOMATIC);
                try {
                    nuova.configure(scelte);
                } catch (RuntimeException e) {
                    // Se il telefono rifiuta la messa a fuoco automatica, si riparte con quella che sceglie lui
                    Log.w(TAG, "Messa a fuoco automatica rifiutata", e);
                    scelte.setFocusMode(Config.FocusMode.FIXED);
                    nuova.configure(scelte);
                }
                conProfondita = profonda;
                sessione = nuova;
                haTorcia = conFlash(nuova);
                luce.setVisibility(haTorcia ? View.VISIBLE : View.INVISIBLE);
            } catch (UnavailableUserDeclinedInstallationException e) {
                esci("Per misurare servono i Servizi Google Play per AR.");
                return;
            } catch (UnavailableDeviceNotCompatibleException e) {
                esci("Questo telefono non supporta la realtà aumentata.");
                return;
            } catch (Throwable e) {
                Log.e(TAG, "Sessione non creata", e);
                esci("Il misuratore AR non si è avviato.");
                return;
            }
        }
        inPrimoPiano = true;
        riprendi(0);
    }

    /**
     * Sceglie come usare la fotocamera. Se il telefono ha un sensore di profondità lo si usa: misura la distanza invece
     * di stimarla dal movimento. E tra i modi con la stessa immagine a schermo si prende quello che dà alla ricerca dei
     * cartelli l'immagine più ricca (fino a 1280 punti di lato): in una da 640 un cartello lontano è una macchiolina.
     */
    private static void scegliFotocamera(Session nuova) {
        try {
            CameraConfig attuale = nuova.getCameraConfig();
            Size normale = attuale.getTextureSize();
            long areaNormale = (long) normale.getWidth() * normale.getHeight();
            CameraConfig migliore = null;
            for (int giro = 0; giro < 2 && migliore == null; giro++) {
                CameraConfigFilter filtro = new CameraConfigFilter(nuova);
                filtro.setTargetFps(EnumSet.of(CameraConfig.TargetFps.TARGET_FPS_30));
                // Prima i modi con il sensore di profondità; se non ce ne sono, quelli come il modo che il telefono ha scelto da sé
                filtro.setDepthSensorUsage(EnumSet.of(giro == 0 ? CameraConfig.DepthSensorUsage.REQUIRE_AND_USE : attuale.getDepthSensorUsage()));
                long area = 0;
                int ricca = 0;
                for (CameraConfig c : nuova.getSupportedCameraConfigs(filtro)) {
                    if (c.getFacingDirection() != CameraConfig.FacingDirection.BACK) continue;
                    Size t = c.getTextureSize();
                    long a = (long) t.getWidth() * t.getHeight();
                    // L'immagine a schermo non deve diventare più povera di quella normale: la foto è ciò che resta del censimento
                    if (a < areaNormale) continue;
                    Size i = c.getImageSize();
                    int lato = Math.max(i.getWidth(), i.getHeight());
                    int voto = lato <= 1280 ? lato : 1;
                    if (a > area || (a == area && voto > ricca)) {
                        area = a;
                        ricca = voto;
                        migliore = c;
                    }
                }
            }
            if (migliore != null) nuova.setCameraConfig(migliore);
        } catch (Throwable e) {
            Log.w(TAG, "Modo della fotocamera non impostato", e);
        }
    }

    /** Vero se la fotocamera che il misuratore sta usando ha il flash. */
    private boolean conFlash(Session s) {
        try {
            CameraManager fotocamere = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
            Boolean flash = fotocamere.getCameraCharacteristics(s.getCameraConfig().getCameraId()).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
            return flash != null && flash;
        } catch (Throwable e) {
            Log.w(TAG, "Flash non verificato", e);
            return false;
        }
    }

    /** Accende o spegne la torcia: con poca luce il telefono segue male lo spazio e il mirino trema. */
    private void accendi(boolean si) {
        torcia = si;
        luce.acceso(si);
        luce.setContentDescription(si ? "Spegni la torcia" : "Accendi la torcia");
        // La sessione si tocca tra un fotogramma e l'altro, nel filo del disegno
        superficie.queueEvent(this::applicaTorcia);
    }

    private void applicaTorcia() {
        Session s = sessione;
        if (s == null || !sessioneAttiva || inChiusura) return;
        if (!impostaTorcia(s, torcia) && torcia) {
            torcia = false;
            runOnUiThread(() -> {
                luce.acceso(false);
                luce.setContentDescription("Accendi la torcia");
            });
        }
    }

    private static boolean impostaTorcia(Session s, boolean accesa) {
        try {
            Config scelte = s.getConfig();
            scelte.setFlashMode(accesa ? Config.FlashMode.TORCH : Config.FlashMode.OFF);
            s.configure(scelte);
            return true;
        } catch (Throwable e) {
            Log.w(TAG, "Torcia non impostata", e);
            return false;
        }
    }

    /** La pagina dell'app lascia la fotocamera un istante dopo: se è ancora occupata si riprova per un paio di secondi. */
    private void riprendi(final int tentativo) {
        Session s = sessione;
        if (!inPrimoPiano || s == null || inChiusura) return;
        try {
            s.resume();
        } catch (CameraNotAvailableException e) {
            if (tentativo < 16) {
                superficie.postDelayed(() -> riprendi(tentativo + 1), 250);
                return;
            }
            esci("La fotocamera è occupata da un'altra app.");
            return;
        } catch (Throwable e) {
            Log.e(TAG, "Sessione non ripresa", e);
            esci("Il misuratore AR non si è avviato.");
            return;
        }
        geometriaCambiata = true;
        sessioneAttiva = true;
        if (!superficieAttiva) {
            superficieAttiva = true;
            superficie.onResume();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        gps.removeCallbacks(ticGps);
        Localizzatore.ferma("misuratore");
        bussola.ferma();
        inPrimoPiano = false;
        sessioneAttiva = false;
        scongela = true;
        // Un punto rimasto in mano torna dov'era
        superficie.queueEvent(() -> comandi.add(new Comando(Comando.LASCIATO, 0, 0f, 0f, true, 0L)));
        if (superficieAttiva) {
            superficieAttiva = false;
            superficie.onPause();
        }
        Session s = sessione;
        if (s != null) {
            // Uscendo la torcia si spegne, e al ritorno non si riaccende da sola
            if (torcia) {
                torcia = false;
                luce.acceso(false);
                luce.setContentDescription("Accendi la torcia");
                impostaTorcia(s, false);
            }
            s.pause();
        }
    }

    @Override
    protected void onDestroy() {
        // La chiusura può durare qualche secondo: non deve fermare la pagina che torna in primo piano.
        // La sessione è già in pausa e il filo del disegno è fermo, quindi nessuno la sta usando.
        final Session s = sessione;
        sessione = null;
        if (s != null) new Thread(s::close, "chiusura-ar").start();
        cercatore.shutdownNow();
        super.onDestroy();
    }

    private void esci(String errore) {
        inChiusura = true;
        setResult(RESULT_CANCELED, conFormato().putExtra(ERRORE, errore));
        finish();
    }

    // ---- Dito che sposta un punto: arriva dal filo dell'interfaccia, si esegue nel fotogramma successivo ----

    @Override
    public void preso(final int numero, final float x, final float y) {
        superficie.queueEvent(() -> comandi.add(new Comando(Comando.PRESO, numero, x, y, false, 0L)));
    }

    @Override
    public void mosso(final float x, final float y) {
        superficie.queueEvent(() -> comandi.add(new Comando(Comando.MOSSO, 0, x, y, false, 0L)));
    }

    @Override
    public void lasciato(final boolean annullato, final long quando) {
        superficie.queueEvent(() -> comandi.add(new Comando(Comando.LASCIATO, 0, 0f, 0f, annullato, quando)));
    }

    // ---- Disegno ----

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES20.glClearColor(0f, 0f, 0f, 1f);

        int[] nomi = new int[1];
        GLES20.glGenTextures(1, nomi, 0);
        trama = nomi[0];
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, trama);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);

        programma = collega(VERTICI, FRAMMENTI);
        postoPosizione = GLES20.glGetAttribLocation(programma, "a_Posizione");
        postoTrama = GLES20.glGetAttribLocation(programma, "a_Trama");
        postoCamera = GLES20.glGetUniformLocation(programma, "u_Camera");

        programmaLente = collega(VERTICI_LENTE, FRAMMENTI_LENTE);
        postoPosizioneLente = GLES20.glGetAttribLocation(programmaLente, "a_Posizione");
        postoTramaLente = GLES20.glGetAttribLocation(programmaLente, "a_Trama");
        postoLocaleLente = GLES20.glGetAttribLocation(programmaLente, "a_Locale");
        postoCameraLente = GLES20.glGetUniformLocation(programmaLente, "u_Camera");
        postoPuntoLente = GLES20.glGetUniformLocation(programmaLente, "u_Punto");

        quadro = otto();
        quadro.put(new float[] { -1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f });
        quadro.position(0);
        quadroTrama = otto();
        quadroVero = otto();
        lenteQuadro = otto();
        lenteTrama = otto();
        lenteLocale = otto();
        lenteLocale.put(new float[] { -1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f });
        lenteLocale.position(0);
        tramaPronta = false;
        geometriaCambiata = true;
    }

    private static FloatBuffer otto() {
        return ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
    }

    private static int collega(String vertici, String frammenti) {
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, compila(GLES20.GL_VERTEX_SHADER, vertici));
        GLES20.glAttachShader(p, compila(GLES20.GL_FRAGMENT_SHADER, frammenti));
        GLES20.glLinkProgram(p);
        int[] esito = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, esito, 0);
        if (esito[0] == 0) Log.e(TAG, "Programma di disegno non collegato: " + GLES20.glGetProgramInfoLog(p));
        return p;
    }

    private static int compila(int tipo, String sorgente) {
        int ombra = GLES20.glCreateShader(tipo);
        GLES20.glShaderSource(ombra, sorgente);
        GLES20.glCompileShader(ombra);
        int[] esito = new int[1];
        GLES20.glGetShaderiv(ombra, GLES20.GL_COMPILE_STATUS, esito, 0);
        if (esito[0] == 0) Log.e(TAG, "Programma di disegno non compilato: " + GLES20.glGetShaderInfoLog(ombra));
        return ombra;
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int w, int h) {
        GLES20.glViewport(0, 0, w, h);
        larghezza = Math.max(1, w);
        altezza = Math.max(1, h);
        geometriaCambiata = true;
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        Session s = sessione;
        if (s == null || inChiusura || !sessioneAttiva) return;
        try {
            if (geometriaCambiata) {
                geometriaCambiata = false;
                s.setDisplayGeometry(rotazione(), larghezza, altezza);
            }
            s.setCameraTextureName(trama);
            float z = zoom;
            if (z != zoomDisegno) {
                zoomDisegno = z;
                tramaPronta = false;
            }
            // Con un punto in mano l'immagine resta ferma: si continua a lavorare sul fotogramma di prima
            if (scongela) {
                scongela = false;
                fotogrammaFermo = null;
            }
            gelo = spostato != null && fotogrammaFermo != null;
            Frame fotogramma = gelo ? fotogrammaFermo : s.update();
            fotogrammaFermo = fotogramma;
            if (fotogramma.hasDisplayGeometryChanged() || !tramaPronta) {
                // Con lo zoom si disegna, a tutto schermo, solo il centro dell'immagine: un pezzo tanto più piccolo quanto più si ingrandisce
                float q = 1f / zoomDisegno;
                quadroVero.position(0);
                quadroVero.put(-q).put(-q).put(q).put(-q).put(-q).put(q).put(q).put(q);
                quadroVero.position(0);
                quadroTrama.position(0);
                fotogramma.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, quadroVero, Coordinates2d.TEXTURE_NORMALIZED, quadroTrama);
                tramaPronta = true;
            }
            if (fotogramma.getTimestamp() == 0) {
                erroriDiFila = 0;
                return;
            }
            disegnaCamera();

            // Lo schermo si ridisegna più spesso di quanto la fotocamera dia immagini: i conti si rifanno solo su un'immagine nuova
            long tempo = fotogramma.getTimestamp();
            // Sul fermo immagine il fotogramma è lo stesso, ma il dito si muove: i conti si rifanno comunque
            boolean nuovo = gelo || tempo != ultimoTempo || ultimaScena == null;
            if (nuovo) {
                if (tempo != ultimoTempo) fotoChiesta = false;
                ultimoTempo = tempo;
                fotogrammaInCorso = fotogramma;
                ultimaScena = calcola(fotogramma);
                quote.mostra(ultimaScena);
                aggiornaComandi(ultimaScena);
            }
            Scena scena = ultimaScena;

            if (chiediScatto && nuovo) {
                chiediScatto = false;
                if (puoScattare(scena)) {
                    cattura(scena);
                    return;
                }
            }
            // La lente si disegna per ultima, dopo l'eventuale scatto: nella foto non deve entrare
            if (scena.sposta) disegnaLente(fotogramma);
            erroriDiFila = 0;
        } catch (CameraNotAvailableException e) {
            Log.e(TAG, "Fotocamera persa", e);
            chiudiPerErrore("La fotocamera non è più disponibile.");
        } catch (Throwable e) {
            Log.e(TAG, "Fotogramma saltato", e);
            // Un errore che si ripete a ogni fotogramma lascerebbe lo schermo nero senza uscita
            if (++erroriDiFila >= 45) chiudiPerErrore("Il misuratore AR si è fermato.");
        }
    }

    private void chiudiPerErrore(final String messaggio) {
        if (inChiusura) return;
        inChiusura = true;
        runOnUiThread(() -> esci(messaggio));
    }

    private int rotazione() {
        Display schermo = Build.VERSION.SDK_INT >= 30 ? getDisplay() : getWindowManager().getDefaultDisplay();
        return schermo == null ? 0 : schermo.getRotation();
    }

    private void disegnaCamera() {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glDepthMask(false);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, trama);
        GLES20.glUseProgram(programma);
        GLES20.glUniform1i(postoCamera, 0);
        quadro.position(0);
        quadroTrama.position(0);
        GLES20.glVertexAttribPointer(postoPosizione, 2, GLES20.GL_FLOAT, false, 0, quadro);
        GLES20.glVertexAttribPointer(postoTrama, 2, GLES20.GL_FLOAT, false, 0, quadroTrama);
        GLES20.glEnableVertexAttribArray(postoPosizione);
        GLES20.glEnableVertexAttribArray(postoTrama);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(postoPosizione);
        GLES20.glDisableVertexAttribArray(postoTrama);
        GLES20.glDepthMask(true);
    }

    /**
     * Lente: mentre il dito sposta un punto, il dito stesso lo copre. Sopra il dito si ridisegna, ingrandito,
     * il pezzo di immagine attorno al punto, così lo si appoggia con precisione.
     */
    private void disegnaLente(Frame fotogramma) {
        float r = lenteR;
        if (!(r > 0f)) return;
        float lx = lenteX;
        float ly = lenteY;

        // Dove sta il cerchio sullo schermo, nelle coordinate del disegno (y verso l'alto)
        float cx = lx / larghezza * 2f - 1f;
        float cy = 1f - ly / altezza * 2f;
        float rx = r / larghezza * 2f;
        float ry = r / altezza * 2f;
        lenteQuadro.position(0);
        lenteQuadro.put(cx - rx).put(cy - ry).put(cx + rx).put(cy - ry).put(cx - rx).put(cy + ry).put(cx + rx).put(cy + ry);
        lenteQuadro.position(0);

        // Il pezzo di immagine da mostrare: attorno al punto, più piccolo del cerchio quanto è l'ingrandimento.
        // È ARCore a dire a quale parte dell'immagine della fotocamera corrisponde ogni angolo.
        float sx = bersaglioX / larghezza * 2f - 1f;
        float sy = 1f - bersaglioY / altezza * 2f;
        float qx = rx / INGRANDIMENTO;
        float qy = ry / INGRANDIMENTO;
        lenteDa[0] = sx - qx;
        lenteDa[1] = sy - qy;
        lenteDa[2] = sx + qx;
        lenteDa[3] = sy - qy;
        lenteDa[4] = sx - qx;
        lenteDa[5] = sy + qy;
        lenteDa[6] = sx + qx;
        lenteDa[7] = sy + qy;
        senzaZoom(lenteDa);
        fotogramma.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, lenteDa, Coordinates2d.TEXTURE_NORMALIZED, lenteA);
        lenteTrama.position(0);
        lenteTrama.put(lenteA);
        lenteTrama.position(0);
        lenteLocale.position(0);

        GLES20.glDisable(GLES20.GL_DEPTH_TEST);
        GLES20.glDisable(GLES20.GL_BLEND);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, trama);
        GLES20.glUseProgram(programmaLente);
        GLES20.glUniform1i(postoCameraLente, 0);
        GLES20.glUniform1f(postoPuntoLente, densita / r);
        GLES20.glVertexAttribPointer(postoPosizioneLente, 2, GLES20.GL_FLOAT, false, 0, lenteQuadro);
        GLES20.glVertexAttribPointer(postoTramaLente, 2, GLES20.GL_FLOAT, false, 0, lenteTrama);
        GLES20.glVertexAttribPointer(postoLocaleLente, 2, GLES20.GL_FLOAT, false, 0, lenteLocale);
        GLES20.glEnableVertexAttribArray(postoPosizioneLente);
        GLES20.glEnableVertexAttribArray(postoTramaLente);
        GLES20.glEnableVertexAttribArray(postoLocaleLente);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        GLES20.glDisableVertexAttribArray(postoPosizioneLente);
        GLES20.glDisableVertexAttribArray(postoTramaLente);
        GLES20.glDisableVertexAttribArray(postoLocaleLente);
    }

    /**
     * Porta punti dello schermo ingrandito (nelle coordinate del disegno, da -1 a 1) a dove stanno nell'immagine intera
     * della fotocamera: è lì che il telefono li vuole quando gli si chiede a quale parte dell'immagine corrispondono.
     */
    private void senzaZoom(float[] punti) {
        float z = zoomDisegno;
        if (z == 1f) return;
        for (int i = 0; i < punti.length; i++) punti[i] /= z;
    }

    /** Lo stesso per una coordinata in punti dello schermo: lo zoom ingrandisce attorno al centro. */
    private float vero(float v, float lato) {
        return lato / 2f + (v - lato / 2f) / zoomDisegno;
    }

    private static float limita(float v, float minimo, float massimo) {
        return massimo < minimo ? minimo : Math.max(minimo, Math.min(massimo, v));
    }

    /**
     * Decide dove sta la lente: sopra il dito; se in alto non c'è posto, di fianco.
     * Lo stesso posto vale per il disegno e per la vista delle quote, che lì deve lasciare un buco.
     */
    private void postoLente() {
        float r = RAGGIO_LENTE * densita;
        float bordo = 8f * densita;
        float lx = ditoX;
        float ly = ditoY - 2.2f * r;
        if (ly - r < margineAlto) {
            ly = ditoY;
            lx = ditoX + (ditoX < larghezza / 2f ? 2.4f * r : -2.4f * r);
        }
        lenteX = limita(lx, r + bordo, larghezza - r - bordo);
        lenteY = limita(ly, r + bordo, altezza - r - bordo);
        lenteR = r;
    }

    // ---- Geometria ----

    /** Porta un punto dello spazio sullo schermo. Falso se sta dietro al telefono. */
    private boolean proietta(float[] p, float[] fuori) {
        float x = vp[0] * p[0] + vp[4] * p[1] + vp[8] * p[2] + vp[12];
        float y = vp[1] * p[0] + vp[5] * p[1] + vp[9] * p[2] + vp[13];
        float w = vp[3] * p[0] + vp[7] * p[1] + vp[11] * p[2] + vp[15];
        if (w <= 0.001f) return false;
        fuori[0] = (x / w * 0.5f + 0.5f) * larghezza;
        fuori[1] = (1f - (y / w * 0.5f + 0.5f)) * altezza;
        return true;
    }

    private void ritaglio(float[] p, float[] fuori) {
        fuori[0] = vp[0] * p[0] + vp[4] * p[1] + vp[8] * p[2] + vp[12];
        fuori[1] = vp[1] * p[0] + vp[5] * p[1] + vp[9] * p[2] + vp[13];
        fuori[2] = vp[3] * p[0] + vp[7] * p[1] + vp[11] * p[2] + vp[15];
    }

    /**
     * Porta sullo schermo la linea tra due punti. Se uno dei due è dietro al telefono, come capita con le
     * misure lunghe viste da vicino, la linea viene tagliata dove esce dalla vista invece di sparire.
     * Restituisce 0 se non si vede; altrimenti Scena.LINEA, più VERO_A e VERO_B per gli estremi che sono quelli veri.
     */
    private int proiettaLinea(float[] a, float[] b, float[] fuori) {
        final float soglia = 0.05f;
        ritaglio(a, ca);
        ritaglio(b, cb);
        boolean veroA = ca[2] >= soglia;
        boolean veroB = cb[2] >= soglia;
        if (!veroA && !veroB) return 0;
        if (!veroA) taglia(ca, cb, soglia);
        if (!veroB) taglia(cb, ca, soglia);
        fuori[0] = (ca[0] / ca[2] * 0.5f + 0.5f) * larghezza;
        fuori[1] = (1f - (ca[1] / ca[2] * 0.5f + 0.5f)) * altezza;
        fuori[2] = (cb[0] / cb[2] * 0.5f + 0.5f) * larghezza;
        fuori[3] = (1f - (cb[1] / cb[2] * 0.5f + 0.5f)) * altezza;
        for (float v : fuori) if (Float.isNaN(v) || Float.isInfinite(v)) return 0;
        return Scena.LINEA | (veroA ? Scena.VERO_A : 0) | (veroB ? Scena.VERO_B : 0);
    }

    /** Sposta `dietro` lungo la linea verso `davanti`, fino al punto in cui la linea entra nella vista. */
    private static void taglia(float[] dietro, float[] davanti, float soglia) {
        float t = (soglia - dietro[2]) / (davanti[2] - dietro[2]);
        dietro[0] += (davanti[0] - dietro[0]) * t;
        dietro[1] += (davanti[1] - dietro[1]) * t;
        dietro[2] = soglia;
    }

    private static float distanza(float[] a, float[] b) {
        float dx = a[0] - b[0];
        float dy = a[1] - b[1];
        float dz = a[2] - b[2];
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static boolean finito(float[] v) {
        for (float x : v) if (Float.isNaN(x) || Float.isInfinite(x)) return false;
        return true;
    }

    private String motivo(TrackingFailureReason ragione) {
        switch (ragione) {
            case INSUFFICIENT_LIGHT:
                if (haTorcia && !torcia) return "C'è poca luce: accendi la torcia, in alto a destra";
                return "C'è poca luce: sposta il telefono verso una zona più illuminata";
            case EXCESSIVE_MOTION:
                return "Muovi il telefono più piano";
            case INSUFFICIENT_FEATURES:
                return "Inquadra una superficie con più dettagli";
            case CAMERA_UNAVAILABLE:
                return "La fotocamera è occupata da un'altra app";
            default:
                return null;
        }
    }

    /**
     * Sceglie su che cosa poggia il punto dello schermo (x, y), tra tutto quello che il telefono trova lungo la linea di mira.
     * Un piano riconosciuto è la base più stabile: si usa lui, a meno che la profondità non dica che davanti c'è un oggetto.
     * La profondità serve anche a confermare un piano oltre il contorno che il telefono ne ha visto.
     * I punti caratteristici si usano solo se non c'è altro e solo se cadono davvero sotto (x, y).
     * Dove c'è solo la profondità, o non c'è niente, si guarda anche tutto attorno al punto: vedi Bordo.
     */
    private boolean scegli(Frame fotogramma, List<HitResult> colpi, float x, float y, Colpo c, FiltroDistanza filtro, int[] diFila, int[] suBordo) {
        HitResult piano = null;
        HitResult largo = null;
        HitResult profondo = null;
        HitResult punto = null;
        HitResult nudo = null;
        for (HitResult h : colpi) {
            float d = h.getDistance();
            if (!(d > PIU_VICINO && d < PIU_LONTANO)) continue;
            Trackable cosa = h.getTrackable();
            if (cosa instanceof Plane) {
                Plane pl = (Plane) cosa;
                if (pl.getTrackingState() != TrackingState.TRACKING || pl.getSubsumedBy() != null) continue;
                Pose posa = h.getHitPose();
                // Un piano visto da dietro non è una superficie su cui appoggiarsi
                posa.getTransformedAxis(1, 1f, mondo, 0);
                float davanti = (occhio[0] - posa.tx()) * mondo[0] + (occhio[1] - posa.ty()) * mondo[1] + (occhio[2] - posa.tz()) * mondo[2];
                if (davanti <= 0f) continue;
                if (pl.isPoseInPolygon(posa)) {
                    if (piano == null) piano = h;
                } else if (largo == null && pl.isPoseInExtents(posa)) {
                    largo = h;
                }
            } else if (cosa instanceof DepthPoint) {
                if (profondo == null) profondo = h;
            } else if (cosa instanceof Point) {
                boolean orientato = ((Point) cosa).getOrientationMode() == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL;
                if (orientato ? punto == null : nudo == null) {
                    // Il telefono propone anche punti a un dito di distanza dalla mira: quelli non valgono
                    Pose posa = h.getHitPose();
                    locale[0] = posa.tx();
                    locale[1] = posa.ty();
                    locale[2] = posa.tz();
                    if (proietta(locale, r2) && Math.hypot(r2[0] - x, r2[1] - y) <= 10f * densita) {
                        if (orientato) punto = h;
                        else nudo = h;
                    }
                }
            }
        }

        HitResult scelto;
        int tipo;
        HitResult base = piano != null ? piano : largo;
        if (base == null || profondo == null) diFila[0] = 0;
        if (base != null && profondo != null) {
            float db = base.getDistance();
            // Di quanto la profondità è più vicina del piano: se è positiva, davanti al piano c'è qualcosa
            float piuVicina = db - profondo.getDistance();
            float netto = Math.max(0.025f, 0.035f * db);
            // Un oggetto basso posato sul piano sporge di poco, e di poco trema anche la profondità:
            // a una differenza piccola si crede solo se dura tre fotogrammi di seguito
            if (piuVicina > Math.max(0.012f, 0.025f * db)) {
                if (diFila[0] < 100) diFila[0]++;
            } else {
                diFila[0] = 0;
            }
            if (piuVicina > netto || diFila[0] >= 3) {
                // Davanti al piano c'è un oggetto
                scelto = profondo;
                tipo = SU_PROFONDITA;
            } else if (piano != null || piuVicina >= -netto) {
                // La profondità conferma il piano: vale anche oltre il contorno che il telefono ne ha visto
                scelto = base;
                tipo = SU_PIANO;
            } else {
                // Oltre il contorno il piano non continua davvero
                scelto = profondo;
                tipo = SU_PROFONDITA;
            }
        } else if (piano != null) {
            scelto = piano;
            tipo = SU_PIANO;
        } else if (profondo != null) {
            scelto = profondo;
            tipo = SU_PROFONDITA;
        } else if (largo != null) {
            scelto = largo;
            tipo = SU_PIANO_LARGO;
        } else if (punto != null) {
            scelto = punto;
            tipo = SU_PUNTO;
        } else if (nudo != null) {
            // Un punto caratteristico di cui il telefono non sa l'orientamento: meglio di niente, e resta segnato come incerto
            scelto = nudo;
            tipo = SU_PUNTO;
        } else {
            scelto = null;
            tipo = 0;
        }

        boolean conMira = Mira.direzione(vista, proiezione, x, y, larghezza, altezza, versoMira);
        int attorno = Bordo.NIENTE;
        if (conMira && (scelto == null || tipo == SU_PROFONDITA)) {
            attorno = guardaAttorno(fotogramma, x, y, scelto != null ? scelto.getDistance() : 0f);
        }
        if (attorno == Bordo.ACCANTO) {
            if (suBordo[0] < 100) suBordo[0]++;
        } else {
            suBordo[0] = 0;
        }
        // Che il punto sia sul bordo di un oggetto si crede dal secondo fotogramma di seguito
        boolean sulBordo = attorno == Bordo.ACCANTO && suBordo[0] >= 2;
        if (scelto == null && !sulBordo) return false;

        float d;
        // Com'è girata la superficie si sa davvero solo su un piano riconosciuto o dove la profondità attorno è pulita
        boolean orientato = true;
        if (sulBordo) {
            // Sul bordo di un oggetto la profondità è sfumata verso quello che gli sta dietro, e contro il cielo non c'è:
            // il punto va sulla superficie dell'oggetto, prolungata fin lì
            System.arraycopy(normaleBordo, 0, c.n, 0, 3);
            Bordo.quaternione(c.n, c.q);
            c.tipo = SU_PROFONDITA;
            c.piano = null;
            d = distanzaBordo;
        } else {
            Pose posa = scelto.getHitPose();
            c.p[0] = posa.tx();
            c.p[1] = posa.ty();
            c.p[2] = posa.tz();
            posa.getRotationQuaternion(c.q, 0);
            posa.getTransformedAxis(1, 1f, c.n, 0);
            c.tipo = tipo;
            c.piano = scelto.getTrackable() instanceof Plane ? (Plane) scelto.getTrackable() : null;

            versoPunto[0] = c.p[0] - occhio[0];
            versoPunto[1] = c.p[1] - occhio[1];
            versoPunto[2] = c.p[2] - occhio[2];
            if (conMira) {
                if (attorno == Bordo.SOPRA) {
                    // Com'è girata la superficie si ricava meglio da tutta la profondità attorno che dal solo punto
                    System.arraycopy(normaleBordo, 0, c.n, 0, 3);
                    Bordo.quaternione(c.n, c.q);
                }
                // Il punto che il telefono restituisce non cade esattamente sotto (x, y), e mentre il telefono si muove
                // se ne allontana: disegnato così com'è, il cerchio del mirino balla attorno al puntino e il punto fissato
                // finisce di fianco alla mira. Lo si riporta sulla linea di mira, sulla superficie trovata lì.
                d = Mira.distanza(versoPunto, c.n, versoMira, c.piano != null);
            } else {
                d = (float) Math.sqrt(versoPunto[0] * versoPunto[0] + versoPunto[1] * versoPunto[1] + versoPunto[2] * versoPunto[2]);
                if (d > 0.01f) {
                    versoMira[0] = versoPunto[0] / d;
                    versoMira[1] = versoPunto[1] / d;
                    versoMira[2] = versoPunto[2] / d;
                }
            }
            orientato = c.piano != null || attorno == Bordo.SOPRA;
            if (!orientato && d > 0.01f) {
                // L'orientamento che il telefono dà a un punto solo (dalla profondità, o da un punto caratteristico)
                // cambia a caso da un fotogramma all'altro: il cerchio del mirino si schiacciava da tutte le parti
                // su una superficie vista di fronte. Dove non lo si sa, la superficie si prende rivolta al telefono
                c.n[0] = -versoMira[0];
                c.n[1] = -versoMira[1];
                c.n[2] = -versoMira[2];
                Bordo.quaternione(c.n, c.q);
            }
        }
        if (!(d > 0.01f)) return false;
        if (c.piano == null) {
            // La profondità trema da un fotogramma all'altro: la distanza si filtra
            d = filtro.passa(d);
        } else {
            filtro.azzera();
        }
        c.p[0] = occhio[0] + versoMira[0] * d;
        c.p[1] = occhio[1] + versoMira[1] * d;
        c.p[2] = occhio[2] + versoMira[2] * d;
        c.distanza = d;
        c.coseno = Math.abs(versoMira[0] * c.n[0] + versoMira[1] * c.n[1] + versoMira[2] * c.n[2]);
        return finito(c.p) && finito(c.q) && finito(c.n);
    }

    /**
     * Legge la profondità in una griglia di nodi attorno al punto dello schermo (x, y) e dice su quale superficie sta:
     * vedi Bordo. La linea di mira del punto dev'essere già in versoMira. Quando la risposta non è NIENTE lascia in
     * distanzaBordo la distanza della superficie lungo la linea di mira e in normaleBordo com'è girata.
     *
     * @param colpo distanza del punto che il telefono dà sotto (x, y), zero se non ne dà
     */
    private int guardaAttorno(Frame fotogramma, float x, float y, float colpo) {
        if (!conProfondita) return Bordo.NIENTE;
        float passo;
        try (Image immagine = fotogramma.acquireDepthImage16Bits()) {
            int largo = immagine.getWidth();
            int alto = immagine.getHeight();
            Image.Plane strato = immagine.getPlanes()[0];
            ByteBuffer dati = strato.getBuffer().order(ByteOrder.nativeOrder());
            int perRiga = strato.getRowStride();
            int perPunto = strato.getPixelStride();
            int limite = dati.limit();
            // Quanti punti dell'immagine di profondità stanno in un pixel dello schermo
            scalaDa[0] = x / larghezza * 2f - 1f;
            scalaDa[1] = 1f - y / altezza * 2f;
            scalaDa[2] = (x + 100f) / larghezza * 2f - 1f;
            scalaDa[3] = scalaDa[1];
            senzaZoom(scalaDa);
            fotogramma.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, scalaDa, Coordinates2d.TEXTURE_NORMALIZED, scalaA);
            float fitti = (float) Math.hypot((scalaA[2] - scalaA[0]) * largo, (scalaA[3] - scalaA[1]) * alto) / 100f;
            if (!(fitti > 1e-4f)) return Bordo.NIENTE;
            // Un nodo ogni punto e mezzo dell'immagine di profondità, e comunque non più fitti di 7 dp
            passo = Math.max(1.5f / fitti, 7f * densita);
            int meta = Bordo.LATO / 2;
            for (int k = 0; k < Bordo.NODI; k++) {
                grigliaDa[k * 2] = (x + (k % Bordo.LATO - meta) * passo) / larghezza * 2f - 1f;
                grigliaDa[k * 2 + 1] = 1f - (y + (k / Bordo.LATO - meta) * passo) / altezza * 2f;
            }
            senzaZoom(grigliaDa);
            fotogramma.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, grigliaDa, Coordinates2d.TEXTURE_NORMALIZED, grigliaA);
            for (int k = 0; k < Bordo.NODI; k++) {
                inversi[k] = 0f;
                float u = grigliaA[k * 2];
                float v = grigliaA[k * 2 + 1];
                if (!(u >= 0f && u < 1f && v >= 0f && v < 1f)) continue;
                int posto = (int) (v * alto) * perRiga + (int) (u * largo) * perPunto;
                if (posto < 0 || posto + 2 > limite) continue;
                // Millimetri dal piano della fotocamera; zero dove il telefono non sa
                int millimetri = dati.getShort(posto) & 0xFFFF;
                if (millimetri > PIU_VICINO * 1000f && millimetri < PIU_LONTANO * 1000f) inversi[k] = 1000f / millimetri;
            }
        } catch (Throwable e) {
            // La profondità non è ancora pronta, o questo fotogramma non ce l'ha
            return Bordo.NIENTE;
        }
        // Verso dove guarda la fotocamera: la profondità è misurata lungo questa direzione
        avanti[0] = -vista[2];
        avanti[1] = -vista[6];
        avanti[2] = -vista[10];
        float centro = inversi[Bordo.NODI / 2];
        int esito = bordo.guarda(inversi, centro, pianoBordo);
        if (esito == Bordo.SOPRA && colpo > 0f) {
            // Su una superficie pulita la profondità letta qui deve coincidere con quella che il telefono dà sotto il punto.
            // Se non coincide, su questo telefono l'immagine di profondità non si legge come ci si aspetta, e non la si usa
            float letta = Bordo.distanza(centro, versoMira, avanti);
            if (Math.abs(letta - colpo) <= Math.max(0.03f, 0.05f * colpo)) {
                if (fiducia < 40) fiducia++;
            } else {
                fiducia = Math.max(0, fiducia - 4);
            }
        }
        if (esito == Bordo.NIENTE || fiducia < 8) return Bordo.NIENTE;
        distanzaBordo = Bordo.distanza(pianoBordo[2], versoMira, avanti);
        if (!(distanzaBordo > PIU_VICINO && distanzaBordo < PIU_LONTANO)) return Bordo.NIENTE;
        if (!(Mira.direzione(vista, proiezione, x + 2f * passo, y, larghezza, altezza, miraDestra)
                && Mira.direzione(vista, proiezione, x, y + 2f * passo, larghezza, altezza, miraSotto)
                && Bordo.normale(pianoBordo, versoMira, miraDestra, miraSotto, avanti, normaleBordo))) {
            // Su una superficie pulita da qui serve solo l'orientamento; su un bordo, se manca, la si prende rivolta al telefono
            if (esito == Bordo.SOPRA) return Bordo.NIENTE;
            normaleBordo[0] = -versoMira[0];
            normaleBordo[1] = -versoMira[1];
            normaleBordo[2] = -versoMira[2];
        }
        return esito;
    }

    /** Punto già fissato a cui agganciarsi: vicino sullo schermo e anche nello spazio, così non si prende un punto che sta dietro. */
    private Punto3 cercaVicino(float x, float y, Colpo c, Punto3 escluso) {
        Punto3 scelto = null;
        float migliore = AGGANCIO * densita;
        float nelloSpazio = Math.max(0.03f, 0.05f * c.distanza);
        for (Punto3[] coppia : segmenti) {
            for (Punto3 q : coppia) {
                if (q == escluso || q == spostato) continue;
                if (escluso != null && collegati(q, escluso)) continue;
                if (distanza(q.p, c.p) > nelloSpazio || !proietta(q.p, r2)) continue;
                float lontano = (float) Math.hypot(r2[0] - x, r2[1] - y);
                if (lontano < migliore) {
                    migliore = lontano;
                    scelto = q;
                }
            }
        }
        return scelto;
    }

    /** Vero se i due punti sono gli estremi della stessa misura. */
    private boolean collegati(Punto3 a, Punto3 b) {
        for (Punto3[] coppia : segmenti) if ((coppia[0] == a && coppia[1] == b) || (coppia[0] == b && coppia[1] == a)) return true;
        return false;
    }

    private boolean esiste(Punto3 punto) {
        if (punto == null) return false;
        if (punto == aperto) return true;
        for (Punto3[] coppia : segmenti) if (coppia[0] == punto || coppia[1] == punto) return true;
        return false;
    }

    private Punto3 trova(int numero) {
        if (aperto != null && aperto.numero == numero) return aperto;
        for (Punto3[] coppia : segmenti) for (Punto3 q : coppia) if (q.numero == numero) return q;
        return null;
    }

    /** Fissa nello spazio una posa: legata al piano se c'è, così segue il piano mentre il telefono lo affina. */
    private Anchor ancora(float[] p, float[] q, Plane piano) {
        Session s = sessione;
        if (s == null) return null;
        Pose posa = new Pose(p, q);
        if (piano != null) {
            try {
                if (piano.getTrackingState() == TrackingState.TRACKING) return piano.createAnchor(posa);
            } catch (Throwable e) {
                Log.w(TAG, "Ancora sul piano non creata", e);
            }
        }
        try {
            return s.createAnchor(posa);
        } catch (Throwable e) {
            Log.w(TAG, "Ancora non creata", e);
            return null;
        }
    }

    /**
     * Cerchio disteso sulla superficie, grande più o meno uguale a ogni distanza, disegnato attorno al punto dello schermo (sx, sy).
     * L'orientamento della superficie è addolcito nel tempo, così il cerchio non si schiaccia e si raddrizza di continuo.
     */
    private void cerchioSu(Colpo c, Scena s, Mira.Liscio liscio, long adesso, float sx, float sy) {
        liscio.passa(c.n, adesso);
        float raggio = Math.max(0.012f, c.distanza * 0.03f);
        Mira.cerchio(c.p, liscio.n, raggio, LATI_ANELLO, giro);
        float[] anello = new float[LATI_ANELLO * 2];
        for (int i = 0; i < LATI_ANELLO; i++) {
            mondo[0] = giro[i * 3];
            mondo[1] = giro[i * 3 + 1];
            mondo[2] = giro[i * 3 + 2];
            if (!proietta(mondo, q2)) {
                s.anello = null;
                return;
            }
            anello[i * 2] = q2[0];
            anello[i * 2 + 1] = q2[1];
        }
        // Il puntino sta al centro del cerchio, esattamente
        Mira.centra(anello, sx, sy);
        s.anello = finito(anello) ? anello : null;
    }

    private static int avviso(Colpo c) {
        if (c.tipo == SU_PUNTO || c.tipo == SU_PIANO_LARGO) return Scena.AVVISO_INCERTA;
        if (c.distanza < 0.2f) return Scena.AVVISO_VICINO;
        if (c.distanza > (c.tipo == SU_PROFONDITA ? 3f : 4.5f)) return Scena.AVVISO_LONTANO;
        if (c.coseno < 0.26f) return Scena.AVVISO_RADENTE;
        return Scena.AVVISO_NESSUNO;
    }

    // ---- Un fotogramma ----

    private Scena calcola(Frame fotogramma) {
        Camera camera = fotogramma.getCamera();
        Scena s = new Scena();
        long adesso = SystemClock.uptimeMillis();
        float cx = larghezza / 2f;
        float cy = altezza / 2f;
        s.segue = camera.getTrackingState() == TrackingState.TRACKING;
        if (s.segue) {
            camera.getViewMatrix(vista, 0);
            camera.getProjectionMatrix(proiezione, 0, 0.05f, 100f);
            System.arraycopy(proiezione, 0, proiezioneVera, 0, 16);
            // Lo zoom ingrandisce attorno al centro: basta allargare la proiezione, e tutto quello che porta un punto
            // dello spazio sullo schermo (linee, quote, mirino, linee di mira) ne tiene conto da sé
            float z = zoomDisegno;
            if (z != 1f) {
                for (int k = 0; k < 16; k += 4) {
                    proiezione[k] *= z;
                    proiezione[k + 1] *= z;
                }
            }
            Matrix.multiplyMM(vp, 0, proiezione, 0, vista, 0);
            camera.getPose().getTranslation(occhio, 0);
        } else {
            s.motivo = motivo(camera.getTrackingFailureReason());
        }

        for (Punto3[] coppia : segmenti) {
            if (!(spostaAttivo && coppia[0] == spostato)) coppia[0].aggiorna();
            if (!(spostaAttivo && coppia[1] == spostato)) coppia[1].aggiorna();
        }
        if (aperto != null && !(spostaAttivo && aperto == spostato)) aperto.aggiorna();

        // Quello che il dito ha fatto dall'ultimo fotogramma, nell'ordine in cui è successo
        Comando comando;
        while ((comando = comandi.poll()) != null) esegui(comando, s.segue);

        if (s.segue && !gelo) riaggancia(fotogramma);
        calibrazione(s);

        final boolean inMano = spostato != null;
        if (inMano) {
            // Mentre un punto è in mano i pulsanti non fanno niente
            chiediSegna = false;
            chiediAnnulla = false;
        }

        // Mirino
        Colpo mira = null;
        Punto3 vicino = null;
        Colpo voce = storiaMira.nuova();
        voce.quando = adesso;
        // Al telefono i punti dello schermo si chiedono dove stanno senza lo zoom; il centro è lo stesso
        List<HitResult> colpi = s.segue && !inMano ? fotogramma.hitTest(cx, cy) : null;
        if (colpi != null && scegli(fotogramma, colpi, cx, cy, colpoMira, filtroMira, davantiMira, bordoMira)) {
            mira = colpoMira;
            ultimaMira = adesso;
            vicino = cercaVicino(cx, cy, mira, aperto);
            if (vicino != null && !proietta(vicino.p, p2)) vicino = null;
            s.mira = true;
            s.miraX = cx;
            s.miraY = cy;
            s.avviso = avviso(mira);
            if (vicino != null) {
                s.agganciato = true;
                s.miraX = p2[0];
                s.miraY = p2[1];
                s.avviso = Scena.AVVISO_NESSUNO;
            }
            cerchioSu(mira, s, liscioMira, adesso, s.miraX, s.miraY);
            voce.copia(mira);
            voce.valido = true;
            voce.agganciato = vicino;
        } else if (!inMano) {
            filtroMira.azzera();
            davantiMira[0] = 0;
        }

        if (s.agganciato && !eraAgganciato) vibra(HapticFeedbackConstants.CLOCK_TICK);
        eraAgganciato = s.agganciato;

        if (inMano) seguiDito(fotogramma, s, adesso);

        // Forma del cartello: si cerca finché non c'è ancora nessun punto fissato
        boolean cercabile = s.segue && !inMano && aperto == null && segmenti.isEmpty();
        Forma trovata = formaNuova;
        if (trovata != null) {
            formaNuova = null;
            if (cercabile) accogli(trovata, adesso);
        }
        if (!cercabile) {
            formaConferme = 0;
        } else {
            // Si cerca anche quando il mirino non poggia su niente: un cartello lontano si riconosce lo stesso
            cercaForma(fotogramma, mira, colpi, adesso, cx, cy);
            if (formaConferme >= 2 && adesso - formaVista < FORMA_REGGE) {
                seguiForma(fotogramma);
                mostraForma(s, cx, cy);
            }
            if (s.sagoma == null && mira == null && adesso - vistaSenzaDistanza < FORMA_REGGE) s.senzaDistanza = true;
        }
        if (chiediForma) {
            chiediForma = false;
            if (s.sagoma != null && s.sagomaPronta && !s.sagomaCirca && prendiForma()) {
                s.sagoma = null;
                s.contorno = null;
            }
        }

        if (chiediSegna) {
            chiediSegna = false;
            Punto3 nuovo = s.segue ? daFissare(adesso) : null;
            if (nuovo != null) {
                if (aperto == null) {
                    aperto = nuovo;
                } else if (nuovo != aperto && distanza(aperto.p, nuovo.p) > 0.002f) {
                    Punto3[] presa = new Punto3[] { aperto, nuovo };
                    segmenti.add(presa);
                    ferma(presa);
                    aperto = null;
                } else {
                    // Due tocchi sullo stesso punto non fanno una misura
                    libera(nuovo);
                }
            }
        }
        if (chiediAnnulla) {
            chiediAnnulla = false;
            if (aperto != null) {
                Punto3 tolto = aperto;
                aperto = null;
                libera(tolto);
            } else if (!segmenti.isEmpty()) {
                Punto3[] tolti = segmenti.remove(segmenti.size() - 1);
                fermi.remove(tolti);
                libera(tolti[0]);
                libera(tolti[1]);
            }
        }

        s.quanti = segmenti.size();
        s.segmenti = new float[s.quanti * 6];
        s.numeri = new int[s.quanti * 2];
        for (int i = 0; i < s.quanti; i++) {
            Punto3[] coppia = segmenti.get(i);
            int k = i * 6;
            // Il valore è quello fermato quando la misura è stata presa; solo mentre un suo punto è in mano segue il dito
            float adessoCm = distanza(coppia[0].p, coppia[1].p) * 100f;
            float[] fermo = fermi.get(coppia);
            boolean inMossa = spostaAttivo && (coppia[0] == spostato || coppia[1] == spostato);
            float cm = inMossa || fermo == null ? adessoCm : fermo[0];
            // Finché il telefono sa dov'è, la linea si disegna sempre, dove i suoi punti sono stati visti l'ultima volta:
            // prima spariva appena il telefono ritoccava di poco uno dei due punti, anche da fermi
            int visibile = s.segue ? proiettaLinea(coppia[0].p, coppia[1].p, linea4) : 0;
            if (!s.segue) s.perse++;
            if (!inMossa && (inAttesa(coppia[0]) || inAttesa(coppia[1]))) s.daAgganciare++;
            s.segmenti[k] = linea4[0];
            s.segmenti[k + 1] = linea4[1];
            s.segmenti[k + 2] = linea4[2];
            s.segmenti[k + 3] = linea4[3];
            s.segmenti[k + 4] = cm;
            s.segmenti[k + 5] = visibile;
            s.numeri[i * 2] = coppia[0].numero;
            s.numeri[i * 2 + 1] = coppia[1].numero;
        }
        if (aperto != null) {
            s.aperto = true;
            s.numeroAperto = aperto.numero;
            s.apertoVisibile = s.segue && proietta(aperto.p, p2);
            s.apertoX = p2[0];
            s.apertoY = p2[1];
            if (mira != null) s.cmAperto = distanza(aperto.p, vicino != null ? vicino.p : mira.p) * 100f;
        }
        s.inMovimento = inMovimento;
        return s;
    }

    /** Ferma il valore di una misura a quello che i suoi due punti danno adesso. */
    private void ferma(Punto3[] coppia) {
        fermi.put(coppia, new float[] { distanza(coppia[0].p, coppia[1].p) * 100f });
    }

    /** Rifà il valore delle misure che usano un punto, dopo che il dito lo ha spostato. */
    private void rifissa(Punto3 punto) {
        for (Punto3[] coppia : segmenti) if (coppia[0] == punto || coppia[1] == punto) ferma(coppia);
    }

    // ---- Punti attaccati alla superficie ----

    /** Vero se il punto aspetta ancora che il telefono si sposti per sapere bene quanto è lontano. */
    private static boolean inAttesa(Punto3 punto) {
        Aggancio a = punto.aggancio;
        return a != null && a.avviato() && !a.certa() && !a.finito();
    }

    /**
     * L'immagine del fotogramma in corso, con quello che serve a sapere dove cade in lei un punto dello spazio.
     * Nullo se questo fotogramma non la dà.
     */
    private Aggancio.Foto fotoDi(Frame fotogramma) {
        if (fotoChiesta) return fotoOra.pronta ? fotoOra : null;
        fotoChiesta = true;
        fotoOra.pronta = false;
        if (fotogramma == null) return null;
        try (Image immagine = fotogramma.acquireCameraImage()) {
            int largo = immagine.getWidth();
            int alto = immagine.getHeight();
            Image.Plane[] strati = immagine.getPlanes();
            if (strati.length < 1 || largo < 64 || alto < 64) return null;
            if (fotoOra.lumi.length < largo * alto) fotoOra.lumi = new byte[largo * alto];
            if (!copia(strati[0], largo, alto, fotoOra.lumi)) return null;
            fotoOra.largo = largo;
            fotoOra.alto = alto;
            cartaFoto[0] = 0f;
            cartaFoto[1] = 0f;
            cartaFoto[2] = largo;
            cartaFoto[3] = 0f;
            cartaFoto[4] = 0f;
            cartaFoto[5] = alto;
            fotogramma.transformCoordinates2d(Coordinates2d.IMAGE_PIXELS, cartaFoto, Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, cartaFotoA);
            System.arraycopy(cartaFotoA, 0, fotoOra.carta, 0, 6);
        } catch (Throwable e) {
            // L'immagine di questo fotogramma non c'è
            return null;
        }
        System.arraycopy(vista, 0, fotoOra.vista, 0, 16);
        System.arraycopy(proiezioneVera, 0, fotoOra.proiezione, 0, 16);
        System.arraycopy(occhio, 0, fotoOra.occhio, 0, 3);
        return fotoOra.prepara() ? fotoOra : null;
    }

    /** Fa ricordare a un punto appena fissato, o appena spostato, com'è l'immagine attorno a lui. */
    private void attacca(Punto3 punto) {
        Aggancio a = new Aggancio();
        Aggancio.Foto foto = null;
        try {
            foto = fotoDi(fotogrammaInCorso);
        } catch (Throwable e) {
            Log.w(TAG, "Immagine per l'aggancio non letta", e);
        }
        punto.aggancio = foto != null && a.avvia(foto, punto.p) ? a : null;
    }

    /**
     * A ogni fotogramma nuovo: ogni punto fissato controlla, da come lo si vede adesso, quanto è lontano davvero.
     * Se la distanza presa quando lo si è fissato era sbagliata, il punto si sposta lungo la sua linea di mira fin
     * sulla superficie, e la misura si rifà. Così non scivola più via quando il telefono si abbassa o gira attorno.
     */
    private void riaggancia(Frame fotogramma) {
        boolean serve = aperto != null && aperto.aggancio != null && !aperto.aggancio.finito();
        for (int i = 0; i < segmenti.size() && !serve; i++) {
            Punto3[] coppia = segmenti.get(i);
            serve = (coppia[0].aggancio != null && !coppia[0].aggancio.finito()) || (coppia[1].aggancio != null && !coppia[1].aggancio.finito());
        }
        if (!serve) return;
        Aggancio.Foto foto = fotoDi(fotogramma);
        if (foto == null) return;
        if (aperto != null) riaggancia(aperto, foto);
        for (int i = 0; i < segmenti.size(); i++) {
            Punto3[] coppia = segmenti.get(i);
            riaggancia(coppia[0], foto);
            riaggancia(coppia[1], foto);
        }
    }

    private void riaggancia(Punto3 punto, Aggancio.Foto foto) {
        Aggancio a = punto.aggancio;
        if (a == null || a.finito() || punto == spostato) return;
        if (!a.guarda(foto) || !a.certa()) return;
        a.punto(puntoNuovo);
        if (!finito(puntoNuovo) || distanza(puntoNuovo, punto.p) < 0.0015f) return;
        punto.ancora.getPose().getRotationQuaternion(giroPunto, 0);
        // L'ancora nuova non si lega al piano di prima: il punto non stava lì
        Anchor nuova = ancora(puntoNuovo, giroPunto, null);
        if (nuova == null) return;
        punto.ancora.detach();
        punto.ancora = nuova;
        punto.piano = null;
        if (punto.tipo == SU_PIANO || punto.tipo == SU_PIANO_LARGO) punto.tipo = SU_PROFONDITA;
        punto.aggiorna();
        rifissa(punto);
    }

    // ---- Forma del cartello ----

    /**
     * Fa partire, se è il momento, la ricerca del cartello attorno al mirino: copia l'immagine a colori della fotocamera,
     * la sua versione rimpicciolita in grigi, la profondità se il telefono la dà, e quello che serve per riportare nello
     * spazio i punti trovati. Si cerca anche quando sotto il mirino non c'è una superficie: un cartello lontano, contro il
     * cielo, si riconosce lo stesso dal colore.
     */
    private void cercaForma(Frame fotogramma, Colpo mira, List<HitResult> colpi, long adesso, float cx, float cy) {
        if (cercaInCorso || adesso - ultimaCerca < 220 || adesso - fineCerca < 120) return;
        // Le linee di mira della ricerca non tengono conto dello zoom: l'immagine della fotocamera è sempre intera
        if (!Mira.direzione(vista, proiezioneVera, cx, cy, larghezza, altezza, miraCerca)) return;
        try (Image immagine = fotogramma.acquireCameraImage()) {
            int largo = immagine.getWidth();
            int alto = immagine.getHeight();
            Image.Plane[] strati = immagine.getPlanes();
            if (strati.length < 3 || largo < 64 || alto < 64) return;
            // La luce a grandezza piena, i due colori a metà
            if (lumi.length < largo * alto) lumi = new byte[largo * alto];
            if (!copia(strati[0], largo, alto, lumi)) return;
            int mezzoLargo = (largo + 1) / 2;
            int mezzoAlto = (alto + 1) / 2;
            if (coloreU.length < mezzoLargo * mezzoAlto) {
                coloreU = new byte[mezzoLargo * mezzoAlto];
                coloreV = new byte[mezzoLargo * mezzoAlto];
            }
            if (!copia(strati[1], mezzoLargo, mezzoAlto, coloreU) || !copia(strati[2], mezzoLargo, mezzoAlto, coloreV)) return;
            // Per i bordi dritti bastano 320 punti sul lato lungo: ogni punto è la media di un quadratino
            int f = Math.max(1, Math.round(Math.max(largo, alto) / 320f));
            int w = largo / f;
            int h = alto / f;
            if (grigi.length < w * h) grigi = new byte[w * h];
            if (sommaGrigi.length < w) sommaGrigi = new int[w];
            int quadratino = f * f;
            for (int j = 0; j < h; j++) {
                java.util.Arrays.fill(sommaGrigi, 0, w, 0);
                for (int b = 0; b < f; b++) {
                    int k = (j * f + b) * largo;
                    for (int i = 0; i < w; i++) {
                        for (int a = 0; a < f; a++, k++) sommaGrigi[i] += lumi[k] & 0xFF;
                    }
                }
                for (int i = 0, k = j * w; i < w; i++, k++) grigi[k] = (byte) (sommaGrigi[i] / quadratino);
            }
            // Dove cade il mirino nell'immagine, e dove cadono sullo schermo senza zoom tre punti dell'immagine
            scalaDa[0] = cx / larghezza * 2f - 1f;
            scalaDa[1] = 1f - cy / altezza * 2f;
            scalaDa[2] = scalaDa[0];
            scalaDa[3] = scalaDa[1];
            senzaZoom(scalaDa);
            fotogramma.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, scalaDa, Coordinates2d.IMAGE_PIXELS, scalaA);
            cartaDa[0] = 0f;
            cartaDa[1] = 0f;
            cartaDa[2] = largo;
            cartaDa[3] = 0f;
            cartaDa[4] = 0f;
            cartaDa[5] = alto;
            fotogramma.transformCoordinates2d(Coordinates2d.IMAGE_PIXELS, cartaDa, Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, cartaA);
            grigiLarghi = w;
            grigiAlti = h;
            grigiPasso = f;
            immagineLarga = largo;
            immagineAlta = alto;
            semeX = scalaA[0];
            semeY = scalaA[1];
            if (!(semeX >= 0f && semeX < largo && semeY >= 0f && semeY < alto)) return;
            // La profondità di tutto il fotogramma: serve a capire come sta nello spazio l'oggetto intero, non il solo punto del mirino
            conFondo = conProfondita && copiaFondo(fotogramma);
        } catch (Throwable e) {
            // L'immagine di questo fotogramma non c'è: si riprova al prossimo
            return;
        }
        System.arraycopy(vista, 0, vistaCerca, 0, 16);
        System.arraycopy(proiezioneVera, 0, proiezioneCerca, 0, 16);
        System.arraycopy(occhio, 0, occhioCerca, 0, 3);
        avantiCerca[0] = -vista[2];
        avantiCerca[1] = -vista[6];
        avantiCerca[2] = -vista[10];
        larghezzaCerca = larghezza;
        altezzaCerca = altezza;
        fiduciaCerca = fiducia;
        distanzaCerca = 0f;
        distanzaIncerta = false;
        pianoCerca = null;
        if (mira != null) {
            distanzaCerca = mira.distanza;
            distanzaIncerta = mira.tipo == SU_PUNTO || mira.tipo == SU_PIANO_LARGO;
            // Su un piano riconosciuto la forma si appoggia a lui; altrove si ricava da sola
            pianoCerca = mira.tipo == SU_PIANO ? mira.piano : null;
            System.arraycopy(mira.p, 0, puntoPiano, 0, 3);
            System.arraycopy(mira.n, 0, normalePiano, 0, 3);
        } else if (colpi != null) {
            // Oltre i dodici metri il mirino non si appoggia, ma quella distanza dà comunque un'idea di quanto è grande il cartello
            for (HitResult h : colpi) {
                float d = h.getDistance();
                if (!(d > PIU_VICINO && d < 60f)) continue;
                Trackable cosa = h.getTrackable();
                if (cosa instanceof DepthPoint || (cosa instanceof Plane && ((Plane) cosa).isPoseInPolygon(h.getHitPose()))) {
                    distanzaCerca = d;
                    distanzaIncerta = true;
                    break;
                }
            }
        }
        cercaInCorso = true;
        ultimaCerca = adesso;
        try {
            cercatore.execute(this::trovaForma);
        } catch (RuntimeException e) {
            cercaInCorso = false;
        }
    }

    /** Copia uno strato dell'immagine della fotocamera in una fila di punti senza spazi. Falso se lo strato è più corto del previsto. */
    private boolean copia(Image.Plane strato, int w, int h, byte[] fuori) {
        ByteBuffer dati = strato.getBuffer();
        int perRiga = strato.getRowStride();
        int perPunto = strato.getPixelStride();
        int utile = (w - 1) * perPunto + 1;
        int limite = dati.limit();
        if (perPunto == 1) {
            for (int j = 0; j < h; j++) {
                int da = j * perRiga;
                if (da + utile > limite) return false;
                dati.position(da);
                dati.get(fuori, j * w, w);
            }
            return true;
        }
        if (rigaColore.length < utile) rigaColore = new byte[utile];
        for (int j = 0; j < h; j++) {
            int da = j * perRiga;
            if (da + utile > limite) return false;
            dati.position(da);
            dati.get(rigaColore, 0, utile);
            for (int i = 0, k = j * w, q = 0; i < w; i++, k++, q += perPunto) fuori[k] = rigaColore[q];
        }
        return true;
    }

    /** Copia l'immagine di profondità del fotogramma, e segna dove cadono in lei tre punti dell'immagine della fotocamera. */
    private boolean copiaFondo(Frame fotogramma) {
        try (Image profonda = fotogramma.acquireDepthImage16Bits()) {
            int w = profonda.getWidth();
            int h = profonda.getHeight();
            if (w < 8 || h < 8) return false;
            Image.Plane strato = profonda.getPlanes()[0];
            ByteBuffer dati = strato.getBuffer().order(ByteOrder.nativeOrder());
            int perRiga = strato.getRowStride();
            int perPunto = strato.getPixelStride();
            int limite = dati.limit();
            if (fondo.length < w * h) fondo = new short[w * h];
            for (int j = 0; j < h; j++) {
                int da = j * perRiga;
                if (da + (w - 1) * perPunto + 2 > limite) return false;
                for (int i = 0, k = j * w; i < w; i++, k++) fondo[k] = dati.getShort(da + i * perPunto);
            }
            fotogramma.transformCoordinates2d(Coordinates2d.IMAGE_PIXELS, cartaDa, Coordinates2d.TEXTURE_NORMALIZED, fondoA);
            fondoLargo = w;
            fondoAlto = h;
            return true;
        } catch (Throwable e) {
            // La profondità non è ancora pronta, o questo fotogramma non ce l'ha
            return false;
        }
    }

    /** Nel filo della ricerca: trova il cartello nell'immagine e ne ricava la forma e le misure nello spazio. */
    private void trovaForma() {
        Forma esito = new Forma();
        try {
            cercaNelloSpazio(esito);
        } catch (Throwable e) {
            Log.w(TAG, "Ricerca della forma non riuscita", e);
            esito.trovata = false;
        }
        formaNuova = esito;
        fineCerca = SystemClock.uptimeMillis();
        cercaInCorso = false;
    }

    /** Nel filo della ricerca: la linea di mira di un punto dell'immagine della fotocamera. */
    private boolean raggio(float x, float y, float[] fuori) {
        float u = x / immagineLarga;
        float v = y / immagineAlta;
        float nx = cartaA[0] + u * (cartaA[2] - cartaA[0]) + v * (cartaA[4] - cartaA[0]);
        float ny = cartaA[1] + u * (cartaA[3] - cartaA[1]) + v * (cartaA[5] - cartaA[1]);
        return Mira.direzione(vistaCerca, proiezioneCerca, (nx + 1f) / 2f * larghezzaCerca, (1f - ny) / 2f * altezzaCerca, larghezzaCerca, altezzaCerca, fuori);
    }

    private void cercaNelloSpazio(Forma esito) {
        int largo = immagineLarga;
        int alto = immagineAlta;

        // 1. La sagoma nell'immagine. Prima dal colore, che riconosce anche tondi e triangoli e i cartelli piccoli perché
        // lontani; poi dai bordi dritti, che servono per i tabelloni pieni di scritte, dove il colore non è uno solo
        float[] poligono;
        int n;
        boolean quattro;
        boolean daBordi = false;
        // Sul telefono la ricerca non deve durare troppo: passato questo tempo ci si tiene quello che si è trovato
        tinta.limite = 700L;
        if (tinta.cerca(lumi, coloreU, coloreV, largo, alto, semeX - 0.5f, semeY - 0.5f)) {
            quattro = tinta.forma == Tinta.QUADRILATERO;
            n = quattro ? 4 : tinta.vertici;
            if (n < 3 || n > Tinta.MAX_VERTICI) return;
            poligono = new float[n * 2];
            float[] da = quattro ? tinta.angoli : tinta.contorno;
            for (int i = 0; i < n * 2; i++) poligono[i] = da[i] + 0.5f;
        } else if (sagoma.cerca(grigi, grigiLarghi, grigiAlti, semeX / grigiPasso - 0.5f, semeY / grigiPasso - 0.5f)) {
            quattro = true;
            daBordi = true;
            n = 4;
            poligono = new float[8];
            for (int i = 0; i < 8; i++) poligono[i] = (sagoma.angoli[i] + 0.5f) * grigiPasso;
        } else {
            return;
        }
        float minX = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE, gx = 0f, gy = 0f;
        for (int i = 0; i < n; i++) {
            float x = poligono[i * 2];
            float y = poligono[i * 2 + 1];
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
            gx += x / n;
            gy += y / n;
        }
        float cortoPunti = Math.min(maxX - minX, maxY - minY);
        if (!(cortoPunti >= 8f)) return;
        float[] raggi = new float[n * 3];
        float[] r = new float[3];
        for (int i = 0; i < n; i++) {
            if (!raggio(poligono[i * 2], poligono[i * 2 + 1], r)) return;
            System.arraycopy(r, 0, raggi, i * 3, 3);
        }

        // 2. Il piano su cui sta
        float[] centro = new float[3];
        float[] normale = new float[3];
        // I punti del contorno nello spazio, contati dall'occhio
        float[] contati = new float[n * 3];
        boolean trovato = false;
        // Si conosce davvero il piano, e non solo la distanza
        boolean sicuro = false;
        boolean incerta = distanzaIncerta;
        boolean daProspettiva = false;
        if (pianoCerca != null) {
            // Un piano che il telefono ha già riconosciuto sotto il mirino
            System.arraycopy(puntoPiano, 0, centro, 0, 3);
            System.arraycopy(normalePiano, 0, normale, 0, 3);
            trovato = true;
            sicuro = true;
            incerta = false;
        }
        if (!trovato && conFondo) {
            // La profondità letta su tutto l'oggetto
            int come = dalFondo(poligono, n, minX, minY, maxX, maxY, gx, gy, centro, normale);
            if (come != Piano.NIENTE) {
                // Ci si fida della profondità letta così se ha già dato prova di sé sotto il mirino, oppure se qui dà la
                // stessa distanza che il telefono dà sotto il mirino
                boolean fidata = fiduciaCerca >= 8;
                if (!fidata && distanzaCerca > 0f && !distanzaIncerta) {
                    float quota = (centro[0] - occhioCerca[0]) * normale[0] + (centro[1] - occhioCerca[1]) * normale[1] + (centro[2] - occhioCerca[2]) * normale[2];
                    float verso = miraCerca[0] * normale[0] + miraCerca[1] * normale[1] + miraCerca[2] * normale[2];
                    fidata = Math.abs(verso) > 0.1f && Math.abs(quota / verso - distanzaCerca) <= Math.max(0.05f, 0.12f * distanzaCerca);
                }
                if (fidata) {
                    trovato = true;
                    sicuro = come != Piano.DISTANZA;
                    incerta = false;
                }
            }
        }
        if (!trovato && distanzaCerca > 0f && quattro) {
            // Quattro angoli e la distanza del mirino: se la forma è grande nell'inquadratura, com'è girata lo dice la prospettiva
            float corto = Float.MAX_VALUE;
            for (int i = 0; i < 4; i++) {
                int j = (i + 1) % 4;
                corto = Math.min(corto, (float) Math.hypot(poligono[j * 2] - poligono[i * 2], poligono[j * 2 + 1] - poligono[i * 2 + 1]));
            }
            if (corto >= 0.14f * Math.max(largo, alto) && Sagoma.parallelogramma(raggi, contati) && Sagoma.scala(contati, miraCerca, distanzaCerca, normale) && Sagoma.storta(contati) <= 4f) {
                trovato = true;
                sicuro = !distanzaIncerta;
                daProspettiva = true;
            }
        }
        if (!trovato && distanzaCerca > 0f) {
            // Si conosce solo la distanza: il cartello si prende in piedi, di fronte, com'è quasi sempre
            for (int k = 0; k < 3; k++) centro[k] = occhioCerca[k] + miraCerca[k] * distanzaCerca;
            Piano.inPiedi(miraCerca, normale);
            trovato = true;
        }
        if (!trovato) {
            // Si vede, ma non si sa quanto è lontano. I bordi dritti da soli non bastano a dirlo un cartello
            esito.senzaDistanza = !daBordi;
            return;
        }
        // I bordi dritti si trovano anche su siepi, muri e finestre: valgono solo dove il piano è conosciuto davvero
        if (daBordi && !sicuro) return;
        if (!daProspettiva) {
            for (int i = 0; i < n; i++) {
                if (!Piano.incontra(raggi, i, occhioCerca, centro, normale, contati, i * 3)) return;
            }
        }

        // 3. Le misure
        float[] destra = { vistaCerca[0], vistaCerca[4], vistaCerca[8] };
        float[] su = { vistaCerca[1], vistaCerca[5], vistaCerca[9] };
        float[] angoli = new float[12];
        boolean rettangolo = false;
        if (quattro) {
            float l1 = lungo(contati, 0, 1);
            float l2 = lungo(contati, 0, 3);
            float l3 = lungo(contati, 2, 3);
            float l4 = lungo(contati, 1, 2);
            // Un cartello a quattro lati ha gli angoli retti e i lati opposti uguali
            rettangolo = Sagoma.storta(contati) <= 8f && Math.abs(l1 - l3) <= 0.12f * l1 && Math.abs(l2 - l4) <= 0.12f * l2;
        }
        // Se nello spazio i bordi dritti non fanno un rettangolo, sono di altro
        if (daBordi && !rettangolo) return;
        if (rettangolo) {
            Sagoma.ordina(contati, destra, su, angoli);
        } else if (!Piano.riquadro(contati, n, normale, destra, su, angoli)) {
            // Tondi, triangoli, forme viste di sbieco: larghezza e altezza sono quelle del riquadro che li contiene
            return;
        }
        float larga = lungo(angoli, 0, 1);
        float alta = lungo(angoli, 0, 3);
        if (!(larga >= 0.05f && alta >= 0.05f && larga <= 12f && alta <= 12f)) return;
        float mx = 0f, my = 0f, mz = 0f;
        for (int i = 0; i < 4; i++) {
            mx += angoli[i * 3] / 4f;
            my += angoli[i * 3 + 1] / 4f;
            mz += angoli[i * 3 + 2] / 4f;
        }
        float lontano = (float) Math.sqrt(mx * mx + my * my + mz * mz);
        for (int i = 0; i < 12; i++) esito.mondo[i] = angoli[i] + occhioCerca[i % 3];
        if (!rettangolo) {
            esito.vertici = n;
            for (int i = 0; i < n * 3; i++) esito.contorno[i] = contati[i] + occhioCerca[i % 3];
        }
        System.arraycopy(normale, 0, esito.normale, 0, 3);
        esito.piano = pianoCerca;
        // Indicative: senza conoscere il piano, da lontano, o quando nell'immagine il cartello è proprio piccolo
        esito.circa = !sicuro || incerta || lontano > (pianoCerca != null ? 8f : 5f) || cortoPunti < 0.04f * Math.max(largo, alto);
        esito.trovata = finito(esito.mondo) && finito(esito.normale);
    }

    /**
     * Nel filo della ricerca: legge la profondità in una griglia di punti dentro la sagoma (un poco in dentro, per non
     * prendere lo sfondo oltre il bordo) e cerca il piano che passa in mezzo ai punti. Vedi Piano.adatta.
     */
    private int dalFondo(float[] poligono, int n, float minX, float minY, float maxX, float maxY, float gx, float gy, float[] centro, float[] normale) {
        final int lato = 14;
        float[] stretto = new float[n * 2];
        for (int i = 0; i < n; i++) {
            stretto[i * 2] = gx + 0.82f * (poligono[i * 2] - gx);
            stretto[i * 2 + 1] = gy + 0.82f * (poligono[i * 2 + 1] - gy);
        }
        float[] punti = new float[lato * lato * 3];
        float[] r = new float[3];
        int quanti = 0;
        for (int j = 0; j < lato; j++) {
            for (int i = 0; i < lato; i++) {
                float x = minX + (i + 0.5f) / lato * (maxX - minX);
                float y = minY + (j + 0.5f) / lato * (maxY - minY);
                if (!Piano.dentro(stretto, n, x, y)) continue;
                float u = x / immagineLarga;
                float v = y / immagineAlta;
                float tu = fondoA[0] + u * (fondoA[2] - fondoA[0]) + v * (fondoA[4] - fondoA[0]);
                float tv = fondoA[1] + u * (fondoA[3] - fondoA[1]) + v * (fondoA[5] - fondoA[1]);
                if (!(tu >= 0f && tu < 1f && tv >= 0f && tv < 1f)) continue;
                // Millimetri dal piano della fotocamera; zero dove il telefono non sa
                int millimetri = fondo[(int) (tv * fondoAlto) * fondoLargo + (int) (tu * fondoLargo)] & 0xFFFF;
                if (millimetri < 80 || millimetri > 60000) continue;
                if (!raggio(x, y, r)) continue;
                float coseno = r[0] * avantiCerca[0] + r[1] * avantiCerca[1] + r[2] * avantiCerca[2];
                if (!(coseno > 0.2f)) continue;
                float d = millimetri / 1000f / coseno;
                punti[quanti * 3] = occhioCerca[0] + r[0] * d;
                punti[quanti * 3 + 1] = occhioCerca[1] + r[1] * d;
                punti[quanti * 3 + 2] = occhioCerca[2] + r[2] * d;
                quanti++;
            }
        }
        return Piano.adatta(punti, quanti, occhioCerca, centro, normale, new float[Math.max(1, quanti)]);
    }

    private static float lungo(float[] punti, int a, int b) {
        float x = punti[a * 3] - punti[b * 3];
        float y = punti[a * 3 + 1] - punti[b * 3 + 1];
        float z = punti[a * 3 + 2] - punti[b * 3 + 2];
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    /** Prende quello che una ricerca ha trovato: se è la forma di prima la affina, se è un'altra ricomincia a contare. */
    private void accogli(Forma f, long adesso) {
        if (f.senzaDistanza) vistaSenzaDistanza = adesso;
        if (!f.trovata) return;
        boolean stessa = formaConferme > 0 && adesso - formaVista < FORMA_REGGE;
        if (stessa) {
            // Da lontano la distanza trema, e con lei dove cadono gli angoli: la tolleranza cresce con la distanza
            System.arraycopy(f.mondo, 0, locale, 0, 3);
            float tolleranza = 0.15f * lungo(f.mondo, 0, 2) + 0.06f * distanza(occhio, locale);
            for (int i = 0; i < 4 && stessa; i++) {
                float x = f.mondo[i * 3] - formaMondo[i * 3];
                float y = f.mondo[i * 3 + 1] - formaMondo[i * 3 + 1];
                float z = f.mondo[i * 3 + 2] - formaMondo[i * 3 + 2];
                stessa = Math.sqrt(x * x + y * y + z * z) <= tolleranza;
            }
        }
        if (stessa) {
            // La stessa forma vista più volte: la media toglie il tremolio
            for (int i = 0; i < 12; i++) formaMondo[i] += 0.4f * (f.mondo[i] - formaMondo[i]);
            float nx = formaNormale[0] + 0.4f * (f.normale[0] - formaNormale[0]);
            float ny = formaNormale[1] + 0.4f * (f.normale[1] - formaNormale[1]);
            float nz = formaNormale[2] + 0.4f * (f.normale[2] - formaNormale[2]);
            float lunga = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (lunga > 0.5f) {
                formaNormale[0] = nx / lunga;
                formaNormale[1] = ny / lunga;
                formaNormale[2] = nz / lunga;
            }
            if (formaConferme < 100) formaConferme++;
        } else {
            System.arraycopy(f.mondo, 0, formaMondo, 0, 12);
            System.arraycopy(f.normale, 0, formaNormale, 0, 3);
            formaConferme = 1;
            // Una forma nuova: quello che si era imparato guardando quella di prima non vale più
            presaAvviata = false;
            fattoreForma = 1f;
            fattoreCerto = false;
        }
        formaPiano = f.piano;
        formaCirca = f.circa;
        formaVertici = f.vertici;
        System.arraycopy(f.contorno, 0, formaContorno, 0, f.vertici * 3);
        formaVista = adesso;
    }

    /** Mette nella scena la forma riconosciuta, se è tutta sullo schermo e il mirino ci sta dentro. */
    private void mostraForma(Scena s, float cx, float cy) {
        float[] sullo = new float[8];
        for (int i = 0; i < 4; i++) {
            System.arraycopy(formaMondo, i * 3, locale, 0, 3);
            if (!proietta(locale, p2)) return;
            sullo[i * 2] = p2[0];
            sullo[i * 2 + 1] = p2[1];
        }
        if (!finito(sullo)) return;
        // Il mirino deve stare dentro la forma: dalla stessa parte di tutti e quattro i lati
        int verso = 0;
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            float lato = (sullo[j * 2] - sullo[i * 2]) * (cy - sullo[i * 2 + 1]) - (sullo[j * 2 + 1] - sullo[i * 2 + 1]) * (cx - sullo[i * 2]);
            int segno = lato > 0f ? 1 : -1;
            if (verso == 0) verso = segno;
            else if (segno != verso) return;
        }
        s.sagoma = sullo;
        // Se la forma è stata guardata da più punti, valgono le misure corrette così
        s.sagomaLargo = (fattoreCerto ? lungo(presaInizio, 0, 1) * fattoreForma : lungo(formaMondo, 0, 1)) * 100f;
        s.sagomaAlto = (fattoreCerto ? lungo(presaInizio, 0, 3) * fattoreForma : lungo(formaMondo, 0, 3)) * 100f;
        s.sagomaAffinata = fattoreCerto;
        s.sagomaDaAffinare = !fattoreCerto && presaAvviata && !formaCirca;
        s.sagomaPronta = true;
        s.sagomaCirca = formaCirca;
        if (formaVertici >= 3) {
            // Il contorno vero, per i cartelli che non sono rettangoli
            float[] giroForma = new float[formaVertici * 2];
            for (int i = 0; i < formaVertici; i++) {
                System.arraycopy(formaContorno, i * 3, locale, 0, 3);
                if (!proietta(locale, p2)) return;
                giroForma[i * 2] = p2[0];
                giroForma[i * 2 + 1] = p2[1];
            }
            if (finito(giroForma)) s.contorno = giroForma;
        }
    }

    /** Un angolo della forma nello spazio: corretto, se la forma è stata guardata da più punti. */
    private void angoloForma(int quale, float[] fuori) {
        for (int k = 0; k < 3; k++) {
            fuori[k] = fattoreCerto ? presaOcchio[k] + (presaInizio[quale * 3 + k] - presaOcchio[k]) * fattoreForma : formaMondo[quale * 3 + k];
        }
    }

    /**
     * A ogni fotogramma in cui la forma è sullo schermo: i suoi quattro angoli si ritrovano nell'immagine nuova e, appena
     * il telefono si è spostato abbastanza, dicono quanto è lontana davvero. La distanza presa all'inizio viene da una
     * stima del telefono, e sbaglia facilmente di due o tre parti su cento: di tanto sbagliavano larghezza e altezza.
     */
    private void seguiForma(Frame fotogramma) {
        if (gelo || formaCirca) return;
        Aggancio.Foto foto = fotoDi(fotogramma);
        if (foto == null) return;
        if (!presaAvviata) {
            System.arraycopy(formaMondo, 0, presaInizio, 0, 12);
            System.arraycopy(occhio, 0, presaOcchio, 0, 3);
            int partiti = 0;
            for (int i = 0; i < 4; i++) {
                System.arraycopy(presaInizio, i * 3, locale, 0, 3);
                presaForma[i] = new Aggancio();
                if (presaForma[i].avvia(foto, locale)) partiti++;
            }
            presaAvviata = partiti >= 2;
            return;
        }
        boolean nuovo = false;
        for (int i = 0; i < 4; i++) if (presaForma[i].avviato() && presaForma[i].guarda(foto)) nuovo = true;
        if (!nuovo) return;
        int n = 0;
        for (int i = 0; i < 4; i++) if (presaForma[i].avviato() && presaForma[i].certa()) rapporti[n++] = presaForma[i].rapporto();
        if (n < 2) return;
        java.util.Arrays.sort(rapporti, 0, n);
        // Gli angoli devono essere d'accordo tra loro: se uno dice più vicino e uno più lontano, non si corregge niente
        if (rapporti[n - 1] - rapporti[0] > 0.06f) return;
        float mezzo = n % 2 == 1 ? rapporti[n / 2] : (rapporti[n / 2 - 1] + rapporti[n / 2]) / 2f;
        if (!(mezzo > 0.7f && mezzo < 1.4f)) return;
        fattoreForma = mezzo;
        fattoreCerto = true;
    }

    /**
     * Calibrazione: chi la chiede gira piano su se stesso con il telefono, inquadrando tutta la stanza. Il telefono
     * intanto impara lo spazio (pavimento, pareti, punti di riferimento), e dopo segue meglio i propri spostamenti:
     * è da quelli che vengono le distanze, e quindi le misure. Qui si conta solo quanta stanza è stata guardata.
     */
    private void calibrazione(Scena s) {
        if (!calibra) {
            calibraInCorso = false;
            return;
        }
        if (!calibraInCorso) {
            calibraInCorso = true;
            calibraPercorso = 0f;
            calibraGiro = 0;
            System.arraycopy(occhio, 0, calibraOcchio, 0, 3);
        }
        if (s.segue) {
            float passo = distanza(occhio, calibraOcchio);
            // Un salto è il telefono che si riorienta, non strada fatta
            if (passo < 0.25f) calibraPercorso += passo;
            System.arraycopy(occhio, 0, calibraOcchio, 0, 3);
            // Verso dove guarda il telefono, in dodici spicchi di trenta gradi: si segnano quelli già guardati
            double verso = Math.atan2(-vista[2], vista[10]);
            calibraGiro |= 1 << (int) Math.floor((verso + Math.PI) / (Math.PI / 6.0) % 12.0);
        }
        int spicchi = Integer.bitCount(calibraGiro & 0xFFF);
        // Fatta quando si sono guardati due terzi del giro e ci si è spostati di almeno mezzo metro
        float fatta = 0.75f * Math.min(1f, spicchi / 8f) + 0.25f * Math.min(1f, calibraPercorso / 0.5f);
        s.calibra = Math.round(fatta * 100f);
        if (fatta >= 0.999f) {
            calibra = false;
            calibraInCorso = false;
            s.calibra = 100;
            vibra(HapticFeedbackConstants.LONG_PRESS);
            runOnUiThread(() -> tastoCalibra.setSelected(false));
        }
    }

    /** Fissa la forma proposta: larghezza sul lato in basso, altezza su quello a sinistra, con l'angolo in comune. */
    private boolean prendiForma() {
        float[] q = new float[4];
        Bordo.quaternione(formaNormale, q);
        int tipo = formaPiano != null ? SU_PIANO : SU_PROFONDITA;
        int[] quali = { 0, 1, 3 };
        Punto3[] angoli = new Punto3[3];
        for (int i = 0; i < 3; i++) {
            float[] p = new float[3];
            angoloForma(quali[i], p);
            Anchor a = finito(p) && finito(q) ? ancora(p, q, fattoreCerto ? null : formaPiano) : null;
            if (a == null) {
                for (int j = 0; j < i; j++) angoli[j].ancora.detach();
                return false;
            }
            angoli[i] = new Punto3(prossimoNumero++, a, tipo, formaPiano);
        }
        Punto3[] larga = new Punto3[] { angoli[0], angoli[1] };
        Punto3[] alta = new Punto3[] { angoli[0], angoli[2] };
        segmenti.add(larga);
        segmenti.add(alta);
        // Valgono le misure che erano scritte sulla forma, non quelle delle ancore appena create
        fermi.put(larga, new float[] { (fattoreCerto ? lungo(presaInizio, 0, 1) * fattoreForma : lungo(formaMondo, 0, 1)) * 100f });
        fermi.put(alta, new float[] { (fattoreCerto ? lungo(presaInizio, 0, 3) * fattoreForma : lungo(formaMondo, 0, 3)) * 100f });
        formaConferme = 0;
        return true;
    }

    /** Piccolo colpo sotto il dito. La vibrazione si chiede dal filo dell'interfaccia. */
    private void vibra(final int tipo) {
        superficie.post(() -> superficie.performHapticFeedback(tipo));
    }

    /**
     * Il punto da fissare quando si preme +. Premere muove il telefono: invece del fotogramma del tocco si prende
     * quello di poco prima, e si fa la media con i fotogrammi vicini in cui la mira era ferma sullo stesso punto.
     */
    private Punto3 daFissare(long adesso) {
        Colpo scelto = null;
        long tocco = tempoSegna;
        if (tocco > 0 && adesso - tocco < 700) {
            // Il fotogramma buono più recente tra quelli di prima del tocco, purché non troppo vecchio
            long limite = tocco - PRIMA_DEL_TOCCO;
            for (int i = 0; i < storiaMira.quanti; i++) {
                Colpo v = storiaMira.indietro(i);
                if (v.quando > limite) continue;
                if (limite - v.quando > 250) break;
                if (v.valido) {
                    scelto = v;
                    break;
                }
            }
        }
        if (scelto == null || !scelto.valido) scelto = storiaMira.quanti > 0 ? storiaMira.indietro(0) : null;
        if (scelto == null || !scelto.valido) return null;
        if (scelto.agganciato != null && esiste(scelto.agganciato)) return scelto.agganciato;

        float tolleranza = Math.max(0.004f, 0.006f * scelto.distanza);
        float sx = 0f;
        float sy = 0f;
        float sz = 0f;
        int n = 0;
        for (int i = 0; i < storiaMira.quanti; i++) {
            Colpo v = storiaMira.indietro(i);
            // I piani si confrontano con equals: il telefono ne restituisce un oggetto nuovo a ogni fotogramma
            if (!v.valido || v.agganciato != null || v.tipo != scelto.tipo || !Objects.equals(v.piano, scelto.piano)) continue;
            if (v.quando > scelto.quando || scelto.quando - v.quando > FINESTRA_MEDIA) continue;
            if (distanza(v.p, scelto.p) > tolleranza) continue;
            sx += v.p[0];
            sy += v.p[1];
            sz += v.p[2];
            n++;
        }
        float[] p = n > 0 ? new float[] { sx / n, sy / n, sz / n } : scelto.p.clone();
        Anchor a = ancora(p, scelto.q, scelto.piano);
        if (a == null) return null;
        Punto3 nuovo = new Punto3(prossimoNumero++, a, scelto.tipo, scelto.piano);
        attacca(nuovo);
        return nuovo;
    }

    // ---- Spostare un punto già fissato ----

    private void esegui(Comando c, boolean segue) {
        switch (c.tipo) {
            case Comando.PRESO: {
                if (spostato != null || !segue) return;
                Punto3 punto = trova(c.numero);
                if (punto == null || !proietta(punto.p, p2)) return;
                spostato = punto;
                spostaAttivo = false;
                spostaSuSuperficie = true;
                spostaAgganciato = false;
                scartoX = p2[0] - c.x;
                scartoY = p2[1] - c.y;
                bersaglioX = p2[0];
                bersaglioY = p2[1];
                presaX = c.x;
                presaY = c.y;
                ditoX = c.x;
                ditoY = c.y;
                filtroDito.azzera();
                storiaDito.azzera();
                liscioDito.azzera();
                davantiDito[0] = 0;
                ultimoBuono.valido = false;
                ultimoBuono.agganciato = null;
                ultimoBuono.piano = null;
                vibra(HapticFeedbackConstants.CLOCK_TICK);
                return;
            }
            case Comando.MOSSO:
                if (spostato == null) return;
                if (!spostaAttivo) {
                    // Un dito appoggiato non sta mai del tutto fermo: finché non si allontana dalla presa non è un
                    // trascinamento, e il punto resta sulla sua ancora
                    if (Math.hypot(c.x - presaX, c.y - presaY) <= sogliaTrascino) return;
                    // Il trascinamento parte da dove il punto si trova adesso: non salta della strada già fatta dal dito
                    if (segue && proietta(spostato.p, p2)) {
                        scartoX = p2[0] - c.x;
                        scartoY = p2[1] - c.y;
                    } else {
                        scartoX -= c.x - presaX;
                        scartoY -= c.y - presaY;
                    }
                    spostaAttivo = true;
                }
                ditoX = c.x;
                ditoY = c.y;
                return;
            default:
                lascia(c.annullato, c.quando);
        }
    }

    /** Ogni fotogramma, mentre un punto è in mano: cerca la superficie sotto il dito e ci appoggia il punto. */
    private void seguiDito(Frame fotogramma, Scena s, long adesso) {
        Punto3 punto = spostato;
        if (!spostaAttivo) {
            // Il dito è appoggiato ma non ha ancora trascinato: la lente mostra il punto dov'è
            if (s.segue && proietta(punto.p, p2)) {
                bersaglioX = limita(p2[0], 0f, larghezza);
                bersaglioY = limita(p2[1], 0f, altezza);
            }
        } else {
            bersaglioX = limita(ditoX + scartoX, 0f, larghezza);
            bersaglioY = limita(ditoY + scartoY, 0f, altezza);
            Colpo voce = storiaDito.nuova();
            voce.quando = adesso;
            voce.ditoX = ditoX;
            voce.ditoY = ditoY;
            if (s.segue && scegli(fotogramma, fotogramma.hitTest(vero(bersaglioX, larghezza), vero(bersaglioY, altezza)), bersaglioX, bersaglioY, colpoDito, filtroDito, davantiDito, bordoDito)) {
                Punto3 vicino = cercaVicino(bersaglioX, bersaglioY, colpoDito, punto);
                voce.copia(colpoDito);
                voce.valido = true;
                voce.agganciato = vicino;
                // L'ultimo posto buono si tiene anche a parte: la storia copre solo mezzo secondo, e il dito può
                // restare più a lungo dove non c'è superficie
                ultimoBuono.copia(colpoDito);
                ultimoBuono.valido = true;
                ultimoBuono.agganciato = vicino;
                System.arraycopy(vicino != null ? vicino.p : colpoDito.p, 0, punto.p, 0, 3);
                if (vicino != null && !spostaAgganciato) vibra(HapticFeedbackConstants.CLOCK_TICK);
                spostaAgganciato = vicino != null;
                spostaSuSuperficie = true;
                cerchioSu(colpoDito, s, liscioDito, adesso, bersaglioX, bersaglioY);
            } else {
                // Sotto il dito non c'è niente su cui appoggiarsi: il punto resta sull'ultimo posto buono
                filtroDito.azzera();
                davantiDito[0] = 0;
                spostaSuSuperficie = false;
                spostaAgganciato = false;
            }
        }
        postoLente();
        s.lenteX = lenteX;
        s.lenteY = lenteY;
        s.lenteRaggio = lenteR;
        s.sposta = true;
        s.numeroSpostato = punto.numero;
        s.spostaSuSuperficie = spostaSuSuperficie;
        s.spostaAgganciato = spostaAgganciato;
        if (s.segue && proietta(punto.p, p2)) {
            s.spostaX = p2[0];
            s.spostaY = p2[1];
        } else {
            s.spostaX = bersaglioX;
            s.spostaY = bersaglioY;
        }
    }

    /** Il dito ha lasciato il punto: lo si fissa dov'è arrivato, oppure torna dov'era. */
    private void lascia(boolean annullato, long quando) {
        Punto3 punto = spostato;
        if (punto == null) return;
        boolean attivo = spostaAttivo;
        spostato = null;
        spostaAttivo = false;
        if (annullato || !attivo) {
            punto.aggiorna();
            return;
        }
        // Anche alzare il dito sposta di poco il tocco: se il dito era già fermo, vale la posizione di un attimo prima
        Colpo scelto = null;
        for (int i = 0; i < storiaDito.quanti; i++) {
            Colpo v = storiaDito.indietro(i);
            if (v.quando <= quando - PRIMA_DEL_DISTACCO) {
                if (v.valido && Math.hypot(v.ditoX - ditoX, v.ditoY - ditoY) <= 12f * densita) scelto = v;
                break;
            }
        }
        for (int i = 0; scelto == null && i < storiaDito.quanti; i++) {
            Colpo v = storiaDito.indietro(i);
            if (v.valido) scelto = v;
        }
        // Dito rimasto a lungo dove non c'è superficie: vale l'ultimo posto buono, quello su cui il punto è disegnato
        if (scelto == null && ultimoBuono.valido) scelto = ultimoBuono;
        if (scelto == null) {
            punto.aggiorna();
            return;
        }
        if (scelto.agganciato != null && scelto.agganciato != punto && esiste(scelto.agganciato) && !collegati(scelto.agganciato, punto)) {
            unisci(punto, scelto.agganciato);
            return;
        }
        Anchor nuova = ancora(scelto.p, scelto.q, scelto.piano);
        if (nuova == null) {
            punto.aggiorna();
            return;
        }
        punto.ancora.detach();
        punto.ancora = nuova;
        punto.tipo = scelto.tipo;
        punto.piano = scelto.piano;
        punto.aggiorna();
        rifissa(punto);
        // Il punto è in un posto nuovo: quello che ricordava dell'immagine non vale più
        attacca(punto);
    }

    /** Il punto spostato è finito sopra un altro: da qui in poi le misure che lo usavano usano l'altro. */
    private void unisci(Punto3 da, Punto3 a) {
        for (Punto3[] coppia : segmenti) {
            if (coppia[0] == da) coppia[0] = a;
            if (coppia[1] == da) coppia[1] = a;
        }
        if (aperto == da) aperto = a;
        // Via le misure rimaste senza lunghezza o diventate il doppione di un'altra
        for (int i = segmenti.size() - 1; i >= 0; i--) {
            Punto3[] c = segmenti.get(i);
            boolean via = c[0] == c[1];
            for (int j = 0; j < i && !via; j++) {
                Punto3[] o = segmenti.get(j);
                via = (o[0] == c[0] && o[1] == c[1]) || (o[0] == c[1] && o[1] == c[0]);
            }
            if (via) fermi.remove(segmenti.remove(i));
        }
        da.ancora.detach();
        rifissa(a);
    }

    /** Stacca l'ancora di un punto che nessuna misura usa più. */
    private void libera(Punto3 punto) {
        if (esiste(punto)) return;
        punto.ancora.detach();
    }

    // ---- Riga in alto e pulsanti ----

    private static boolean puoScattare(Scena s) {
        // Le misure prese hanno già il loro valore: si scatta anche se il telefono ha perso l'orientamento, e in quel caso
        // sulla foto non si segnano gli estremi. Con un punto solo fissato si aspetta il secondo, finché lo si può trovare
        return !s.sposta && (!s.aperto || !s.segue);
    }

    /** Riga in alto e pulsanti: si toccano solo quando qualcosa cambia. */
    private void aggiornaComandi(Scena s) {
        final String testo;
        // Le misure prese si leggono qui con il loro valore: sullo schermo la linea può non vedersi più, la misura c'è
        StringBuilder valori = new StringBuilder();
        for (int i = 0; i < s.quanti; i++) valori.append(i > 0 ? " · " : "").append(QuoteView.misura(s.segmenti[i * 6 + 4]));
        String prese = s.quanti == 1 ? "La misura presa (" + valori + ") resta salvata" : "Le " + s.quanti + " misure prese (" + valori + ") restano salvate";
        if (s.calibra >= 100) calibraFatta = SystemClock.uptimeMillis();
        String viaggio = "Sei in movimento: così le misure non reggono. Fermati per misurare";
        if (s.calibra >= 0 && s.calibra < 100) testo = "Calibrazione " + s.calibra + "%: gira piano su te stesso inquadrando tutta la stanza, pavimento e pareti. Tocca CAL per fermarla";
        else if (SystemClock.uptimeMillis() - calibraFatta < 2500) testo = "Calibrazione fatta: ora misura";
        else if (!s.segue) {
            String perche = s.motivo != null ? s.motivo : "Muovi piano il telefono per riconoscere la superficie";
            if (s.quanti > 0) testo = prese + ": puoi scattare. " + (s.inMovimento ? "Sei in movimento, il telefono non segue lo spazio" : perche);
            else if (s.inMovimento) testo = viaggio;
            else testo = perche;
        } else if (s.sposta) testo = s.spostaSuSuperficie ? "Immagine ferma: porta il punto dove vuoi e alza il dito" : "Qui non trovo una superficie: riporta il dito sull'oggetto";
        else if (s.inMovimento && s.quanti == 0 && !s.aperto) testo = viaggio;
        else if (s.sagoma != null && s.sagomaCirca) testo = "Oggetto lontano: misure indicative. Scatta per salvarle, o avvicinati per misure precise";
        else if (s.sagoma != null && s.sagomaDaAffinare) testo = "Oggetto riconosciuto: sposta un poco il telefono di lato per misure più precise, poi scatta";
        else if (s.sagoma != null) testo = (s.sagomaAffinata ? "Oggetto riconosciuto, misure verificate" : "Oggetto riconosciuto") + ": scatta per salvarne le misure, o tocca «Prendi questa forma» per ritoccarle";
        else if (!s.mira) testo = s.senzaDistanza ? "Vedo l'oggetto ma non quanto è lontano: muovi piano il telefono di lato, o avvicinati" : "Muovi piano il telefono per riconoscere la superficie";
        else if (s.avviso == Scena.AVVISO_INCERTA) testo = "Superficie ancora incerta: muovi piano il telefono di lato";
        else if (s.avviso == Scena.AVVISO_LONTANO) testo = "Avvicinati: da lontano la misura è meno precisa";
        else if (s.avviso == Scena.AVVISO_VICINO) testo = "Allontanati un poco";
        else if (s.avviso == Scena.AVVISO_RADENTE) testo = "Mettiti più di fronte alla superficie";
        else if (s.aperto) testo = "Porta il mirino sul secondo punto e premi +";
        else if (s.quanti == 0) testo = "Porta il mirino sul primo punto e premi +";
        else if (s.perse > 0) testo = prese + ", anche dove la linea non si vede più. Aggiungine un'altra o scatta";
        else if (s.daAgganciare > 0) testo = (s.quanti == 1 ? "Misura presa" : s.quanti + " misure prese") + ". Sposta un poco il telefono di lato: la attacco alla superficie";
        else testo = s.quanti + (s.quanti == 1 ? " misura presa" : " misure prese") + ". Trascina un punto per ritoccarlo, aggiungine un'altra o scatta";

        // Un avviso che dura un fotogramma o due farebbe solo lampeggiare la riga: la si cambia quando il testo nuovo regge
        if (testo.equals(testoProposto)) {
            if (fotogrammiTesto < 1000) fotogrammiTesto++;
        } else {
            testoProposto = testo;
            fotogrammiTesto = 0;
        }
        if (fotogrammiTesto >= 4 || testoMostrato.isEmpty()) testoMostrato = testo;
        final String riga = testoMostrato;

        // Il + resta acceso anche se la mira manca per un attimo: chi lo sta già premendo non deve perdere il tocco,
        // e il punto viene comunque dai fotogrammi di prima
        final boolean puoSegnare = !s.sposta && s.segue && (s.mira || SystemClock.uptimeMillis() - ultimaMira <= 300);
        final boolean puoAnnullare = !s.sposta && (s.aperto || s.quanti > 0);
        final boolean puoScattare = puoScattare(s);
        // Una forma solo indicativa non si prende per ritoccarla: i suoi punti starebbero su un piano supposto
        final boolean puoPrendere = s.sagoma != null && s.sagomaPronta && !s.sagomaCirca && !s.sposta && s.segue;
        String chiave = riga + puoSegnare + puoAnnullare + puoScattare + puoPrendere;
        if (chiave.equals(chiaveComandi)) return;
        chiaveComandi = chiave;
        runOnUiThread(() -> {
            if (inChiusura) return;
            stato.setText(riga);
            piu.setEnabled(puoSegnare);
            annulla.setEnabled(puoAnnullare);
            scatto.setEnabled(puoScattare);
            forma.setVisibility(puoPrendere ? View.VISIBLE : View.GONE);
        });
    }

    // ---- Scatto ----

    private static JSONArray terna(float[] v) throws Exception {
        return new JSONArray().put((double) v[0]).put((double) v[1]).put((double) v[2]);
    }

    /** Legge l'immagine appena disegnata, senza mirino né quote, e chiude restituendo foto e misure. */
    private void cattura(Scena s) {
        inChiusura = true;
        try {
            int w = larghezza;
            int h = altezza;
            // Della scena si tiene solo il riquadro del formato scelto, che sta al centro
            final int quale = formato;
            int[] r = new int[4];
            Formato.riquadro(quale, w, h, r);
            final int sinistra = r[0];
            final int alto = r[1];
            final int larga = r[2];
            final int alta = r[3];
            ByteBuffer punti = ByteBuffer.allocateDirect(larga * alta * 4).order(ByteOrder.nativeOrder());
            // La scheda grafica conta le righe dal basso
            GLES20.glReadPixels(sinistra, h - alto - alta, larga, alta, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, punti);
            punti.rewind();
            Bitmap grezza = Bitmap.createBitmap(larga, alta, Bitmap.Config.ARGB_8888);
            grezza.copyPixelsFromBuffer(punti);
            // La scheda grafica consegna le righe dal basso verso l'alto
            android.graphics.Matrix capovolgi = new android.graphics.Matrix();
            capovolgi.preScale(1f, -1f);
            Bitmap foto = Bitmap.createBitmap(grezza, 0, 0, larga, alta, capovolgi, false);
            grezza.recycle();

            final File file = new File(getCacheDir(), "misura-ar.jpg");
            try (FileOutputStream uscita = new FileOutputStream(file)) {
                foto.compress(Bitmap.CompressFormat.JPEG, 92, uscita);
            }
            foto.recycle();

            final JSONArray misure = new JSONArray();
            if (s.quanti == 0 && s.sagoma != null && s.sagomaPronta) {
                // Nessuna misura presa a mano, e sullo schermo c'è la forma riconosciuta con le sue misure: si salvano
                // quelle, larghezza poi altezza, come quando uno scanner prende da solo i bordi del foglio
                int[] fine = { 1, 3 };
                float[] valori = { s.sagomaLargo, s.sagomaAlto };
                for (int i = 0; i < 2; i++) {
                    JSONObject m = new JSONObject();
                    m.put("cm", s.sagomaCirca ? Math.round(valori[i]) : Math.round(valori[i] * 10f) / 10.0);
                    // Una misura indicativa resta segnata come tale nella scheda e nel PDF
                    if (s.sagomaCirca) m.put("circa", true);
                    int f = fine[i];
                    float ax = (s.sagoma[0] - sinistra) / larga;
                    float ay = (s.sagoma[1] - alto) / alta;
                    float bx = (s.sagoma[f * 2] - sinistra) / larga;
                    float by = (s.sagoma[f * 2 + 1] - alto) / alta;
                    float[] pa = new float[3];
                    float[] pb = new float[3];
                    angoloForma(0, pa);
                    angoloForma(f, pb);
                    if (dentro(ax) && dentro(ay) && dentro(bx) && dentro(by) && finito(pa) && finito(pb)) {
                        m.put("a", new JSONObject().put("x", ax).put("y", ay));
                        m.put("b", new JSONObject().put("x", bx).put("y", by));
                        JSONObject spazio = new JSONObject().put("a", terna(pa)).put("b", terna(pb));
                        if (finito(formaNormale)) spazio.put("na", terna(formaNormale)).put("nb", terna(formaNormale));
                        m.put("spazio", spazio);
                    }
                    misure.put(m);
                }
            }
            for (int i = 0; i < s.quanti; i++) {
                int k = i * 6;
                JSONObject m = new JSONObject();
                m.put("cm", Math.round(s.segmenti[k + 4] * 10f) / 10.0);
                float ax = (s.segmenti[k] - sinistra) / larga;
                float ay = (s.segmenti[k + 1] - alto) / alta;
                float bx = (s.segmenti[k + 2] - sinistra) / larga;
                float by = (s.segmenti[k + 3] - alto) / alta;
                // Gli estremi si disegnano sulla foto solo se sono quelli veri e ci stanno dentro
                int entrambi = Scena.VERO_A | Scena.VERO_B;
                boolean veri = ((int) s.segmenti[k + 5] & entrambi) == entrambi;
                if (veri && dentro(ax) && dentro(ay) && dentro(bx) && dentro(by)) {
                    m.put("a", new JSONObject().put("x", ax).put("y", ay));
                    m.put("b", new JSONObject().put("x", bx).put("y", by));
                    // Gli stessi estremi nello spazio, con la superficie su cui poggiano: servono a ritoccarli sulla foto
                    Punto3[] coppia = segmenti.get(i);
                    if (finito(coppia[0].p) && finito(coppia[1].p)) {
                        JSONObject spazio = new JSONObject().put("a", terna(coppia[0].p)).put("b", terna(coppia[1].p));
                        if (finito(coppia[0].n)) spazio.put("na", terna(coppia[0].n));
                        if (finito(coppia[1].n)) spazio.put("nb", terna(coppia[1].n));
                        m.put("spazio", spazio);
                    }
                }
                misure.put(m);
            }
            // Come il telefono guardava la scena in questo fotogramma: porta un punto dello spazio sulla foto
            // La foto è il centro dell'immagine: la matrice si allarga di quanto si è tagliato, in orizzontale e in verticale
            final JSONArray comeGuardava = new JSONArray();
            if (s.segue && finito(vp)) {
                float kx = (float) w / larga;
                float ky = (float) h / alta;
                for (int i = 0; i < 16; i++) comeGuardava.put((double) (vp[i] * (i % 4 == 0 ? kx : i % 4 == 1 ? ky : 1f)));
            }

            runOnUiThread(() -> {
                Intent esito = new Intent().putExtra(FORMATO, Formato.NOMI[quale]);
                esito.putExtra(FOTO, file.getAbsolutePath());
                esito.putExtra(LARGHEZZA, larga);
                esito.putExtra(ALTEZZA, alta);
                esito.putExtra(MISURE, misure.toString());
                if (comeGuardava.length() == 16) esito.putExtra(VISTA, comeGuardava.toString());
                // La posizione migliore degli ultimi secondi, letta mentre si misurava
                Localizzatore.Punto dove = Localizzatore.migliore();
                if (dove != null) {
                    double quota = dove.altitudine == null ? Double.NaN : dove.altitudine;
                    esito.putExtra(POSIZIONE, new double[] { dove.lat, dove.lon, dove.precisione, quota });
                }
                float direzione = bussola.direzione(dove);
                if (!Float.isNaN(direzione)) esito.putExtra(DIREZIONE, direzione);
                setResult(RESULT_OK, esito);
                finish();
            });
        } catch (Throwable e) {
            Log.e(TAG, "Scatto fallito", e);
            runOnUiThread(() -> esci("La foto non è stata salvata."));
        }
    }

    private static boolean dentro(float v) {
        return v >= 0f && v <= 1f;
    }
}
