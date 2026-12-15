import UIKit

/// The map's floating controls stacked in one glass capsule, a hairline between
/// each, as Apple Maps groups them. Glass on iOS 26, material before it.
final class MapControlCapsule: UIView {
    static let width: CGFloat = 44

    init(buttons: [UIButton]) {
        super.init(frame: .zero)
        translatesAutoresizingMaskIntoConstraints = false

        let background = Self.makeBackground()
        background.translatesAutoresizingMaskIntoConstraints = false
        background.layer.cornerRadius = Self.width / 2
        background.layer.cornerCurve = .continuous
        background.clipsToBounds = true
        addSubview(background)

        let stack = UIStackView()
        stack.axis = .vertical
        stack.alignment = .center
        stack.translatesAutoresizingMaskIntoConstraints = false
        for (index, button) in buttons.enumerated() {
            if index > 0 {
                stack.addArrangedSubview(Self.hairline())
            }
            button.translatesAutoresizingMaskIntoConstraints = false
            NSLayoutConstraint.activate([
                button.widthAnchor.constraint(equalToConstant: Self.width),
                button.heightAnchor.constraint(equalToConstant: Self.width)
            ])
            stack.addArrangedSubview(button)
        }
        background.contentView.addSubview(stack)

        NSLayoutConstraint.activate([
            background.leadingAnchor.constraint(equalTo: leadingAnchor),
            background.trailingAnchor.constraint(equalTo: trailingAnchor),
            background.topAnchor.constraint(equalTo: topAnchor),
            background.bottomAnchor.constraint(equalTo: bottomAnchor),
            stack.leadingAnchor.constraint(equalTo: background.contentView.leadingAnchor),
            stack.trailingAnchor.constraint(equalTo: background.contentView.trailingAnchor),
            stack.topAnchor.constraint(equalTo: background.contentView.topAnchor),
            stack.bottomAnchor.constraint(equalTo: background.contentView.bottomAnchor)
        ])

        if #unavailable(iOS 26) {
            layer.shadowColor = UIColor.black.cgColor
            layer.shadowOpacity = 0.12
            layer.shadowRadius = 6
            layer.shadowOffset = CGSize(width: 0, height: 2)
        }
    }

    override func layoutSubviews() {
        super.layoutSubviews()
        if #unavailable(iOS 26) {
            layer.shadowPath = UIBezierPath(roundedRect: bounds, cornerRadius: Self.width / 2).cgPath
        }
    }

    @available(*, unavailable)
    required init?(coder _: NSCoder) {
        fatalError("init(coder:) is not supported")
    }

    /// The map type button, which opens the map type sheet.
    static func mapTypeButton() -> UIButton {
        button(systemImage: "map", label: String(localized: "Map type"))
    }

    /// The locate button, which cycles user tracking.
    static func locationButton() -> UIButton {
        button(systemImage: "location", label: String(localized: "Show my location"))
    }

    /// A monochrome glyph button sized for a capsule row.
    private static func button(systemImage: String, label: String) -> UIButton {
        var config = UIButton.Configuration.plain()
        config.image = UIImage(systemName: systemImage)
        config.baseForegroundColor = .label
        let button = UIButton(configuration: config)
        button.accessibilityLabel = label
        return button
    }

    private static func makeBackground() -> UIVisualEffectView {
        if #available(iOS 26, *) {
            let glass = UIGlassEffect()
            glass.isInteractive = true
            return UIVisualEffectView(effect: glass)
        }
        return UIVisualEffectView(effect: UIBlurEffect(style: .systemMaterial))
    }

    private static func hairline() -> UIView {
        let line = UIView()
        line.backgroundColor = .separator
        line.translatesAutoresizingMaskIntoConstraints = false
        NSLayoutConstraint.activate([
            line.widthAnchor.constraint(equalToConstant: 24),
            line.heightAnchor.constraint(equalToConstant: 0.5)
        ])
        return line
    }
}
