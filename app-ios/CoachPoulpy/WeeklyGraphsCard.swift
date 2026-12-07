import SwiftUI
import Shared

/// Chart colours from the You mockup. Ember stays for Poulpy's grumpy side, so the distance chart is deep blue.
private enum GraphColor {
    static let timePast = Color(light: 0x7FCBF0, dark: 0x0C4A73)
    static let distanceCurrent = Color(light: 0x0C4A73, dark: 0xCDEBFA)
    static let distancePast = Color(light: 0xB6C4D0, dark: 0x374555)
}

/// One of You's Weekly graphs, each its own block: the active time chart or the distance chart, in a card with its own scale.
/// A bar per day, month or year following the period, the current one last in the stronger colour. The card has an info
/// button at its top right with the notes. With no session in the period the block shows Poulpy's empty state when `showEmpty`
/// (the first graph that shows) and nothing otherwise, so two graphs never repeat it.
struct WeeklyGraphCard: View {
    let block: StatBlock
    let bars: PeriodBars
    let showEmpty: Bool
    @Environment(\.unitSystem) private var units

    var body: some View {
        let items = bars.bars
        // The steps chart also has the steps counted outside sessions.
        if items.allSatisfy({ $0.sessions == 0 && (block != StatBlock.stepsGraph || $0.steps == 0) }) {
            if showEmpty {
                EmptyState(title: Text("you.graphsEmptyTitle"), message: Text("you.graphsEmptyBody"), image: "PoulpyMoodHappy")
            }
        } else if block == StatBlock.stepsGraph {
            stepsCard(items)
        } else if block == StatBlock.timeGraph {
            timeCard(items)
        } else {
            distanceCard(items)
        }
    }

    private func timeCard(_ items: [ChartBar]) -> some View {
        let topSeconds = ChartScale.shared.niceTopSeconds(seconds: items.map { $0.activeSeconds }.max() ?? 0)
        return GraphCard(
            heading: L("you.blockGraphTime"), title: L("you.graphsTime\(suffix)"), info: infoText, labels: items.map(barLabel),
            values: items.map { Double($0.activeSeconds) }, top: Double(topSeconds),
            tick: { compactTime(Int64($0)) }, empty: nil,
            current: PoulpyColor.primary, past: GraphColor.timePast
        )
    }

    /// Steps are drawn like the time chart, in the primary blue.
    private func stepsCard(_ items: [ChartBar]) -> some View {
        let steps = items.map { Double($0.steps) }
        return GraphCard(
            heading: L("you.blockGraphSteps"), title: L("you.graphsSteps\(suffix)"), info: infoText, labels: items.map(barLabel),
            values: steps, top: ChartScale.shared.niceTop(value: steps.max() ?? 0),
            tick: { compactCount($0) }, empty: L("you.graphsNoSteps"),
            current: PoulpyColor.primary, past: GraphColor.timePast
        )
    }

    private func distanceCard(_ items: [ChartBar]) -> some View {
        let unitName = Units.shared.distance(meters: 1000, system: units, decimals: 1).unit
        let distances = items.map { Units.shared.distance(meters: $0.distanceMeters, system: units, decimals: 1).value }
        return GraphCard(
            heading: L("you.blockGraphDistance"), title: L("you.graphsDistance\(suffix) %@", unitName), info: infoText, labels: items.map(barLabel),
            values: distances, top: ChartScale.shared.niceTop(value: distances.max() ?? 0),
            tick: { $0.formatted(.number.precision(.fractionLength($0.truncatingRemainder(dividingBy: 1) == 0 ? 0 : 1))) },
            empty: L("you.graphsNoDistance"),
            current: GraphColor.distanceCurrent, past: GraphColor.distancePast
        )
    }

    private var infoText: String {
        guard let first = bars.bars.first?.startMillis, let last = bars.bars.last?.startMillis else { return "" }
        if bars.unit == BarUnit.day { return L("you.graphsInfoDay %@ %@", dayMonth(first), dayMonth(last)) }
        if bars.unit == BarUnit.month { return L("you.graphsInfoMonth %@ %@", monthYear(first), monthYear(last)) }
        return L("you.graphsInfoYear %@", yearOf(first))
    }

