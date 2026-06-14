import SwiftUI

/// Quick-glance schedules tab — for users who just want timetables without the
/// map. Scaffold for now; a real timetable browser lands in a later plan.
struct SchedulesView: View {
    var body: some View {
        NavigationStack {
            List {}
                .navigationTitle("Schedules")
                .overlay {
                    ContentUnavailableView(
                        "Schedules coming soon",
                        systemImage: "clock",
                        description: Text("Quick timetables for every line will live here.")
                    )
                }
        }
    }
}
