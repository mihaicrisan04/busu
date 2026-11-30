import Foundation

/// Outbound links, in one place. All pages are live on busu-cluj.app, in the
/// language the app runs in (Romanian at the root, English under /en).
enum AppLinks {
    private static let site = Bundle.main.preferredLocalizations.first == "ro"
        ? "https://busu-cluj.app"
        : "https://busu-cluj.app/en"
    static let help = "\(site)/help"
    static let privacy = "\(site)/privacy"
    static let terms = "\(site)/terms"
    static let changelog = URL(string: "\(site)/changelog")!
    static let supportEmail = "mihai@busu-cluj.app"

    /// `mailto:` prefilled with a subject and the app version, so feedback
    /// arrives with the build already attached.
    static func feedback(version: String) -> String {
        let subject = "Busu Cluj feedback"
        let body = "\n\nApp version: \(version)"
        let query = [("subject", subject), ("body", body)]
            .compactMap { key, value in
                value.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed)
                    .map { "\(key)=\($0)" }
            }
            .joined(separator: "&")
        return "mailto:\(supportEmail)?\(query)"
    }
}
