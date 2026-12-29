import SwiftUI
import AlarmKit

extension Island {
    var alarmRow: some View {
        let next = plan.next(now).first
        let skip = (plan.skipped ?? .distantPast) > now
        return Frost {
            HStack(spacing: 12) {
                Image(systemName: "alarm.fill").font(.title2).foregroundStyle(.white)
                    .frame(width: 46, height: 46).background(LinearGradient(colors: [.orange, .red.opacity(0.7)], startPoint: .topLeading, endPoint: .bottomTrailing), in: .rect(cornerRadius: 16))
                Button { tab = 2 } label: {
                    VStack(alignment: .leading, spacing: 3) {
                        if let wake = next {
                            HStack(alignment: .firstTextBaseline) {
                                Text(Clock.time(wake.date)).font(.system(.title, design: .rounded, weight: .semibold))
                                Text(dayLabel(wake.date)).font(.subheadline.bold())
                            }.lineLimit(1).minimumScaleFactor(0.65)
                            Text("\(wake.shift.name)\(live ? "预估" : "叫醒") · 提前 \(plan.lead) 分钟").font(.caption).foregroundStyle(.secondary)
                        } else { Text("叫醒已关闭").bold() }
                    }
                }.buttonStyle(.plain)
                Spacer(minLength: 0)
                if let wake = next {
                    Button(skip ? "撤销跳过" : "跳过一次") {
                        if skip { revise() } else { skipConfirmation = wake }
                    }.font(.footnote.bold()).buttonStyle(.glass)
                }
            }
        }
    }
    func dayLabel(_ when: Date) -> String {
        switch Clock.distance(now, when) {
        case 0: return "今天"
        case 1: return "明天"
        default: return Clock.label(when)
        }
    }
    @ViewBuilder var alarmContent: some View {
        header("闹钟"); alarmRow
        if live || !pending.isEmpty {
            Frost {
                VStack(alignment: .leading, spacing: 14) {
                    Text("系统闹钟").font(.headline)
                    ForEach(pending, id: \.id) { alarm in
                        HStack {
                            if case let .fixed(when)? = alarm.schedule {
                                Text("已登记 · \(Clock.label(when)) \(Clock.time(when))")
                            } else { Text("已登记") }
                            Spacer()
                            Button("取消闹钟", role: .destructive) { cancel(alarm.id) }
                        }
                    }
                    if live && pending.isEmpty {
                        if let wake = plan.next(now).first {
                            Button("登记一次 · \(dayLabel(wake.date)) \(Clock.time(wake.date))") { registerConfirmation = wake }
                                .buttonStyle(.borderedProminent).disabled(busy)
                        } else { Text("没有已登记的闹钟") }
                    }
                    Text("试作版仅登记确认的这一次。修改班表、跳过或关闭预估均不会取消已登记的闹钟，请在此单独取消。")
                        .font(.caption).foregroundStyle(.secondary)
                }
            }
        }
        Frost {
            VStack(spacing: 12) {
                Toggle("按班次预估叫醒", isOn: Binding(get: { plan.enabled }, set: { plan.enabled = $0; revise() }))
                Divider()
                HStack {
                    Text("提前时间"); Spacer()
                    Picker("提前时间", selection: Binding(get: { plan.lead }, set: { plan.lead = $0; revise() })) {
                        ForEach([15, 30, 45, 60, 90, 120], id: \.self) { m in Text("\(m) 分钟").tag(m) }
                    }.labelsHidden()
                }
            }
        }
        if plan.enabled {
            Frost {
                VStack(alignment: .leading, spacing: 13) {
                    Text("接下来的叫醒 · 预估").font(.headline)
                    ForEach(plan.next(now, count: 5)) { wake in
                        Divider()
                        HStack {
                            Text(Clock.label(wake.date)); Text(wake.shift.name).font(.caption).foregroundStyle(.secondary)
                            Spacer(); Text(Clock.time(wake.date)).font(.title3.bold()).monospacedDigit()
                        }
                    }
                }
            }
        }
        if !live { Text("示例预览不会创建系统闹钟。").font(.caption).foregroundStyle(.secondary) }
    }
    func checkAlarms() {
        guard AlarmManager.shared.authorizationState == .authorized else { pending = []; return }
        do { pending = try WakeService().pending() } catch { problem = error.localizedDescription }
    }
    func register(_ wake: Wake) async {
        guard live, !busy else { return }
        busy = true
        defer { busy = false; checkAlarms() }
        do { try await WakeService().register(wake) } catch { problem = error.localizedDescription }
    }
    func cancel(_ id: UUID) {
        do { try WakeService().cancel(id); checkAlarms() } catch { problem = error.localizedDescription }
    }
}
