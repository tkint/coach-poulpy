import SwiftUI
import Shared

/// Set once a person closes the Apple Health row: the phone counts alone from then on.
private let phoneOnlyKey = "today.phoneOnly"

extension View {
    /// Keeps Today fed while the screen shows: Apple Health read at once and every minute (nothing when not connected,
    /// so the phone's own count shows instead), and the phone's steps since the last look added to their hours.
    func followHealth(_ today: Observed<TodayModel, TodayState>, refresh: Int = 0) -> some View {
        task(id: refresh) {
            while !Task.isCancelled {
                PhoneSteps.shared.catchUp()
                let day = await AppleHealth.read()
                today.model.reportHealth(day: day)
                try? await Task.sleep(nanoseconds: 60_000_000_000)
            }
        }
    }
}

/// You's Today (#585): a glance card per reading, heart rate, steps, energy and distance. Until Apple Health is
/// connected, one slim row offers it; closing it keeps the phone's own count, which needs Motion & Fitness.
struct TodaySection: View {
    @ObservedObject var today: Observed<TodayModel, TodayState>
    @State private var phoneOnly = UserDefaults.standard.bool(forKey: phoneOnlyKey)
    @State private var refresh = 0

    var body: some View {
        let state = today.value
        let offerHealth = !phoneOnly && state.stepsSource != TodayModel.Companion.shared.HEALTH && AppleHealth.available && !AppleHealth.connected
        VStack(alignment: .leading, spacing: PoulpySpace.sm) {
            Text("you.today")
                .textCase(.uppercase)
                .font(PoulpyFont.label)
                .kerning(1)
                .foregroundStyle(PoulpyColor.onSurfaceVariant)
                .padding(.horizontal, 4)
                .padding(.top, PoulpySpace.xs)
            if offerHealth {
                ConnectRow(onConnect: {
                    AppleHealth.connect { refresh += 1 }
                }, onClose: {
                    phoneOnly = true
                    UserDefaults.standard.set(true, forKey: phoneOnlyKey)
                    PhoneSteps.shared.start()
                })
            }
            TodayCards(state: state)
        }
        .followHealth(today, refresh: refresh)
    }
}

/// The slim Apple Health offer: one line, Connect, and a close button that keeps the phone only.
private struct ConnectRow: View {
    let onConnect: () -> Void
    let onClose: () -> Void

    var body: some View {
        HStack(spacing: PoulpySpace.sm) {
            LucideIcon(.heartHandshake, size: 22).foregroundStyle(PoulpyColor.primary).accessibilityHidden(true)
            Text("you.todayConnectAppleHealth")
                .font(.custom(PoulpyFontFace.nunitoBold, size: 13.5, relativeTo: .footnote))
                .frame(maxWidth: .infinity, alignment: .leading)
            Button(LocalizedStringKey("you.todayConnect"), action: onConnect)
                .buttonStyle(PoulpyButtonStyle(.tonal, size: .sm))
            Button(action: onClose) {
                LucideIcon(.x, size: 18).frame(width: PoulpySize.touch, height: PoulpySize.touch)
            }
            .buttonStyle(.plain)
            .foregroundStyle(PoulpyColor.onSurfaceVariant)
            .accessibilityLabel(Text("you.todayPhoneOnly"))
        }
        .padding(.leading, PoulpySpace.md)
        .padding(.vertical, 4)
        .background(PoulpyColor.surface, in: RoundedRectangle(cornerRadius: PoulpyRadius.md))
        .overlay(RoundedRectangle(cornerRadius: PoulpyRadius.md).stroke(PoulpyColor.outline))
    }
}

/// Heart rate and steps, then energy and distance, two to a row. Only Steps opens a page.
private struct TodayCards: View {
    let state: TodayState
    @Environment(\.unitSystem) private var units

