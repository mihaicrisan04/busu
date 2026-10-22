import SwiftUI

/// News / service updates — its own navigation stack. Boilerplate for now;
/// scraped route-change notices will fill it in a later plan.
struct NewsView: View {
    var body: some View {
        NavigationStack {
            List {}
                .navigationTitle("News")
                .overlay {
                    ContentUnavailableView(
                        "No news yet",
                        systemImage: "newspaper",
                        description: Text("Route changes and service updates will show up here.")
                    )
                }
        }
    }
}
