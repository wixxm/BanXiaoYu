import SwiftUI
import AlarmKit

private struct ShiftMetadata: AlarmMetadata { let name: String }

// Register just one explicit, confirmed wake-up. Never request permission during preview.
@MainActor
struct WakeService {
    private let manager = AlarmManager.shared
    func register(_ wake: Wake) async throws {
        let status = try await manager.requestAuthorization()
        guard status == .authorized else { throw Failure.notAllowed }
        guard wake.date > Date() else { throw Failure.past }
        guard try manager.alarms.isEmpty else { throw Failure.existing }
        let stop = AlarmButton(text: "关闭", textColor: .white, systemImageName: "stop.circle")
        let title: LocalizedStringResource = wake.shift == .night ? "班小屿 · 夜班叫醒" : "班小屿 · 白班叫醒"
        let alert = AlarmPresentation.Alert(title: title, stopButton: stop)
        let attributes = AlarmAttributes<ShiftMetadata>(presentation: AlarmPresentation(alert: alert),
                                                         metadata: ShiftMetadata(name: wake.shift.name), tintColor: .teal)
        let config = AlarmManager.AlarmConfiguration<ShiftMetadata>.alarm(schedule: .fixed(wake.date), attributes: attributes)
        _ = try await manager.schedule(id: UUID(), configuration: config)
    }
    func pending() throws -> [Alarm] { try manager.alarms }
    func cancel(_ id: UUID) throws { try manager.cancel(id: id) }
    enum Failure: LocalizedError {
        case notAllowed, past, existing
        var errorDescription: String? {
            switch self {
            case .notAllowed: return "请在系统设置中允许班小屿使用闹钟。"
            case .past: return "该叫醒时间已过，请重新选择。"
            case .existing: return "已有一次系统闹钟，请先取消原闹钟。"
            }
        }
    }
}
