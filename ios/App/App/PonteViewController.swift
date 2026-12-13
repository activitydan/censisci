import UIKit
import Capacitor

/// La pagina dell'app con, in più, il ponte verso le funzioni del telefono (posizione, misuratore, PDF).
class PonteViewController: CAPBridgeViewController {
    override open func capacitorDidLoad() {
        bridge?.registerPluginInstance(RilievoPlugin())
    }

    override var supportedInterfaceOrientations: UIInterfaceOrientationMask { .portrait }
}
