package it.rilievo.app;

/** Quello che il misuratore ha calcolato per un fotogramma, già in punti dello schermo. */
final class Scena {

    static final int AVVISO_NESSUNO = 0;
    /** La superficie sotto il mirino è solo stimata: il punto può cadere lontano da quello vero. */
    static final int AVVISO_INCERTA = 1;
    static final int AVVISO_LONTANO = 2;
    static final int AVVISO_VICINO = 3;
    /** Il telefono guarda la superficie di taglio: un piccolo errore di mira diventa un grande errore sul punto. */
    static final int AVVISO_RADENTE = 4;

    /** Il telefono sa dov'è nello spazio. */
    boolean segue;
    /** Perché non lo sa, se non lo sa. */
    String motivo;

    /** Il mirino poggia su una superficie. */
    boolean mira;
    /** Il mirino si è agganciato a un punto già fissato. */
    boolean agganciato;
    float miraX;
    float miraY;
    /** Cerchio disteso sulla superficie, sotto il mirino o sotto il punto che si sta spostando: coppie x, y. Nullo se non si può disegnare. */
    float[] anello;
    /** Uno degli AVVISO_ qui sopra: quanto ci si può fidare del punto sotto il mirino. */
    int avviso;

    /** Nel sesto valore di una misura: il primo estremo è sullo schermo, e non il punto in cui la linea esce dalla vista. */
    static final int VERO_A = 1;
    static final int VERO_B = 2;
    /** Nel sesto valore di una misura: la linea si vede. */
    static final int LINEA = 4;

    /** Misure chiuse: per ognuna ax, ay, bx, by, centimetri, e che cosa se ne vede (0 se niente, altrimenti LINEA più VERO_A e VERO_B). */
    float[] segmenti = new float[0];
    /** Per ogni misura i numeri dei suoi due punti: dicono quale punto ha toccato il dito. */
    int[] numeri = new int[0];
    int quanti;

    /**
     * I quattro bordi di un cartello riconosciuti attorno al mirino, non ancora presi: coppie x, y a partire dall'angolo
     * in basso a sinistra, poi in basso a destra, in alto a destra, in alto a sinistra. Nullo se non ce ne sono.
     */
    float[] sagoma;
    /** La forma si propone con le sue misure. */
    boolean sagomaPronta;
    float sagomaLargo;
    float sagomaAlto;
    /** Le misure della forma sono solo indicative: il cartello è lontano, o non si sa com'è girato. */
    boolean sagomaCirca;
    /** Il contorno vero dell'oggetto riconosciuto, quando non è un rettangolo (un tondo, un triangolo): coppie x, y. */
    float[] contorno;
    /** Le misure della forma sono state corrette guardandola da più punti: sono le più precise che il telefono sa dare. */
    boolean sagomaAffinata;
    /** La forma aspetta che il telefono si sposti un poco per correggere le sue misure. */
    boolean sagomaDaAffinare;
    /** Calibrazione in corso: quanta ne è stata fatta, da 0 a 100. Meno uno se non è in corso. */
    int calibra = -1;
    /** Sotto il mirino si riconosce un cartello, ma non si sa quanto è lontano. */
    boolean senzaDistanza;
    /** Quante misure prese non si possono disegnare, perché il telefono non sa più dove sono i loro punti. */
    int perse;
    /** Quante misure aspettano che il telefono si sposti un poco per attaccarsi bene alla superficie. */
    int daAgganciare;
    /** Il telefono si sta spostando in fretta, come in auto: così le misure in realtà aumentata non reggono. */
    boolean inMovimento;

    /** Primo punto fissato, in attesa del secondo. */
    boolean aperto;
    boolean apertoVisibile;
    float apertoX;
    float apertoY;
    float cmAperto;
    int numeroAperto;

    /** Un punto già fissato sta seguendo il dito. */
    boolean sposta;
    int numeroSpostato;
    /** Sotto il dito c'è una superficie su cui appoggiarlo. */
    boolean spostaSuSuperficie;
    /** Il punto spostato si è agganciato a un altro punto. */
    boolean spostaAgganciato;
    float spostaX;
    float spostaY;
    /** Dove sta la lente mentre un punto segue il dito: centro e raggio. La lente è disegnata sotto le quote, che lì lasciano un buco. */
    float lenteX;
    float lenteY;
    float lenteRaggio;
}
