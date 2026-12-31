import SwiftUI
import Shared

/// Word Power on iPhone. The whole app, every screen and all the learning, is the shared Kotlin code
/// (shared/); this only gives it a window.
@main
struct WordPowerApp: App {
    var body: some Scene {
        WindowGroup {
            SharedApp().ignoresSafeArea(.all)
        }
    }
}

private struct SharedApp: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController { MainViewControllerKt.MainViewController() }
    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
