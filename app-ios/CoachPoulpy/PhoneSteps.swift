import CoreMotion
import Foundation
import Shared

/// The phone's own step count (Core Motion), for Live's steps and You's Today. iOS keeps the last seven days of motion
/// data itself, so Today needs no background job as on Android: each time the app looks, the steps since the last look
/// are read back hour by hour and added to the day's steps. Live also gets the count since the app started listening.
/// Only once the person allowed Motion & Fitness, which iOS asks for the first time the pedometer is used.
/// CLEANUP: #585 Live's count restarts with the app, not with each recording; tie it to Live's session when Live reports its start.
final class PhoneSteps {
    static let shared = PhoneSteps()

    private let pedometer = CMPedometer()
    private var devices: DevicesModel?
    private var counter: StepCounter?
    private var listening = false
    private var catchingUp = false

    /// Where the last read of the history stopped.
    private static let syncedKey = "steps.syncedAt"

    static var available: Bool { CMPedometer.isStepCountingAvailable() }
    static var allowed: Bool { CMPedometer.authorizationStatus() == .authorized }
    static var undecided: Bool { CMPedometer.authorizationStatus() == .notDetermined }

    /// Keeps what the readings feed. Starts counting only if allowed, so opening the app never brings up the question.
    func configure(devices: DevicesModel, counter: StepCounter) {
        self.devices = devices
        self.counter = counter
        if PhoneSteps.allowed { start() }
    }

    /// Starts counting, asking iOS for Motion & Fitness when the person hasn't answered yet.
    func start() {
        guard PhoneSteps.available, !listening, let devices else { return }
        listening = true
        pedometer.startUpdates(from: Date()) { [weak self] data, error in
            guard let data, error == nil else {
                DispatchQueue.main.async { self?.listening = false }
                return
            }
            DispatchQueue.main.async {
                devices.reportPedometer(steps: Int32(truncating: data.numberOfSteps))
                self?.catchUp()
            }
        }
        catchUp()
    }

    /// Adds the steps walked since the last read to their hours, at most the seven days iOS keeps.
    func catchUp() {
        guard PhoneSteps.allowed, !catchingUp, let counter else { return }
        let now = Date()
        let weekAgo = Calendar.current.startOfDay(for: now).addingTimeInterval(-7 * 24 * 3600)
        let saved = UserDefaults.standard.double(forKey: PhoneSteps.syncedKey)
        // The first read starts at today's midnight: the days before it were not counted by the app.
        var from = saved > 0 ? Date(timeIntervalSince1970: saved) : Calendar.current.startOfDay(for: now)
        if from < weekAgo { from = weekAgo }
        guard from < now else { return }
        var slices: [(Date, Date)] = []
        while from < now {
            let hourEnd = Calendar.current.dateInterval(of: .hour, for: from)?.end ?? now
            let end = min(hourEnd, now)
            slices.append((from, end))
            from = end
        }
        catchingUp = true
        read(slices[...], counter: counter, until: now)
    }

    /// One query per hour, in order; the saved point moves only once every hour was read.
    private func read(_ slices: ArraySlice<(Date, Date)>, counter: StepCounter, until: Date) {
        guard let (start, end) = slices.first else {
            UserDefaults.standard.set(until.timeIntervalSince1970, forKey: PhoneSteps.syncedKey)
            catchingUp = false
            return
        }
        pedometer.queryPedometerData(from: start, to: end) { [weak self] data, error in
            DispatchQueue.main.async {
                guard let self else { return }
                if error != nil {
                    self.catchingUp = false
                    return
                }
                if let steps = data?.numberOfSteps.int64Value, steps > 0 {
                    counter.add(steps: steps, atEpochMillis: Int64(start.timeIntervalSince1970 * 1000))
                }
                self.read(slices.dropFirst(), counter: counter, until: until)
            }
        }
    }
}
