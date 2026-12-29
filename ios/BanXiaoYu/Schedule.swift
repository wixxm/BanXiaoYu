import SwiftUI

extension Island {
    func tile(_ date: Date, weekly: Bool) -> some View {
        let selected = Clock.distance(weekly ? now : focus, date) == 0
        let shift = plan.shift(date)
        let tone: Color = shift == .day ? tint : (shift == .night ? .indigo : .secondary)
        return Button { edit(date) } label: {
            VStack(spacing: 4) {
                if weekly { Text(String(Clock.weekday(date).suffix(1))).font(.caption).opacity(0.78) }
                Text(String(Clock.cal.component(.day, from: date))).font(.body.weight(.semibold))
                Text(String(shift.name.prefix(1))).font(.caption.weight(.medium))
                    .padding(.vertical, 2).padding(.horizontal, 6)
                    .foregroundStyle(selected ? .white : tone)
                    .background((selected ? Color.white : tone).opacity(0.14), in: .rect(cornerRadius: 7))
                    .overlay(alignment: .topTrailing) {
                        if plan.duty(date) { Circle().fill(.orange).frame(width: 6, height: 6).offset(x: 3, y: -2) }
                    }
            }.padding(.vertical, 7).frame(maxWidth: .infinity)
                .foregroundStyle(selected ? Color.white : Color.primary)
                .background(selected ? Color.deepBay : Color.clear, in: .rect(cornerRadius: 16))
        }.buttonStyle(.plain).accessibilityLabel(Clock.label(date) + shift.name + (plan.duty(date) ? "，值班" : ""))
    }
    @ViewBuilder var scheduleContent: some View {
        let month = displayedMonth
        let first = (Clock.cal.component(.weekday, from: month) + 5) % 7
        let days = Clock.cal.range(of: .day, in: .month, for: month)?.count ?? 30
        header("排班")
        Frost {
            VStack(spacing: 14) {
                HStack {
                    Text(verbatim: "\(Clock.cal.component(.year, from: month)) 年 \(Clock.cal.component(.month, from: month)) 月").font(.headline)
                    Spacer()
                    Button { displayedMonth = Clock.month(month, -1) } label: { Image(systemName: "chevron.left") }.buttonStyle(.glass).accessibilityLabel("上个月")
                    Button { displayedMonth = Clock.month(month, 1) } label: { Image(systemName: "chevron.right") }.buttonStyle(.glass).accessibilityLabel("下个月")
                }
                LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 3), count: 7), spacing: 4) {
                    ForEach(Array("一二三四五六日"), id: \.self) { ch in Text(String(ch)).font(.caption).foregroundStyle(.secondary) }
                    ForEach(0..<(days + first), id: \.self) { n in
                        if n < first { Color.clear.frame(height: 1) }
                        else { tile(Clock.day(month, n - first), weekly: false) }
                    }
                }
            }
        }
        Frost {
            VStack(alignment: .leading, spacing: 13) {
                HStack {
                    Text("自定义值班轮期"); Spacer()
                    Button("每 \(plan.interval) 天 ›") { panel = .rotation }.buttonStyle(.glass)
                }
                Text("橙点标记值班 · 独立于普通轮班").font(.caption).foregroundStyle(.secondary)
                Divider(); LabeledContent("轮班规则", value: "白白夜夜休休")
            }
        }
        Text("轻点日期，查看工时或修改当天班次。").foregroundStyle(.secondary).font(.caption)
    }
    @ViewBuilder func sheetContent(_ item: Panel) -> some View {
        NavigationStack {
            Form {
                switch item {
                case .edit:
                    Section(Clock.label(focus) + " · " + Clock.weekday(focus)) {
                        LabeledContent(plan.shift(focus).name, value: plan.shift(focus).range)
                        if plan.duty(focus) { Label("值班日", systemImage: "circle.fill").foregroundStyle(.orange) }
                        Button("查看当日工时") { report(focus) }
                    }
                    Section("临时调班 · 已登记的系统闹钟不会自动变化") {
                        ForEach(Shift.allCases, id: \.rawValue) { shift in
                            Button {
                                plan.overrides[Clock.key(focus)] = shift; revise(); panel = nil
                            } label: {
                                HStack { Text(shift.name); Spacer(); if plan.shift(focus) == shift { Image(systemName: "checkmark") } }
                            }
                        }
                        if plan.overrides[Clock.key(focus)] != nil {
                            Button("恢复原排班") { plan.overrides[Clock.key(focus)] = nil; revise(); panel = nil }
                        }
                    }
                case .rotation:
                    Section("自定义值班轮期 · 即时保存") {
                        DatePicker("起算日", selection: Binding(get: { Clock.parse(plan.dutyStart) ?? now }, set: { plan.dutyStart = Clock.key($0); save() }), displayedComponents: .date)
                        Stepper("每 \(plan.interval) 天", value: Binding(get: { plan.interval }, set: { plan.interval = $0; save() }), in: 1...365)
                        Text("值班日只作标记，不额外叫醒。").font(.footnote)
                    }
                case .date:
                    DatePicker("日期", selection: $focus, displayedComponents: .date).datePickerStyle(.graphical)
                case .about:
                    Section("班小屿 0.1 · iOS 试作") {
                        Text("海岸昼夜主题、排班日历、临时调班、自定义值班轮期和一次性系统闹钟。")
                        Text("工时为固定示例，尚未接入自动定位与真实考勤。所有班表设置保存在本机。")
                    }
                }
            }.toolbar { ToolbarItem(placement: .confirmationAction) { Button("完成") { panel = nil } } }
        }.environment(\.locale, Locale(identifier: "zh_CN"))
    }
    @ViewBuilder var profileContent: some View {
        header("我的")
        Frost {
            HStack(spacing: 16) {
                Image("Dawn").resizable().scaledToFill().frame(width: 80, height: 80).clipShape(.rect(cornerRadius: 21))
                VStack(alignment: .leading) { Text("班小屿").font(.title.bold()); Text("iOS 试作 · 0.1").font(.subheadline).foregroundStyle(.secondary) }
                Spacer()
            }
        }
        Frost {
            VStack(spacing: 15) {
                Toggle("深色外观", isOn: $night); Divider(); Toggle("使用实时时钟", isOn: $live)
                Text("默认使用样例班表。实时时钟按本机日期推算，切换模式不会取消已登记的闹钟。两种模式共用排班设置。")
                    .font(.footnote).foregroundStyle(.secondary)
                Divider()
                Button { panel = .about } label: { HStack { Text("关于班小屿"); Spacer(); Text("更新记录 ›") } }
            }
        }
    }
}
