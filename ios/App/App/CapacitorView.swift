import SwiftUI
import Capacitor

struct CapacitorView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> PonteViewController {
        PonteViewController()
    }

    func updateUIViewController(_ vc: PonteViewController, context: Context) {}
}
