import SwiftUI
import FirebaseCore

@main
struct iOSApp: App {
    @State private var isLoaded = false

    init() {
        FirebaseApp.configure()
        DoraiLiteRTBridgeInstaller.install()
    }

    var body: some Scene {
        WindowGroup {
            ZStack {
                Color("LaunchBackground")
                    .ignoresSafeArea()
                ContentView()
            }
        }
    }
}
