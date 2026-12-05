import SwiftUI

/// The filter row both Library lists share: the pill search, a row of chips, then the
/// count line with an action at its right ("Clear filters", or the workouts' sort).
struct ListFilters<Chips: View, Action: View>: View {
    @Binding var query: String
    let placeholder: LocalizedStringKey
    let label: LocalizedStringKey
    let countLabel: String
    @ViewBuilder let chips: () -> Chips
    @ViewBuilder let action: () -> Action

    var body: some View {
        VStack(spacing: 0) {
            PillSearchField(query: $query, placeholder: placeholder, label: label)
                .padding(.horizontal, PoulpySpace.lg)
                .padding(.top, 8)
                .padding(.bottom, 12)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) { chips() }
                    .padding(.horizontal, PoulpySpace.lg)
            }
            HStack {
                Text(countLabel)
                    .font(.poulpy(.subheadline).weight(.bold))
                    .foregroundStyle(PoulpyColor.onSurfaceVariant)
                Spacer()
                action()
            }
            .frame(minHeight: 40)
            .padding(.leading, 24)
            .padding(.trailing, 20)
        }
    }
}

/// What a list or screen shows when nothing exists yet or nothing matches: Poulpy thinking beside a title and a line, in
/// a dashed outline with no fill, then one small secondary button (the `EmptyState` mockup).
struct EmptyState: View {
    let title: Text
    let message: Text
    var button: Text? = nil
    var icon: Lucide? = nil
    var image = "PoulpyPoseThinking"
    var action: () -> Void = {}

    var body: some View {
        HStack(alignment: .top, spacing: PoulpySpace.md) {
            Image(image)
                .resizable()
                .scaledToFit()
                .frame(width: 64, height: 58)
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: PoulpySpace.xs) {
                title
                    .font(.poulpy(.headline))
                    .foregroundStyle(PoulpyColor.onSurface)
                message
                    .font(.poulpy(.subheadline))
                    .foregroundStyle(PoulpyColor.onSurfaceVariant)
                if let button {
                    Button(action: action) {
                        HStack(spacing: 8) {
                            if let icon {
                                LucideIcon(icon, size: 16)
                            }
                            button
                        }
                    }
                    .buttonStyle(PoulpyButtonStyle(.secondary, size: .sm))
                    .padding(.top, PoulpySpace.sm)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .padding(PoulpySpace.md)
        .overlay(
            RoundedRectangle(cornerRadius: PoulpyRadius.lg)
                .strokeBorder(PoulpyColor.outline, style: StrokeStyle(lineWidth: 2, dash: [6, 4]))
        )
    }
}

/// The 44 high pill search with a 1.5 px outline, `primary` once something is typed, and a clear button.
struct PillSearchField: View {
    @Binding var query: String
    let placeholder: LocalizedStringKey
    let label: LocalizedStringKey

    var body: some View {
        HStack(spacing: 10) {
            LucideIcon(.search)
                .foregroundStyle(PoulpyColor.onSurfaceVariant)
                .accessibilityHidden(true)
            TextField(placeholder, text: $query)
                .font(PoulpyFont.body)
                .autocorrectionDisabled()
                .submitLabel(.search)
                .accessibilityLabel(Text(label))
            if !query.isEmpty {
                Button {
                    query = ""
                } label: {
                    LucideIcon(.x, size: 16)
                        .foregroundStyle(PoulpyColor.onSurfaceVariant)
                        .frame(width: 36, height: 36)
                        .background(PoulpyColor.surfaceVariant, in: Circle())
                }
                .buttonStyle(.plain)
                .accessibilityLabel(Text("exercises.clearSearch"))
            }
        }
        .padding(.leading, 18)
        .padding(.trailing, 6)
        .frame(height: PoulpySize.searchField)
        .background(PoulpyColor.surface, in: Capsule())
        .overlay(Capsule().stroke(query.isEmpty ? PoulpyColor.outline : PoulpyColor.primary, lineWidth: 1.5))
    }
}

/// The design-system chip: 36 high, pill; on = `primary`, off = 1.5 px `outline`.
struct PoulpyChip: View {
    let title: Text
    let selected: Bool
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            title
                .font(.poulpy(.subheadline).weight(selected ? .heavy : .bold))
                .padding(.horizontal, 16)
                .frame(height: PoulpySize.chip)
                .foregroundStyle(selected ? PoulpyColor.onPrimary : PoulpyColor.onSurface)
                .background(selected ? PoulpyColor.primary : PoulpyColor.surface, in: Capsule())
                .overlay(Capsule().stroke(selected ? Color.clear : PoulpyColor.outline, lineWidth: 1.5))
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(selected ? [.isSelected] : [])
    }
}

/// Lays its children out in rows, wrapping to the next row when one is full, like chips.
struct FlowLayout: Layout {
    var spacing: CGFloat = 8

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let rows = arrange(width: proposal.width ?? .infinity, subviews: subviews)
        let width = rows.map { $0.width }.max() ?? 0
        let height = rows.map { $0.height }.reduce(0, +) + spacing * CGFloat(max(rows.count - 1, 0))
        return CGSize(width: proposal.width ?? width, height: height)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        var y = bounds.minY
        for row in arrange(width: bounds.width, subviews: subviews) {
            var x = bounds.minX
            for index in row.indices {
                let size = subviews[index].sizeThatFits(.unspecified)
                subviews[index].place(at: CGPoint(x: x, y: y), proposal: ProposedViewSize(size))
                x += size.width + spacing
            }
            y += row.height + spacing
        }
    }

    private struct Row {
        var indices: [Int] = []
        var width: CGFloat = 0
        var height: CGFloat = 0
    }

    private func arrange(width: CGFloat, subviews: Subviews) -> [Row] {
        var rows = [Row()]
        for index in subviews.indices {
            let size = subviews[index].sizeThatFits(.unspecified)
            let gap = rows[rows.count - 1].indices.isEmpty ? 0 : spacing
            if rows[rows.count - 1].width + gap + size.width > width, !rows[rows.count - 1].indices.isEmpty {
                rows.append(Row())
            }
            let extra = rows[rows.count - 1].indices.isEmpty ? 0 : spacing
            rows[rows.count - 1].indices.append(index)
            rows[rows.count - 1].width += extra + size.width
            rows[rows.count - 1].height = max(rows[rows.count - 1].height, size.height)
        }
        return rows
    }
}