    /// The end of a title's key: Day, Month or Year.
    private var suffix: String {
        if bars.unit == BarUnit.day { return "Day" }
        if bars.unit == BarUnit.month { return "Month" }
        return "Year"
    }

    /// The short label under a bar: the weekday letter (the day of the month when there are many days), the month letter or the year.
    private func barLabel(_ bar: ChartBar) -> String {
        let date = Date(timeIntervalSince1970: TimeInterval(bar.startMillis) / 1000)
        let calendar = Calendar.current
        if bars.unit == BarUnit.day {
            return bars.bars.count > manyBars ? String(calendar.component(.day, from: date)) : date.formatted(.dateTime.weekday(.narrow))
        }
        if bars.unit == BarUnit.month { return date.formatted(.dateTime.month(.narrow)) }
        return String(calendar.component(.year, from: date))
    }
}

/// Past this many bars the plot packs them tight and labels only every `labelEvery`th one, counting back from the current.
private let manyBars = 12
private let labelEvery = 7

/// One chart in its own card: the title and the info button, then the plot, or [empty] when it has nothing to draw.
private struct GraphCard: View {
    let heading: String
    let title: String
    let info: String
    let labels: [String]
    let values: [Double]
    let top: Double
    let tick: (Double) -> String
    let empty: String?
    let current: Color
    let past: Color
    @State private var infoOpen = false

    private let plotHeight: CGFloat = 96
    private var gap: CGFloat { values.count > manyBars ? 2 : 6 }
    private let scaleWidth: CGFloat = 44

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .center) {
                Text(title).font(.poulpy(.footnote).weight(.semibold)).foregroundStyle(PoulpyColor.onSurface)
                Spacer(minLength: 0)
                Button { infoOpen.toggle() } label: {
                    LucideIcon(.info, size: 20).frame(width: 44, height: 44)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(Text("you.graphsInfo"))
            }
            .padding(.leading, 16)
            .padding(.trailing, 4)
            .padding(.top, 2)
            Group {
                if let empty, values.allSatisfy({ $0 == 0 }) {
                    Text(empty).font(.poulpy(.subheadline)).foregroundStyle(PoulpyColor.onSurfaceVariant)
                } else {
                    plot
                }
            }
            .padding(EdgeInsets(top: 0, leading: 16, bottom: 14, trailing: 16))
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(PoulpyColor.surface, in: RoundedRectangle(cornerRadius: PoulpyRadius.lg))
        .overlay(RoundedRectangle(cornerRadius: PoulpyRadius.lg).stroke(PoulpyColor.outline))
        .overlay(alignment: .topTrailing) {
            if infoOpen { infoBubble.padding(.top, 48).padding(.trailing, 4) }
        }
        .zIndex(infoOpen ? 1 : 0)
    }

    /// The notes the card keeps out of sight: the span the bars cover and how to read them.
    private var infoBubble: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(heading).font(.poulpy(.subheadline).weight(.heavy))
            Text(info).font(.poulpy(.subheadline)).foregroundStyle(PoulpyColor.onSurfaceVariant)
        }
        .frame(width: 240, alignment: .leading)
        .padding(PoulpySpace.md)
        .background(PoulpyColor.surface, in: RoundedRectangle(cornerRadius: PoulpyRadius.md))
        .overlay(RoundedRectangle(cornerRadius: PoulpyRadius.md).stroke(PoulpyColor.outline))
        .shadow(color: .black.opacity(0.18), radius: 12, y: 6)
        .onTapGesture { infoOpen = false }
    }

    /// A scale on the left with gridlines at 0, half and the top, a bar per entry and its label below.
    private var plot: some View {
        let description = values.indices.map { "\(labels[$0]): \(tick(values[$0]))" }.joined(separator: ", ")
        return VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .top, spacing: 8) {
                VStack(alignment: .trailing) {
                    Text(tick(top))
                    Spacer(minLength: 0)
                    Text(tick(top / 2))
                    Spacer(minLength: 0)
                    Text(tick(0))
                }
                .font(.poulpy(.caption2))
                .foregroundStyle(PoulpyColor.onSurfaceVariant)
                .lineLimit(1)
                .frame(width: scaleWidth, height: plotHeight, alignment: .trailing)
                ZStack(alignment: .bottom) {
                    VStack(spacing: 0) {
                        ForEach(0..<3, id: \.self) { line in
                            Rectangle().fill(PoulpyColor.outline).frame(height: 1)
                            if line < 2 { Spacer(minLength: 0) }
                        }
                    }
                    HStack(alignment: .bottom, spacing: gap) {
                        ForEach(values.indices, id: \.self) { index in
                            RoundedRectangle(cornerRadius: 4)
                                .fill(index == values.count - 1 ? current : past)
                                .frame(height: values[index] > 0 ? max(plotHeight * min(values[index] / top, 1), 2) : 0)
                                .frame(maxWidth: .infinity)
                        }
                    }
                }
                .frame(height: plotHeight)
            }
            HStack(spacing: gap) {
                ForEach(labels.indices, id: \.self) { index in
                    Text((labels.count - 1 - index) % (labels.count > manyBars ? labelEvery : 1) == 0 ? labels[index] : "")
                        .font(.poulpy(.caption2).weight(.heavy))
                        .foregroundStyle(PoulpyColor.onSurfaceVariant)
                        .lineLimit(1)
                        .fixedSize()
                        .frame(maxWidth: .infinity)
                }
            }
            .padding(.leading, scaleWidth + 8)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(verbatim: "\(title). \(description)"))
    }
}

