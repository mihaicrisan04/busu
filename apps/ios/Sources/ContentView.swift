import SwiftUI

struct ContentView: View {
    var body: some View {
        VStack(spacing: 12) {
            Image(systemName: "bus.fill")
                .font(.system(size: 48))
            Text("Busu Cluj")
                .font(.largeTitle.bold())
            Text("Real-time transit for Cluj-Napoca")
                .foregroundStyle(.secondary)
        }
        .padding()
    }
}

#Preview {
    ContentView()
}
