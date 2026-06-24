import SwiftUI
import UIKit

@main
struct iOSApp: App {
    init() {
        // Belt-and-suspenders for the keyboard-flash fix in ContentView:
        // make UIWindow's own background match the system background so any
        // frame the SwiftUI ZStack hasn't yet rendered still looks right.
        UIWindow.appearance().backgroundColor = .systemBackground
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
