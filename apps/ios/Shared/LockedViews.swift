import SwiftUI
import WidgetKit

/// A padlock with a frown, drawn on a 24-point grid. The face is cut out, so
/// the lock takes any fill and the lock screen's tint.
struct SadLock: Shape {
    func path(in rect: CGRect) -> Path {
        let shackle = Path(roundedRect: CGRect(x: 7.5, y: 3.5, width: 9, height: 14), cornerRadius: 4.5)
            .strokedPath(StrokeStyle(lineWidth: 2.4))
        let body = Path(roundedRect: CGRect(x: 4.5, y: 10, width: 15, height: 11.5), cornerRadius: 3.2)
        var face = Path()
        face.addEllipse(in: CGRect(x: 8.45, y: 13.55, width: 2.1, height: 2.1))
        face.addEllipse(in: CGRect(x: 13.45, y: 13.55, width: 2.1, height: 2.1))
        var mouth = Path()
        mouth.move(to: CGPoint(x: 9.6, y: 19.1))
        mouth.addQuadCurve(to: CGPoint(x: 14.4, y: 19.1), control: CGPoint(x: 12, y: 17.1))
        face.addPath(mouth.strokedPath(StrokeStyle(lineWidth: 1.3, lineCap: .round)))

        let lock = body.union(shackle).subtracting(face)
        let scale = min(rect.width, rect.height) / 24
        return lock.applying(
            CGAffineTransform(translationX: rect.midX - 12 * scale, y: rect.midY - 12 * scale).scaledBy(x: scale, y: scale)
        )
    }
}

/// A widget or Live Activity locked behind Busu+ (BUSU-122): what was set up
/// in the corner, the sad lock in the middle, one line under it.
struct LockedBoard: View {
    enum Size {
        case small, medium, large, activity
    }

    let title: String
    let message: LocalizedStringKey
    let size: Size

    var body: some View {
        VStack(spacing: 0) {
            Text(verbatim: title)
                .font(.system(size: titleSize, weight: .heavy, design: .rounded))
                .lineLimit(1)
                .frame(maxWidth: .infinity, alignment: .leading)
            Spacer(minLength: 4)
            SadLock()
                .fill(lockStyle)
                .frame(width: lockSize, height: lockSize)
            Text(message)
                .font(.system(size: messageSize, weight: .bold, design: .rounded))
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
                .lineLimit(size == .small ? 2 : 1)
                .minimumScaleFactor(0.8)
                .padding(.top, gap)
            Spacer(minLength: 0)
        }
        .accessibilityElement(children: .combine)
        .accessibilityHint(Text("Opens Busu+"))
    }

    private var lockStyle: AnyShapeStyle {
        size == .activity ? AnyShapeStyle(.tertiary) : AnyShapeStyle(Color(uiColor: .systemGray3))
    }

    private var titleSize: CGFloat {
        switch size {
        case .large: 19
        case .activity: 15
        case .small, .medium: 17
        }
    }

    private var lockSize: CGFloat {
        switch size {
        case .small: 58
        case .medium: 64
        case .large: 124
        case .activity: 52
        }
    }

    private var messageSize: CGFloat {
        switch size {
        case .small: 13
        case .medium: 16
        case .large: 17
        case .activity: 15
        }
    }

    private var gap: CGFloat {
        switch size {
        case .small: 10
        case .medium: 12
        case .large: 18
        case .activity: 8
        }
    }
}

extension LocalizedStringKey {
    static let widgetsLocked: LocalizedStringKey = "Sorry, widgets are a Busu+ thing"
    static let liveLocked: LocalizedStringKey = "Sorry, live tracking is a Busu+ thing"
}

// MARK: - Lock screen

/// A locked lock screen widget: the sad lock beside the line and terminal.
struct LockedRectangularBoard: View {
    let title: String

    var body: some View {
        HStack(spacing: 6) {
            SadLock()
                .frame(width: 34, height: 34)
            VStack(alignment: .leading, spacing: 1) {
                Text(verbatim: title)
                    .font(.system(size: 15, weight: .heavy, design: .rounded))
                    .lineLimit(1)
                    .minimumScaleFactor(0.8)
                Text(.widgetsLocked)
                    .font(.system(size: 12, weight: .bold, design: .rounded))
                    .foregroundStyle(.secondary)
                    .lineLimit(2)
                    .minimumScaleFactor(0.8)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .accessibilityElement(children: .combine)
        .accessibilityHint(Text("Opens Busu+"))
    }
}

/// The sad lock over the line number.
struct LockedCircularBoard: View {
    let line: String

    var body: some View {
        ZStack {
            AccessoryWidgetBackground()
            VStack(spacing: 1) {
                SadLock()
                    .frame(width: 30, height: 30)
                Text(verbatim: line)
                    .font(.system(size: 13, weight: .heavy, design: .rounded))
                    .minimumScaleFactor(0.6)
            }
            .padding(4)
        }
        .accessibilityElement(children: .combine)
        .accessibilityHint(Text("Opens Busu+"))
    }
}

/// Inline takes only an SF Symbol, so the plain lock: "25 · Busu+".
struct LockedInlineBoard: View {
    let line: String

    var body: some View {
        Label {
            Text(verbatim: "\(line) · Busu+")
        } icon: {
            Image(systemName: "lock.fill")
        }
    }
}
