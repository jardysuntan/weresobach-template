import UIKit
import SwiftUI
import ComposeApp

struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

struct ContentView: View {
    var body: some View {
        // The ZStack's bottom layer paints the window backing color so iOS'
        // keyboard slide-up animation doesn't briefly reveal a white window
        // beneath the Compose view (which uses imePadding to make room).
        //
        // We need BOTH `.container` (so the Compose root extends behind the
        // status bar / home indicator) AND `.keyboard` (so SwiftUI does not
        // also shrink the Compose view by the keyboard inset — otherwise
        // SwiftUI's shrink + Compose's `Modifier.imePadding()` stack and
        // leave a keyboard-height gap between the focused field and the
        // keyboard top).
        ZStack {
            Color(UIColor.systemBackground)
                .ignoresSafeArea()
            ComposeView()
                .ignoresSafeArea(.container, edges: .all)
                .ignoresSafeArea(.keyboard, edges: .bottom)
        }
    }
}
