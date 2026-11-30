import SwiftUI

/// Settings → Appearance → App icon: every icon as a large tile. A tap wears
/// an icon that's yours, or opens Busu+ on the plan that unlocks it.
struct AppIconSettingsView: View {
    private var store: AppIconStore {
        .shared
    }

    private var access: PlusAccess {
        PlusStore.shared.access
    }

    /// Icons to buy only show where Busu+ can be bought.
    private var icons: [AppIcon] {
        AppIcon.all.filter { PlusPaywallPresenter.isAvailable || $0.isUnlocked(by: access) }
    }

    private let columns = [GridItem(.adaptive(minimum: 140), spacing: DS.Space.l, alignment: .top)]

    var body: some View {
        ScrollView {
            LazyVGrid(columns: columns, spacing: DS.Space.xl) {
                ForEach(icons) { icon in
                    AppIconTile(
                        icon: icon,
                        isSelected: icon == store.current,
                        isLocked: !icon.isUnlocked(by: access)
                    ) {
                        tapped(icon)
                    }
                }
            }
            .padding(.horizontal, DS.Space.xl)
            .padding(.vertical, DS.Space.l)
        }
        .toolbarTopFade()
        .background(Color(.systemGroupedBackground))
        .navigationTitle("App icon")
        .navigationBarTitleDisplayMode(.inline)
        .sensoryFeedback(.selection, trigger: store.current)
    }

    private func tapped(_ icon: AppIcon) {
        guard icon.isUnlocked(by: access) else {
            PlusPaywallPresenter.present(.cosmetic, plan: icon.unlockingPlan, slide: .icons)
            return
        }
        Task { await store.select(icon) }
    }
}

/// One icon: its art, its name and who it's for. The one in use wears a ring
/// and a check mark.
private struct AppIconTile: View {
    let icon: AppIcon
    let isSelected: Bool
    let isLocked: Bool
    let action: () -> Void

    private static let size: CGFloat = 112
    /// The gap between the art and the ring.
    private static let ringGap: CGFloat = 6

    var body: some View {
        Button(action: action) {
            VStack(spacing: DS.Space.s) {
                art
                Text(icon.name)
                    .font(.headline)
                    .foregroundStyle(.primary)
                badge
            }
            .frame(maxWidth: .infinity)
            .contentShape(.rect)
        }
        .buttonStyle(PressScaleStyle())
        .accessibilityAddTraits(isSelected ? .isSelected : [])
        .accessibilityHint(isLocked ? Text("Opens Busu+") : Text(verbatim: ""))
        .animation(DS.Motion.snappy, value: isSelected)
    }

    private var art: some View {
        icon.image
            .resizable()
            .frame(width: Self.size, height: Self.size)
            // the dark icons need an edge on a dark page
            .overlay { Self.shape(inset: 0).strokeBorder(Color(.separator), lineWidth: 1) }
            .padding(Self.ringGap)
            .overlay {
                if isSelected {
                    Self.shape(inset: -Self.ringGap).strokeBorder(Color.brandAccent, lineWidth: 3)
                }
            }
            .overlay(alignment: .bottomTrailing) {
                if isSelected {
                    Image(systemName: "checkmark.circle.fill")
                        .font(.title2.weight(.bold))
                        .foregroundStyle(.white, Color.brandAccent)
                        .background(Color(.systemGroupedBackground), in: .circle)
                        .transition(.scale.combined(with: .opacity))
                }
            }
            .accessibilityHidden(true)
    }

    @ViewBuilder
    private var badge: some View {
        let lock = isLocked ? "lock.fill" : nil
        switch icon.audience {
        case .everyone: EmptyView()
        case .plus: PlusBadge(text: Text(verbatim: "PLUS"), symbol: lock)
        case .lifetime: PlusBadge(text: Text("Lifetime"), isGold: true, symbol: lock)
        }
    }

    /// The Home Screen's icon shape, `inset` points in from the art's edge.
    private static func shape(inset: CGFloat) -> RoundedRectangle {
        RoundedRectangle(cornerRadius: (size - 2 * inset) * 0.225, style: .continuous)
    }
}
