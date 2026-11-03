import SwiftUI

/// Left-aligned wrapping layout — lays out subviews left to right, wrapping to a
/// new row when the proposed width runs out. Used for the timetable's minute
/// cells and a stop's connection chips. Sizing and placement share one row
/// breaker fed the same proposed width, so a subview never wraps at placement
/// time onto a row the measured height didn't count. With `maxRows`, subviews
/// past the last row go beyond the trailing edge, so a clipped layout keeps
/// one height.
struct FlowLayout: Layout {
    var spacing: CGFloat = 6
    var rowSpacing: CGFloat?
    var maxRows: Int?

    private struct Row {
        var items: [(index: Int, size: CGSize)] = []
        var width: CGFloat = 0
        var height: CGFloat = 0
    }

    func sizeThatFits(
        proposal: ProposedViewSize,
        subviews: Subviews,
        cache _: inout Void
    ) -> CGSize {
        let rows = rows(fitting: proposal.width, subviews: subviews).prefix(maxRows ?? .max)
        let height = rows.map(\.height).reduce(0, +) + CGFloat(max(rows.count - 1, 0)) * (rowSpacing ?? spacing)
        let width = rows.map(\.width).max() ?? 0
        return CGSize(width: proposal.width.map { min(width, $0) } ?? width, height: height)
    }

    func placeSubviews(
        in bounds: CGRect,
        proposal: ProposedViewSize,
        subviews: Subviews,
        cache _: inout Void
    ) {
        var y = bounds.minY
        let rows = rows(fitting: proposal.width, subviews: subviews)
        for row in rows.dropFirst(maxRows ?? .max) {
            for item in row.items {
                // past the trailing edge, for the caller to clip away
                subviews[item.index].place(at: CGPoint(x: bounds.maxX + item.size.width, y: bounds.minY), proposal: ProposedViewSize(item.size))
            }
        }
        for row in rows.prefix(maxRows ?? .max) {
            var x = bounds.minX
            for item in row.items {
                subviews[item.index].place(
                    at: CGPoint(x: x, y: y + (row.height - item.size.height) / 2),
                    anchor: .topLeading,
                    proposal: ProposedViewSize(item.size)
                )
                x += item.size.width + spacing
            }
            y += row.height + (rowSpacing ?? spacing)
        }
    }

    /// Half a point of slack absorbs pixel rounding of the measured widths.
    private func rows(fitting width: CGFloat?, subviews: Subviews) -> [Row] {
        let maxWidth = (width ?? .infinity) + 0.5
        var rows: [Row] = []
        var row = Row()
        for (index, subview) in subviews.enumerated() {
            let size = subview.sizeThatFits(.unspecified)
            let start = row.items.isEmpty ? 0 : row.width + spacing
            if !row.items.isEmpty, start + size.width > maxWidth {
                rows.append(row)
                row = Row()
            }
            row.width = (row.items.isEmpty ? 0 : row.width + spacing) + size.width
            row.height = max(row.height, size.height)
            row.items.append((index, size))
        }
        if !row.items.isEmpty {
            rows.append(row)
        }
        return rows
    }
}