    var body: some View {
        let health = state.stepsSource == TodayModel.Companion.shared.HEALTH
        let distance = state.distanceMeters.map { Units.shared.distance(meters: $0.doubleValue, system: units, decimals: 1) }
        VStack(spacing: PoulpySpace.sm) {
            HStack(alignment: .top, spacing: PoulpySpace.sm) {
                GlanceCard(
                    icon: .heartPulse, label: L("you.todayHeartRate"),
                    value: state.heartRate.map { "\($0.intValue)" } ?? dash, unit: "bpm",
                    line: state.restingHeartRate.map { L("you.todayResting %@", "\($0.intValue)") }
                )
                NavigationLink(value: SettingsPage.steps) {
                    GlanceCard(
                        icon: .footprints, label: L("you.todaySteps"),
                        value: state.steps.map { count($0.total) } ?? dash, unit: nil,
                        line: stepsLine(state.steps)
                    )
                }
                .buttonStyle(.plain)
            }
            HStack(alignment: .top, spacing: PoulpySpace.sm) {
                GlanceCard(
                    icon: .flame, label: L("you.todayEnergy"),
                    value: state.energyKcal.map { "\($0.intValue)" } ?? dash, unit: "kcal",
                    line: L(health ? "you.todayActive" : "you.todayEnergyConnect")
                )
                GlanceCard(
                    icon: .route, label: L("you.todayDistance"),
                    value: distance.map { $0.value.formatted(.number.precision(.fractionLength(1))) } ?? dash,
                    unit: distance?.unit ?? Units.shared.distance(meters: 1000, system: units, decimals: 1).unit,
                    line: L("you.todayWalked")
                )
            }
        }
    }

    private func stepsLine(_ steps: TodaySteps?) -> String? {
        guard let steps else { return L("you.todayNotCounted") }
        return steps.usualByNow.map { L("you.todayUsualByNow %@", count($0.int64Value)) }
    }
}

private struct GlanceCard: View {
    let icon: Lucide
    let label: String
    let value: String
    let unit: String?
    let line: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            HStack(spacing: 6) {
                LucideIcon(icon, size: 18).foregroundStyle(PoulpyColor.primary).accessibilityHidden(true)
                Text(label).font(.custom(PoulpyFontFace.nunitoExtraBold, size: 13, relativeTo: .footnote)).foregroundStyle(PoulpyColor.onSurfaceVariant)
            }
            .padding(.bottom, 4)
            HStack(alignment: .lastTextBaseline, spacing: 4) {
                Text(value).font(.custom(PoulpyFontFace.baloo2ExtraBold, size: 26, relativeTo: .title2)).monospacedDigit()
                if let unit {
                    Text(unit).font(.custom(PoulpyFontFace.nunitoExtraBold, size: 14, relativeTo: .subheadline)).foregroundStyle(PoulpyColor.onSurfaceVariant)
                }
            }
            if let line {
                Text(line).font(.custom(PoulpyFontFace.nunitoBold, size: 13, relativeTo: .footnote)).foregroundStyle(PoulpyColor.onSurfaceVariant)
            }
        }
        .foregroundStyle(PoulpyColor.onSurface)
        .frame(maxWidth: .infinity, minHeight: 112, alignment: .topLeading)
        .padding(PoulpySpace.md)
        .background(PoulpyColor.surface, in: RoundedRectangle(cornerRadius: PoulpyRadius.md))
        .overlay(RoundedRectangle(cornerRadius: PoulpyRadius.md).stroke(PoulpyColor.outline))
        .accessibilityElement(children: .combine)
    }
}

/// Steps, opened from its Today card: Today / 7 days / 30 days / Year, the period's steps, today's distance and energy,
/// the chart as a line, and the source, which opens Data sources.
struct StepsView: View {
    @ObservedObject var today: Observed<TodayModel, TodayState>
    @State private var period = StepsPeriod.today
    @Environment(\.unitSystem) private var units

