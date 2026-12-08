import Foundation
import HealthKit
import Shared

/// Apple Health, for You's Today (#585): the day's steps, active energy, walking distance and resting heart rate from
/// every app and device that writes there, read only. iOS never says whether reading was allowed, so connected means
/// the person went through Apple Health's question from the Today row; what they refused simply reads as nothing.
enum AppleHealth {
    private static let store = HKHealthStore()
    private static let connectedKey = "health.connected"

    private static let steps = HKQuantityType(.stepCount)
    private static let energy = HKQuantityType(.activeEnergyBurned)
    private static let distance = HKQuantityType(.distanceWalkingRunning)
    private static let resting = HKQuantityType(.restingHeartRate)

    static var available: Bool { HKHealthStore.isHealthDataAvailable() }

    static var connected: Bool { available && UserDefaults.standard.bool(forKey: connectedKey) }

    /// Asks to read the four types, then counts as connected whatever the answer.
    static func connect(_ done: @escaping () -> Void) {
        store.requestAuthorization(toShare: nil, read: [steps, energy, distance, resting]) { success, _ in
            DispatchQueue.main.async {
                if success { UserDefaults.standard.set(true, forKey: connectedKey) }
                done()
            }
        }
    }

    /// Steps by hour over the past week, by day over the past year, and today's totals; nil when not connected.
    static func read() async -> HealthDay? {
        guard connected else { return nil }
        let calendar = Calendar.current
        let now = Date()
        let today = calendar.startOfDay(for: now)
        let weekAgo = calendar.date(byAdding: .day, value: -7, to: today) ?? today
        let yearAgo = calendar.date(byAdding: .year, value: -1, to: today) ?? today
        async let hours = buckets(from: weekAgo, to: now, every: DateComponents(hour: 1), anchor: today)
        async let days = buckets(from: yearAgo, to: now, every: DateComponents(day: 1), anchor: today)
        async let kcal = total(energy, unit: .kilocalorie(), from: today, to: now)
        async let meters = total(distance, unit: .meter(), from: today, to: now)
        async let bpm = latestResting(since: calendar.date(byAdding: .day, value: -1, to: now) ?? today, to: now)
        let (h, d) = await (hours, days)
        return HealthDay.Companion.shared.of(
            hourStarts: h.map { KotlinLong(value: $0.0) },
            hourSteps: h.map { KotlinLong(value: $0.1) },
            dayStarts: d.map { KotlinLong(value: $0.0) },
            daySteps: d.map { KotlinLong(value: $0.1) },
            activeKcal: await kcal.map { KotlinDouble(value: $0) },
            distanceMeters: await meters.map { KotlinDouble(value: $0) },
            restingHeartRate: await bpm.map { KotlinDouble(value: $0) }
        )
    }

    /// Steps summed over each interval, as (start in epoch milliseconds, steps); intervals without data are left out.
    private static func buckets(from start: Date, to end: Date, every interval: DateComponents, anchor: Date) async -> [(Int64, Int64)] {
        await withCheckedContinuation { done in
            let query = HKStatisticsCollectionQuery(
                quantityType: steps,
                quantitySamplePredicate: HKQuery.predicateForSamples(withStart: start, end: end),
                options: .cumulativeSum,
                anchorDate: anchor,
                intervalComponents: interval
            )
            query.initialResultsHandler = { _, results, _ in
                var out: [(Int64, Int64)] = []
                results?.enumerateStatistics(from: start, to: end) { stats, _ in
                    guard let sum = stats.sumQuantity() else { return }
                    out.append((Int64(stats.startDate.timeIntervalSince1970 * 1000), Int64(sum.doubleValue(for: .count()))))
                }
                done.resume(returning: out)
            }
            store.execute(query)
        }
    }

    private static func total(_ type: HKQuantityType, unit: HKUnit, from start: Date, to end: Date) async -> Double? {
        await withCheckedContinuation { done in
            let query = HKStatisticsQuery(
                quantityType: type,
                quantitySamplePredicate: HKQuery.predicateForSamples(withStart: start, end: end),
                options: .cumulativeSum
            ) { _, stats, _ in
                done.resume(returning: stats?.sumQuantity()?.doubleValue(for: unit))
            }
            store.execute(query)
        }
    }

    /// The latest resting heart rate of the last day: watches write it once, often for the night before.
    private static func latestResting(since start: Date, to end: Date) async -> Double? {
        await withCheckedContinuation { done in
            let query = HKSampleQuery(
                sampleType: resting,
                predicate: HKQuery.predicateForSamples(withStart: start, end: end),
                limit: 1,
                sortDescriptors: [NSSortDescriptor(key: HKSampleSortIdentifierEndDate, ascending: false)]
            ) { _, samples, _ in
                let sample = samples?.first as? HKQuantitySample
                done.resume(returning: sample?.quantity.doubleValue(for: HKUnit.count().unitDivided(by: .minute())))
            }
            store.execute(query)
        }
    }
}
