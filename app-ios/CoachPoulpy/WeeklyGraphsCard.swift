import SwiftUI
import Shared

/// Chart colours from the You mockup. Ember stays for Poulpy's grumpy side, so the distance chart is deep blue.
private enum GraphColor {
    static let minutesPast = Color(light: 0x7FCBF0, dark: 0x0C4A73)
    static let distanceCurrent = Color(light: 0x0C4A73, dark: 0xCDEBFA)
    static let distancePast = Color(light: 0xB6C4D0, dark: 0x374555)
}

/// You's Weekly graphs: active minutes and distance as bars, a bar per day, week, month or year following the period, the
/// current one last in the stronger colour. The info button at the top right holds the notes; with no session in the period
/// the card shows Poulpy's empty state instead.
struct WeeklyGraphsCard: View {
    let bars: PeriodBars
    @Environment(\.unitSystem) private var units
    @State private var infoOpen = false

    var body: some View {
        let items = bars.bars
        if items.allSatisfy({ $0.sessions == 0 }) {
            EmptyState(title: Text("you.graphsEmptyTitle"), message: Text("you.graphsEmptyBody"), image: "PoulpyMoodHappy")
        } else {
            card(items)
        }
    }

    private func card(_ items: [ChartBar]) -> some View {
        let labels = items.map(barLabel)
        let unitName = Units.shared.distance(meters: 1000, system: units, decimals: 1).unit
        return VStack(alignment: .leading, spacing: 14) {
            chart(
                title: L("you.graphsTime\(suffix)"),
                items: items, labels: labels,
                value: { Double($0.activeSeconds) },
                text: { compactTime(Int64($0)) },
                current: PoulpyColor.primary, past: GraphColor.minutesPast, height: 76
            )
            chart(
                title: L("you.graphsDistance\(suffix) %@", unitName),
                items: items, labels: labels,
                value: { Units.shared.distance(meters: $0.distanceMeters, system: units, decimals: 1).value },
                text: { $0.formatted(.number.precision(.fractionLength(1))) },
                current: GraphColor.distanceCurrent, past: GraphColor.distancePast, height: 56
            )
            HStack(spacing: 6) {
                ForEach(labels.indices, id: \.self) { index in
                    Text(labels[index])
                        .font(.poulpy(.caption2).weight(.heavy))
                        .foregroundStyle(PoulpyColor.onSurfaceVariant)
                        .lineLimit(1)
                        .frame(maxWidth: .infinity)
                }
            }
            .accessibilityHidden(true)
        }
        .padding(EdgeInsets(top: 14, leading: 16, bottom: 14, trailing: 16))
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(PoulpyColor.surface, in: RoundedRectangle(cornerRadius: PoulpyRadius.lg))
        .overlay(RoundedRectangle(cornerRadius: PoulpyRadius.lg).stroke(PoulpyColor.outline))
        .overlay(alignment: .topTrailing) {
            VStack(alignment: .trailing, spacing: 0) {
                Button { infoOpen.toggle() } label: {
                    LucideIcon(.info, size: 20).frame(width: 44, height: 44)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(Text("you.graphsInfo"))
                if infoOpen { infoBubble }
            }
            .padding(4)
        }
        .zIndex(infoOpen ? 1 : 0)
    }

    /// The notes the card keeps out of sight: the span the bars cover and how to read them.
    private var infoBubble: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text("you.blockGraphs").font(.poulpy(.subheadline).weight(.heavy))
            Text(infoText).font(.poulpy(.subheadline)).foregroundStyle(PoulpyColor.onSurfaceVariant)
        }
        .frame(width: 240, alignment: .leading)
        .padding(PoulpySpace.md)
        .background(PoulpyColor.surface, in: RoundedRectangle(cornerRadius: PoulpyRadius.md))
        .overlay(RoundedRectangle(cornerRadius: PoulpyRadius.md).stroke(PoulpyColor.outline))
        .shadow(color: .black.opacity(0.18), radius: 12, y: 6)
        .onTapGesture { infoOpen = false }
    }

    private var infoText: String {
        guard let first = bars.bars.first?.startMillis, let last = bars.bars.last?.startMillis else { return "" }
        if bars.unit == BarUnit.day { return L("you.graphsInfoDay %@ %@", dayMonth(first), dayMonth(last)) }
        if bars.unit == BarUnit.week { return L("you.graphsInfoWeek %@ %@", dayMonth(first), dayMonth(last)) }
        if bars.unit == BarUnit.month { return L("you.graphsInfoMonth %@ %@", monthYear(first), monthYear(last)) }
        return L("you.graphsInfoYear %@", yearOf(first))
    }

    /// The end of a title's key: Day, Week, Month or Year.
    private var suffix: String {
        if bars.unit == BarUnit.day { return "Day" }
        if bars.unit == BarUnit.week { return "Week" }
        if bars.unit == BarUnit.month { return "Month" }
        return "Year"
    }

    /// One bar per entry, the last one in the stronger colour, the value above each bar.
    private func chart(
        title: String,
        items: [ChartBar],
        labels: [String],
        value: @escaping (ChartBar) -> Double,
        text: @escaping (Double) -> String,
        current: Color,
        past: Color,
        height: CGFloat
    ) -> some View {
        let top = items.map(value).max().flatMap { $0 > 0 ? $0 : nil } ?? 1
        let description = items.indices.map { "\(labels[$0]): \(text(value(items[$0])))" }.joined(separator: ", ")
        return VStack(alignment: .leading, spacing: 8) {
            Text(title)
                .font(.poulpy(.footnote).weight(.semibold))
                .foregroundStyle(PoulpyColor.onSurface)
                .padding(.trailing, 40)
            HStack(alignment: .bottom, spacing: 6) {
                ForEach(items.indices, id: \.self) { index in
                    let v = value(items[index])
                    VStack(spacing: 3) {
                        Spacer(minLength: 0)
                        if v > 0 {
                            Text(text(v))
                                .font(.poulpy(.caption2).weight(.heavy))
                                .foregroundStyle(PoulpyColor.onSurfaceVariant)
                                .lineLimit(1)
                                .minimumScaleFactor(0.7)
                        }
                        RoundedRectangle(cornerRadius: 4)
                            .fill(index == items.count - 1 ? current : past)
                            .frame(height: max(height * v / top, 2))
                    }
                    .frame(maxWidth: .infinity)
                }
            }
            .frame(height: height + 24)
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(Text(verbatim: "\(title). \(description)"))
        }
    }

    /// The short label under a bar: the weekday letter, the day a week starts, the month letter or the year.
    private func barLabel(_ bar: ChartBar) -> String {
        let date = Date(timeIntervalSince1970: TimeInterval(bar.startMillis) / 1000)
        let calendar = Calendar.current
        if bars.unit == BarUnit.day { return date.formatted(.dateTime.weekday(.narrow)) }
        if bars.unit == BarUnit.week { return String(calendar.component(.day, from: date)) }
        if bars.unit == BarUnit.month { return date.formatted(.dateTime.month(.narrow)) }
        return String(calendar.component(.year, from: date))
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
