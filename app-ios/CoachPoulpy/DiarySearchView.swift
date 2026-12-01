import SwiftUI
import Shared

/// The sheet a filter chip of the diary's search opens.
private enum DiarySheet: Identifiable {
    case equipment, focus, zones, duration, distance
    var id: Self { self }
}

/// Search and filters over the diary's past sessions, pushed from the search button on Home's Past heading: a pill search on
/// the session's and its exercises' names, five filter chips (equipment, focus, zones, duration, distance) that each open a
/// sheet, the count line, then the sessions that match by day.
struct DiarySearchView: View {
    let graph: AppGraph
    @State private var model: DiarySearchModel
    @State private var query = ""
    @State private var equipment: Set<Equipment> = []
    @State private var focus: Set<ExerciseFocus> = []
    @State private var picked: Set<String> = []
    @State private var durations: Set<DurationRange> = []
    @State private var distances: Set<DistanceRange> = []
    @State private var sheet: DiarySheet?
    private let figure: BodyFigure

    init(graph: AppGraph) {
        self.graph = graph
        _model = State(initialValue: graph.diarySearch(languageCode: Language.code))
        figure = (graph.profile(memory: UserDefaultsStore()).ui.value as! ProfileUi).bodyFigure ?? .shoulders
    }

    /// The filters as they are, or with one changed, for "Show N sessions".
    private func filters(
        equipment: Set<Equipment>? = nil, focus: Set<ExerciseFocus>? = nil, picked: Set<String>? = nil,
        durations: Set<DurationRange>? = nil, distances: Set<DistanceRange>? = nil
    ) -> DiaryFilters {
        DiaryFilters(
            equipment: equipment ?? self.equipment, focus: focus ?? self.focus,
            zones: Zones.shared.zones(picked: picked ?? self.picked),
            durations: durations ?? self.durations, distances: distances ?? self.distances
        )
    }

    private func count(_ filters: DiaryFilters) -> Int {
        Int(model.filter(query: query, filters: filters).count)
    }

    private func clearFilters() {
        equipment = []
        focus = []
        picked = []
        durations = []
        distances = []
    }

    private func show(_ count: Int) -> Text { Text("home.filterShow \(count)") }

