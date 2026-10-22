import AppKit
import CoreText
import Foundation

var exports: [String: Any] = [:]
for (weightName, weight) in [("black", NSFont.Weight.black), ("heavy", NSFont.Weight.heavy)] {
let rounded = NSFont.systemFont(ofSize: 1000, weight: weight).fontDescriptor.withDesign(.rounded)!
let font = NSFont(descriptor: rounded, size: 1000)!
exports[weightName + "-font"] = font.fontName
for text in ["B", "b", "u", "s", "bu", "su"] {
    let line = CTLineCreateWithAttributedString(NSAttributedString(string: text, attributes: [.font: font]))
    let combined = CGMutablePath()
    for run in CTLineGetGlyphRuns(line) as! [CTRun] {
        let count = CTRunGetGlyphCount(run)
        var glyphs = [CGGlyph](repeating: 0, count: count)
        var positions = [CGPoint](repeating: .zero, count: count)
        CTRunGetGlyphs(run, CFRange(location: 0, length: 0), &glyphs)
        CTRunGetPositions(run, CFRange(location: 0, length: 0), &positions)
        for i in 0..<count {
            if let path = CTFontCreatePathForGlyph(font as CTFont, glyphs[i], nil) {
                combined.addPath(path, transform: CGAffineTransform(translationX: positions[i].x, y: positions[i].y))
            }
        }
    }
    let bounds = combined.boundingBoxOfPath
    var flip = CGAffineTransform(a: 1, b: 0, c: 0, d: -1, tx: -bounds.minX, ty: bounds.maxY)
    let normalized = combined.copy(using: &flip)!
    var commands: [String] = []
    func point(_ p: CGPoint) -> String { String(format: "%.3f %.3f", p.x, p.y) }
    normalized.applyWithBlock { element in
        let item = element.pointee
        switch item.type {
        case .moveToPoint: commands.append("M" + point(item.points[0]))
        case .addLineToPoint: commands.append("L" + point(item.points[0]))
        case .addQuadCurveToPoint: commands.append("Q" + point(item.points[0]) + " " + point(item.points[1]))
        case .addCurveToPoint: commands.append("C" + point(item.points[0]) + " " + point(item.points[1]) + " " + point(item.points[2]))
        case .closeSubpath: commands.append("Z")
        @unknown default: fatalError("Unsupported path element")
        }
    }
    exports[weightName + "-" + text] = ["d": commands.joined(separator: " "), "width": bounds.width, "height": bounds.height]
}
}
let data = try JSONSerialization.data(withJSONObject: exports, options: [.prettyPrinted, .sortedKeys])
print(String(data: data, encoding: .utf8)!)
