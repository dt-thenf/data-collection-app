import SwiftUI

@main
struct ActivityHumanApp: App {
    @StateObject private var model = AppModel()
    @Environment(\.scenePhase) private var scenePhase
    var body: some Scene {
        WindowGroup {
            RootView().environmentObject(model)
                .onChange(of: scenePhase) { phase in if phase == .background { model.backgrounded() } }
        }
    }
}