    var body: some View {
        let current = filters()
        let results = model.filter(query: query, filters: current)
        let zoneCount = current.zones.count
        VStack(spacing: 0) {
            ListFilters(query: $query, placeholder: "home.searchPlaceholder", label: "home.searchSessions", countLabel: results.countLabel) {
                FilterChipButton(
                    icon: .dumbbell, count: equipment.count, name: Text("exercises.equipment"),
                    tickedName: Text("exercises.equipmentTicked \(equipment.count)")
                ) { sheet = .equipment }
                FilterChipButton(
                    icon: .target, count: focus.count, name: Text("exercises.focus"),
                    tickedName: Text("exercises.focusTicked \(focus.count)")
                ) { sheet = .focus }
                FilterChipButton(
                    icon: .personStanding, count: zoneCount, name: Text("exercises.zones"),
                    tickedName: Text("exercises.zonesTicked \(zoneCount)")
                ) { sheet = .zones }
                FilterChipButton(
                    icon: .timer, count: durations.count, name: Text("home.duration"),
                    tickedName: Text("home.durationTicked \(durations.count)")
                ) { sheet = .duration }
                FilterChipButton(
                    icon: .route, count: distances.count, name: Text("home.distance"),
                    tickedName: Text("home.distanceTicked \(distances.count)")
                ) { sheet = .distance }
            } action: {
                if !current.isEmpty {
                    Button("home.clearFilters") { clearFilters() }
                        .font(.poulpy(.subheadline).weight(.heavy))
                        .foregroundStyle(PoulpyColor.primary)
                }
            }
            ScrollView {
                LazyVStack(alignment: .leading, spacing: PoulpySpace.sm) {
                    ForEach(Array(results.entries.enumerated()), id: \.offset) { _, entry in
                        row(entry)
                    }
                    if results.count == 0 {
                        let word = query.trimmingCharacters(in: .whitespaces)
                        EmptyState(
                            title: word.isEmpty ? Text("home.noFit") : Text("home.nothingFor \(word)"),
                            message: Text(LocalizedStringKey(word.isEmpty ? "home.noFitHint" : "home.nothingHint")),
                            button: Text("home.clearAll")
                        ) {
                            query = ""
                            clearFilters()
                        }
                        .padding(.top, PoulpySpace.md)
                    }
                }
                .padding(.horizontal, PoulpySpace.lg)
                .padding(.top, PoulpySpace.xs)
                .padding(.bottom, 20)
            }
        }
        .background(PoulpyColor.background)
        .navigationTitle("home.searchSessions")
        // Back from a session: a deleted one must be gone from the results.
        .onAppear { model = graph.diarySearch(languageCode: Language.code) }
        .sheet(item: $sheet) { which in
            switch which {
            case .equipment:
                FilterOptionSheet(
                    title: "exercises.equipment", hint: "home.equipmentHint",
                    rows: model.equipmentOptions.map { FilterOptionRow(value: $0.equipment, label: $0.label, countLabel: $0.countLabel) },
                    ticked: equipment, showLabel: show, fitting: { count(filters(equipment: $0)) }
                ) { value in
                    equipment = value
                    sheet = nil
                }
            case .focus:
                FilterOptionSheet(
                    title: "exercises.focus", hint: "home.focusHint",
                    rows: model.focusOptions.map { FilterOptionRow(value: $0.value!, label: $0.label, countLabel: $0.countLabel) },
                    ticked: focus, showLabel: show, fitting: { count(filters(focus: $0)) }
                ) { value in
                    focus = value
                    sheet = nil
                }
            case .zones:
                ZonesSheet(figure: figure, picked: picked, hint: "home.zonesHint", showLabel: show, fitting: { count(filters(picked: $0)) }) { value in
                    picked = value
                    sheet = nil
                }
            case .duration:
                FilterOptionSheet(
                    title: "home.duration", hint: "home.durationHint",
                    rows: model.durationOptions.map { FilterOptionRow(value: $0.value!, label: $0.label, countLabel: $0.countLabel) },
                    ticked: durations, showLabel: show, fitting: { count(filters(durations: $0)) }
                ) { value in
                    durations = value
                    sheet = nil
                }
            case .distance:
                FilterOptionSheet(
                    title: "home.distance", hint: "home.distanceHint",
                    rows: model.distanceOptions.map { FilterOptionRow(value: $0.value!, label: $0.label, countLabel: $0.countLabel) },
                    ticked: distances, showLabel: show, fitting: { count(filters(distances: $0)) }
                ) { value in
                    distances = value
                    sheet = nil
                }
            }
        }
    }

    @ViewBuilder
    private func row(_ entry: DiaryEntry) -> some View {
        switch entry {
        case let day as DiaryEntryDayHeading:
            let label = diaryDayLabel(day.dateMillis)
            RuledLabel(text: day.isToday ? String(format: NSLocalizedString("history.todayDay %@", comment: ""), label) : label,
                       color: day.isToday ? PoulpyColor.primary : PoulpyColor.onSurfaceVariant)
        case let item as DiaryEntrySession:
            NavigationLink {
                SessionDetailView(graph: graph, session: item.row, onDelete: { model.deleteSession(sessionId: item.row.id) })
            } label: {
                SessionCardView(session: item.row, diary: true)
            }
            .buttonStyle(.plain)
        default:
            EmptyView()
        }
    }
}

private func diaryDayLabel(_ millis: Int64) -> String {
    Date(timeIntervalSince1970: Double(millis) / 1000).formatted(.dateTime.weekday(.abbreviated).day().month(.abbreviated))
}

/// A label followed by a hairline to the edge, as the day headings of the diary are drawn.
struct RuledLabel: View {
    let text: String
    let color: Color

    var body: some View {
        HStack(spacing: PoulpySpace.sm) {
            Text(verbatim: text)
                .textCase(.uppercase)
                .font(PoulpyFont.label)
                .kerning(1)
                .foregroundStyle(color)
            Rectangle().fill(PoulpyColor.outline).frame(height: 1)
        }
        .padding(.horizontal, PoulpySpace.xs)
    }
}