private func date(_ millis: Int64) -> Date { Date(timeIntervalSince1970: TimeInterval(millis) / 1000) }

/// "24 Oct", in the user's order.
private func dayMonth(_ millis: Int64) -> String { date(millis).formatted(.dateTime.day().month(.abbreviated)) }

/// "Nov 2025", in the user's order.
private func monthYear(_ millis: Int64) -> String { date(millis).formatted(.dateTime.month(.abbreviated).year()) }

/// "2026".
private func yearOf(_ millis: Int64) -> String { date(millis).formatted(.dateTime.year()) }

/// An active time to the second, such as "4 s", "12 min 30 s" or "1 h 5 min": every unit that is not zero.
func activeTime(_ seconds: Int64) -> String {
    var parts: [String] = []
    if seconds / 3600 > 0 { parts.append(L("you.timeHours %lld", seconds / 3600)) }
    if seconds % 3600 / 60 > 0 { parts.append(L("history.minutes %lld", seconds % 3600 / 60)) }
    if seconds % 60 > 0 { parts.append(L("you.timeSeconds %lld", seconds % 60)) }
    return parts.isEmpty ? L("you.timeSeconds %lld", Int64(0)) : parts.joined(separator: " ")
}

/// The same to the second, short enough for a bar: "4 s", then "12:30", then "1:05:03".
private func compactTime(_ seconds: Int64) -> String {
    if seconds < 60 { return L("you.timeSeconds %lld", seconds) }
    if seconds < 3600 { return String(format: "%lld:%02lld", seconds / 60, seconds % 60) }
    return String(format: "%lld:%02lld:%02lld", seconds / 3600, seconds % 3600 / 60, seconds % 60)
}

/// A localized string with printf-style arguments, as in Localizable.strings.
private func L(_ key: String, _ args: CVarArg...) -> String {
    String(format: NSLocalizedString(key, comment: ""), locale: Locale.current, arguments: args)
}

/// A step count short enough for the scale: "800", "6k", "1.5k", "2M".
private func compactCount(_ value: Double) -> String {
    let (scaled, suffix): (Double, String) = value >= 1_000_000 ? (value / 1_000_000, "M") : value >= 1_000 ? (value / 1_000, "k") : (value, "")
    let digits = scaled.truncatingRemainder(dividingBy: 1) == 0 ? 0 : 1
    return scaled.formatted(.number.precision(.fractionLength(digits))) + suffix
}
