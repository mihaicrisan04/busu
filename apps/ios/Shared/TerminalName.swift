import Foundation

/// Short display names for the scraped CTP terminals ("Disp. Zorilor" → "Zorilor",
/// "P-ta Garii Noi" → "P-ța Garii Noi", "M-Primaria Dezmir Pl." → "Primaria Dezmir").
/// A stopgap until the backend carries curated names (BUSU-46).
enum TerminalName {
    static func display(_ raw: String) -> String {
        var name = raw.trimmingCharacters(in: .whitespaces)
        for prefix in ["Disp. ", "Disp.", "M-"] where name.hasPrefix(prefix) {
            name.removeFirst(prefix.count)
        }
        for suffix in [" Pl.", " Pl"] where name.hasSuffix(suffix) {
            name.removeLast(suffix.count)
        }
        for square in ["P-ta. ", "P-ta "] where name.hasPrefix(square) {
            name = "P-ța " + name.dropFirst(square.count)
        }
        if name.count > 3, name == name.uppercased() {
            name = name.capitalized
        }
        return name.trimmingCharacters(in: .whitespaces)
    }
}
