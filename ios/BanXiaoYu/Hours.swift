import SwiftUI

private let shades: [Color] = [.mintBay, .blue, .orange, Color(red: 0.67, green: 0.75, blue: 0.83)]

struct WorkCard: View {
    let date: Date
    var open: (() -> Void)? = nil
    var body: some View {
        Frost {
            VStack(alignment: .leading, spacing: 15) {
                HStack {
                    Text(Clock.distance(date, Clock.sample) == 0 ? "今日工时" : "当日工时").font(.headline)
                    if let hours = SampleHours(date) {
                        Text(hours.live ? "● 在岗中" : "已结束").font(.caption2.bold()).foregroundStyle(Color.sea)
                            .padding(.vertical, 5).padding(.horizontal, 9).background(.mint.opacity(0.12), in: Capsule())
                    }
                    Spacer()
                    if let open { Button("详情 ›", action: open).font(.subheadline) }
                }
                if let hours = SampleHours(date) {
                    HStack(spacing: 18) {
                        dial(hours)
                        LazyVGrid(columns: [GridItem(.flexible()), GridItem(.flexible())], spacing: 12) {
                            ForEach(0..<4, id: \.self) { i in
                                VStack(alignment: .leading, spacing: 1) {
                                    HStack(spacing: 5) {
                                        Circle().fill(shades[i]).frame(width: 8, height: 8)
                                        Text(["在岗", "外出", "午休", "未计时"][i]).font(.caption).foregroundStyle(.secondary)
                                    }
                                    Text(Clock.hm(hours.minutes[i])).font(.system(.title3, design: .rounded, weight: .semibold))
                                        .lineLimit(1).minimumScaleFactor(0.65).padding(.leading, 12)
                                }
                            }
                        }
                    }
                } else { Text("这一天没有示例考勤记录。").foregroundStyle(.secondary) }
            }
        }
    }
    func dial(_ hours: SampleHours) -> some View {
        let values = hours.minutes, total = CGFloat(values.reduce(0, +))
        return ZStack {
            ForEach(0..<4, id: \.self) { i in
                let start = CGFloat(values.prefix(i).reduce(0, +)) / total
                let end = start + CGFloat(values[i]) / total
                if end > start {
                    Circle().trim(from: start, to: end - 0.008).stroke(shades[i], lineWidth: 9).rotationEffect(.degrees(-90))
                }
            }
            VStack(spacing: 2) {
                Text(Clock.hm(hours.total)).font(.system(.title2, design: .rounded, weight: .bold))
                Text("累计工时").font(.caption).foregroundStyle(.secondary)
            }
        }.frame(width: 102, height: 102).padding(4)
    }
}

extension Island {
    @ViewBuilder var reportContent: some View {
        header("统计")
        if live {
            Frost { Text("实时时钟只提供排班与单次叫醒。关闭实时时钟可以浏览示例考勤。") }
        } else {
            Picker("统计周期", selection: $summary) { Text("每日").tag(false); Text("本月汇总").tag(true) }.pickerStyle(.segmented)
            if summary { monthly }
            else {
                HStack {
                    Button { focus = Clock.day(focus, -1) } label: { Image(systemName: "chevron.left") }.buttonStyle(.glass).accessibilityLabel("前一天")
                    Spacer()
                    Button(Clock.label(focus) + " · " + Clock.weekday(focus)) { panel = .date }.font(.headline).buttonStyle(.plain)
                    Spacer()
                    Button { focus = Clock.day(focus, 1) } label: { Image(systemName: "chevron.right") }.buttonStyle(.glass).accessibilityLabel("后一天")
                }
                WorkCard(date: focus)
                if let hours = SampleHours(focus) { timeline(hours) }
            }
        }
    }
    func timeline(_ hours: SampleHours) -> some View {
        let overnight = Roster().shift(focus) == .night
        let times = overnight ? ["20:00", "22:00", "22:24", "次日 00:00", "次日 01:00", "次日 05:00"] : ["08:00", "10:00", hours.live ? "10:25" : "10:24", "12:00", "13:00", hours.live ? "14:18" : "17:00"]
        let labels = ["到达公司", "外出", "回到公司", "午休", "返岗", hours.live ? "在岗中" : "下班"]
        return Frost {
            VStack(alignment: .leading, spacing: 0) {
                Text("进出时间线").font(.headline).padding(.bottom, 9)
                ForEach(0..<6, id: \.self) { i in
                    HStack(spacing: 14) {
                        ZStack {
                            Rectangle().fill(.secondary.opacity(0.25)).frame(width: 1, height: i == 0 || i == 5 ? 18 : 36)
                                .offset(y: i == 0 ? 9 : i == 5 ? -9 : 0)
                            Circle().fill(shades[[0, 1, 0, 2, 0, 0][i]]).frame(width: 10, height: 10)
                        }.frame(height: 36)
                        Text(overnight && i == 3 ? "休息" : labels[i]).font(.subheadline.weight(.medium)); Spacer()
                        Text(times[i]).font(.subheadline.monospacedDigit()).foregroundStyle(.secondary)
                    }
                }
            }
        }
    }
    var monthly: some View {
        let start = Clock.month(Clock.sample)
        let rows = (0..<29).compactMap { SampleHours(Clock.day(start, $0)) }
        return Frost {
            VStack(alignment: .leading, spacing: 14) {
                Text("12 月工时 · 截至 29 日").font(.headline)
                LabeledContent("出勤天数", value: "\(rows.count) 天")
                LabeledContent("实际工时", value: Clock.hm(rows.reduce(0) { $0 + $1.total }))
                LabeledContent("外出", value: Clock.hm(rows.reduce(0) { $0 + $1.minutes[1] }))
                Divider()
                ForEach(0..<5, id: \.self) { n in
                    let a = n * 7, b = min(a + 7, 29)
                    let minutes = (a..<b).compactMap { SampleHours(Clock.day(start, $0)) }.reduce(0) { $0 + $1.total }
                    LabeledContent("\(a + 1) – \(b) 日", value: Clock.hm(minutes))
                    ProgressView(value: Double(minutes), total: 3360).tint(Color.mintBay)
                }
            }
        }
    }
}
