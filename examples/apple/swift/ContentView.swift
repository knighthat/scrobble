import SwiftUI
import ScrobbleExample

// A screen for an iOS, macOS, tvOS or watchOS app. Keep the token in the Keychain in an app of
// yours, the library holds it in memory only and wants it again on every start.
struct ContentView: View {

    private let demo = ScrobbleDemo()

    @State private var token = ""
    @State private var status = "Signed out"

    var body: some View {
        VStack(spacing: 12) {
            SecureField("ListenBrainz user token", text: $token)
            Button("Sign in") {
                demo.signIn(token: token) { status = "Sign in: \($0)" }
            }
            Button("Play") {
                demo.play()
                status = "Playing, it counts after 35 seconds"
            }
            Button("Pause") {
                demo.pause()
                status = "Paused"
            }
            Button("Send now") {
                demo.sendNow { status = $0 }
            }
            Text(status)
        }
        .padding()
    }
}