    var body: some View {
        let state = today.value
        let chart = StepsChart.Companion.shared.now(period: period, today: state.steps, byDay: state.stepsByDay)
        let health = state.stepsSource == TodayModel.Companion.shared.HEALTH
        ScrollView {
            VStack(alignment: .leading, spacing: PoulpySpace.md) {
                tabs
                VStack(spacing: 0) {
                    Text(periodLabel(period)).textCase(.uppercase).font(PoulpyFont.label).kerning(1).foregroundStyle(PoulpyColor.onSurfaceVariant)
                    Text(count(chart.total)).font(.custom(PoulpyFontFace.baloo2ExtraBold, size: 48, relativeTo: .largeTitle)).monospacedDigit()
                    Text(totalLine(chart, state.steps))
                        .font(.custom(PoulpyFontFace.nunitoBold, size: 14, relativeTo: .subheadline))
                        .foregroundStyle(PoulpyColor.onSurfaceVariant)
                }
                .frame(maxWidth: .infinity)
                .padding(.top, PoulpySpace.md)
                .padding(.bottom, PoulpySpace.xs)
                if period == StepsPeriod.today {
                    HStack(spacing: PoulpySpace.md) {
                        let distance = state.distanceMeters.map { Units.shared.distance(meters: $0.doubleValue, system: units, decimals: 1) }
                        SmallStat(name: L("you.todayDistance"), value: distance?.text ?? dash, note: health ? nil : L("you.stepsFromStride"))
                        SmallStat(name: L("you.todayEnergy"), value: state.energyKcal.map { "\($0.intValue) kcal" } ?? dash, note: L("you.stepsActive"))
                    }
                }
                VStack(alignment: .leading, spacing: 8) {
                    Text(chartTitle(chart.unit)).font(.poulpy(.footnote).weight(.semibold))
                    LinePlot(
                        title: chartTitle(chart.unit),
                        labels: labels(chart),
                        values: chart.steps.map { Double($0.int64Value) },
                        currentIndex: Int(chart.currentIndex),
                        labelEvery: chart.unit == StepsBarUnit.hour ? 1 : (chart.steps.count > 12 ? 7 : 1)
                    )
                }
                .padding(EdgeInsets(top: 12, leading: 16, bottom: 14, trailing: 16))
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(PoulpyColor.surface, in: RoundedRectangle(cornerRadius: PoulpyRadius.lg))
                .overlay(RoundedRectangle(cornerRadius: PoulpyRadius.lg).stroke(PoulpyColor.outline))
                NavigationLink(value: SettingsPage.stepsSources) { SourceRow(source: state.stepsSource) }
                    .buttonStyle(.plain)
            }
            .padding(.horizontal, PoulpySpace.lg)
            .padding(.vertical, PoulpySpace.sm)
        }
        .background(PoulpyColor.background)
        .navigationTitle("quantity.steps")
        .navigationBarTitleDisplayMode(.inline)
        .followHealth(today)
    }

