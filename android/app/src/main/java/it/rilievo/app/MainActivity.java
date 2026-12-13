package it.rilievo.app;

import android.os.Bundle;
import androidx.activity.EdgeToEdge;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Misuratore AR, salvataggio e condivisione del PDF
        registerPlugin(RilievoPlugin.class);
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
    }

    /**
     * La posizione si accende appena l'app è davanti, non quando si apre la fotocamera:
     * i satelliti hanno bisogno di tempo, e allo scatto devono essere già agganciati.
     * Senza permesso non fa niente: il permesso si chiede alla prima foto.
     */
    @Override
    public void onStart() {
        super.onStart();
        Localizzatore.avvia(this, Localizzatore.APP);
    }

    @Override
    public void onStop() {
        Localizzatore.ferma(Localizzatore.APP);
        super.onStop();
    }
}
