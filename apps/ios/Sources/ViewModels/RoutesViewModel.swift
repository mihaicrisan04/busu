import Combine
import Foundation

@MainActor
final class RoutesViewModel: ObservableObject {
    @Published var routes: [LocalRoute] = []
    @Published var filteredRoutes: [LocalRoute] = []
    @Published var searchText = ""
    @Published var selectedType: Int?

    private weak var repository: TransitDataRepository?
    private var cancellables = Set<AnyCancellable>()

    func bind(to repository: TransitDataRepository) {
        self.repository = repository
        repository.$routes
            .sink { [weak self] routes in
                self?.routes = routes
                self?.applyFilter()
            }
            .store(in: &cancellables)
    }

    func applyFilter() {
        var result = routes

        if let type = selectedType {
            result = result.filter { $0.routeType == type }
        }

        if !searchText.isEmpty {
            result = result.filter {
                $0.shortName.localizedCaseInsensitiveContains(searchText) ||
                    $0.longName.localizedCaseInsensitiveContains(searchText)
            }
        }

        filteredRoutes = result
    }

    func setTypeFilter(_ type: Int?) {
        selectedType = type
        applyFilter()
    }
}