    private var tabs: some View {
        HStack(spacing: 2) {
            ForEach([StepsPeriod.today, .days7, .days30, .year], id: \.self) { item in
                let on = item == period
                Button { period = item } label: {
                    Text(periodLabel(item))
                        .font(.poulpy(.subheadline).weight(on ? .heavy : .semibold))
                        .lineLimit(1)
                        .foregroundStyle(on ? PoulpyColor.primary : PoulpyColor.onSurfaceVariant)
                        .frame(maxWidth: .infinity, minHeight: PoulpySize.chip)
                        .background(on ? PoulpyColor.surface : Color.clear, in: RoundedRectangle(cornerRadius: PoulpyRadius.sm))
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(on ? [.isButton, .isSelected] : .isButton)
            }
        }
        .padding(3)
        .background(PoulpyColor.surfaceVariant, in: RoundedRectangle(cornerRadius: PoulpyRadius.md))
    }

    private func totalLine(_ chart: StepsChart, _ steps: TodaySteps?) -> String {
        if period != StepsPeriod.today { return L("you.stepsPerDayAverage %@", count(chart.total / Int64(max(chart.steps.count, 1)))) }
        if let usual = steps?.usualByNow { return L("you.stepsUsualByThisTime %@", count(usual.int64Value)) }
        return L("you.stepsUnit")
    }

    /// Hours every six (00, 06, 12, 18), days by their date, months by their first letter.
    private func labels(_ chart: StepsChart) -> [String] {
        chart.startMillis.enumerated().map { index, millis in
            let date = Date(timeIntervalSince1970: TimeInterval(millis.int64Value) / 1000)
            if chart.unit == StepsBarUnit.hour { return index % 6 == 0 ? String(format: "%02d", index) : "" }
            if chart.unit == StepsBarUnit.day { return String(Calendar.current.component(.day, from: date)) }
            return date.formatted(.dateTime.month(.narrow))
        }
    }

    private func chartTitle(_ unit: StepsBarUnit) -> String {
        if unit == StepsBarUnit.hour { return L("you.stepsPerHour") }
        if unit == StepsBarUnit.day { return L("you.graphsStepsDay") }
        return L("you.graphsStepsMonth")
    }
}

private func periodLabel(_ period: StepsPeriod) -> String {
    if period == StepsPeriod.today { return L("you.today") }
    if period == StepsPeriod.days7 { return L("you.period7") }
    if period == StepsPeriod.days30 { return L("you.period30") }
    return L("you.periodYear")
}

private struct SmallStat: View {
    let name: String
    let value: String
    let note: String?

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(name).font(.custom(PoulpyFontFace.nunitoExtraBold, size: 12.5, relativeTo: .footnote)).foregroundStyle(PoulpyColor.onSurfaceVariant)
            Text(value).font(.custom(PoulpyFontFace.baloo2Bold, size: 22, relativeTo: .title2)).monospacedDigit()
            if let note {
                Text(note).font(.custom(PoulpyFontFace.nunitoBold, size: 13, relativeTo: .footnote)).foregroundStyle(PoulpyColor.onSurfaceVariant)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, PoulpySpace.md)
        .padding(.vertical, 12)
        .background(PoulpyColor.surface, in: RoundedRectangle(cornerRadius: PoulpyRadius.md))
        .overlay(RoundedRectangle(cornerRadius: PoulpyRadius.md).stroke(PoulpyColor.outline))
        .accessibilityElement(children: .combine)
    }
}

/// Where the steps come from, opening Data sources.
private struct SourceRow: View {
    let source: String?

    var body: some View {
        let health = source == TodayModel.Companion.shared.HEALTH
        let name: String? = health ? L("you.appleHealth") : (source == DevicesModel.Companion.shared.PEDOMETER ? L("devices.pedometerSource") : nil)
        HStack(spacing: 12) {
            LucideIcon(health ? .heartHandshake : .smartphone)
                .foregroundStyle(PoulpyColor.onPrimaryContainer)
                .frame(width: 44, height: 44)
                .background(PoulpyColor.primaryContainer, in: Circle())
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 0) {
                Text("you.stepsSource").font(.poulpy(.headline).weight(.heavy))
                if let name {
                    Text(L("you.stepsAutomatic %@", name)).font(.poulpy(.footnote)).foregroundStyle(PoulpyColor.onSurfaceVariant)
                }
            }
            Spacer(minLength: 0)
            LucideIcon(.chevronRight, size: 20).foregroundStyle(PoulpyColor.onSurfaceVariant)
        }
        .foregroundStyle(PoulpyColor.onSurface)
        .padding(PoulpySpace.sm)
        .background(PoulpyColor.surface, in: RoundedRectangle(cornerRadius: PoulpyRadius.md))
        .overlay(RoundedRectangle(cornerRadius: PoulpyRadius.md).stroke(PoulpyColor.outline))
    }
}

/// The Steps chart as a line: a point per hour, day or month up to now's, joined, with a light fill under it and now's
/// point marked. A scale on the left with gridlines at 0, half and the top, and each label under its point.
private struct LinePlot: View {
    let title: String
    let labels: [String]
    let values: [Double]
    let currentIndex: Int
    let labelEvery: Int

