import SwiftUI

/// `LineCard`'s geometry in blocks — what Search shows until the lines sync.
struct LineCardsSkeleton: View {
    var count = 8

    var body: some View {
        SkeletonRows(count: count) { index in
            HStack(spacing: DS.Space.card) {
                SkeletonLineNumber(size: 28, index: index)
                    .frame(width: 64, alignment: .leading)
                VStack(alignment: .leading, spacing: 2) {
                    SkeletonText(font: .headline, height: 11, fraction: Skeleton.width(index))
                    SkeletonText(font: .caption, height: 8, width: index.isMultiple(of: 2) ? 40 : 64)
                }
                Spacer(minLength: DS.Space.s)
            }
            .listCard()
        }
    }
}
