import SwiftUI
import Capacitor

public struct CapacitorView: UIViewControllerRepresentable {
    public func makeUIViewController(context: Context) -> PonteViewController {
        PonteViewController()
    }

    public func updateUIViewController(_ vc: PonteViewController, context: Context) {}
}