    private let plotHeight: CGFloat = 96
    private let scaleWidth: CGFloat = 44

    var body: some View {
        let top = ChartScale.shared.niceTop(value: max(values.max() ?? 0, 1))
        let shown = Array(values.prefix(currentIndex + 1))
        let description = shown.indices.map { "\(labels[$0]): \(compactCount(shown[$0]))" }.joined(separator: ", ")
        VStack(alignment: .leading, spacing: 6) {
            HStack(alignment: .top, spacing: 8) {
                VStack(alignment: .trailing) {
                    Text(compactCount(top))
                    Spacer(minLength: 0)
                    Text(compactCount(top / 2))
                    Spacer(minLength: 0)
                    Text(compactCount(0))
                }
                .font(.poulpy(.caption2))
                .foregroundStyle(PoulpyColor.onSurfaceVariant)
                .lineLimit(1)
                .frame(width: scaleWidth, height: plotHeight, alignment: .trailing)
                GeometryReader { geometry in
                    let width = geometry.size.width
                    let step = width / CGFloat(max(values.count, 1))
                    let points = shown.enumerated().map { index, value in
                        CGPoint(x: step * (CGFloat(index) + 0.5), y: plotHeight * (1 - CGFloat(min(max(value / top, 0), 1))))
                    }
                    ZStack(alignment: .topLeading) {
                        ForEach([0, 0.5, 1] as [CGFloat], id: \.self) { fraction in
                            Path { path in
                                path.move(to: CGPoint(x: 0, y: plotHeight * fraction))
                                path.addLine(to: CGPoint(x: width, y: plotHeight * fraction))
                            }
                            .stroke(PoulpyColor.outline, lineWidth: 1)
                        }
                        if let first = points.first, let last = points.last {
                            Path { path in
                                path.move(to: CGPoint(x: first.x, y: plotHeight))
                                points.forEach { path.addLine(to: $0) }
                                path.addLine(to: CGPoint(x: last.x, y: plotHeight))
                                path.closeSubpath()
                            }
                            .fill(lineFill.opacity(0.5))
                            Path { path in
                                path.move(to: first)
                                points.dropFirst().forEach { path.addLine(to: $0) }
                            }
                            .stroke(PoulpyColor.primary, style: StrokeStyle(lineWidth: 3, lineCap: .round, lineJoin: .round))
                            Circle()
                                .fill(PoulpyColor.primary)
                                .frame(width: 8, height: 8)
                                .overlay(Circle().stroke(PoulpyColor.surface, lineWidth: 2))
                                .position(last)
                        }
                    }
                }
                .frame(height: plotHeight)
            }
            HStack(spacing: 0) {
                ForEach(labels.indices, id: \.self) { index in
                    Text((labels.count - 1 - index) % labelEvery == 0 ? labels[index] : "")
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

    /// The light blue under the line, as the weekly graphs' past bars.
    private var lineFill: Color { Color(light: 0x7FCBF0, dark: 0x0C4A73) }
}

private let dash = "–"

private func count(_ value: Int64) -> String { value.formatted(.number) }

/// A step count short enough for the scale: "800", "6k", "1.5k", "2M".
private func compactCount(_ value: Double) -> String {
    let (scaled, suffix): (Double, String) = value >= 1_000_000 ? (value / 1_000_000, "M") : value >= 1_000 ? (value / 1_000, "k") : (value, "")
    let digits = scaled.truncatingRemainder(dividingBy: 1) == 0 ? 0 : 1
    return scaled.formatted(.number.precision(.fractionLength(digits))) + suffix
}

/// A localized string with printf-style arguments, as in Localizable.strings.
private func L(_ key: String, _ args: CVarArg...) -> String {
    String(format: NSLocalizedString(key, comment: ""), locale: Locale.current, arguments: args)
}
