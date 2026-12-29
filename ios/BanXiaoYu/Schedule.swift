import SwiftUI

struct Palette: View {
    @Binding var choice: Int
    var body: some View {
        LazyVGrid(columns:Array(repeating:GridItem(.flexible()),count:5)) {
            ForEach(colors.indices,id:\.self) { i in
                Button { choice = i } label: {
                    Circle().fill(colors[i]).frame(width:33,height:33).overlay { if choice == i { Image(systemName:"checkmark").foregroundStyle(.white) } }
                }.buttonStyle(.plain).accessibilityLabel("颜色 \(i+1)")
            }
        }
    }
}
struct TypeList: View {
    @ObservedObject var store: IslandStore
    var body: some View {
        List {
            ForEach(store.plan.types) { s in
                NavigationLink { ShiftEditor(store:store,shift:s) } label: {
                    Label { LabeledContent(s.name,value:s.range) } icon: { Text(s.badge).foregroundStyle(colors[s.color]) }
                }
            }
            NavigationLink("＋ 新建班次") { ShiftEditor(store:store,shift:Shift(id:UUID().uuidString,name:"",badge:"",start:480,finish:1020,color:3)) }
        }.navigationTitle("班次类型")
    }
}
struct ShiftEditor: View {
    @ObservedObject var store: IslandStore
    @State var shift: Shift
    @Environment(\.dismiss) var dismiss
    var body: some View {
        Form {
            TextField("名称",text:$shift.name); TextField("简称，最多两个字",text:$shift.badge)
            Toggle("工作班",isOn:$shift.work)
            if shift.work { minutePicker("上班",$shift.start); minutePicker("下班",$shift.finish); Text(shift.range) }
            Palette(choice:$shift.color)
            Button("保存班次") {
                var p = store.plan
                shift.name = shift.name.trimmingCharacters(in:.whitespacesAndNewlines)
                shift.badge = String((shift.badge.isEmpty ? shift.name : shift.badge).prefix(2))
                if let i = p.types.firstIndex(where:{ $0.id == shift.id }) { p.types[i] = shift } else { p.types.append(shift) }
                store.plan = p; dismiss()
            }.disabled(shift.name.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty)
            if !Shift.base.contains(where:{ $0.id == shift.id }) && store.plan.types.contains(where:{ $0.id == shift.id }) {
                Button("删除班次",role:.destructive) {
                    guard !store.plan.cycle.contains(shift.id), !store.plan.overrides.values.contains(shift.id) else { store.message = "请先替换循环或调班中的该班次。"; return }
                    store.plan.types.removeAll { $0.id == shift.id }; dismiss()
                }
            }
        }.navigationTitle("编辑班次")
    }
}
struct CycleEditor: View {
    @ObservedObject var store: IslandStore
    @State private var slots: [String]
    @State private var anchor: Date
    @State private var keep = true
    @Environment(\.dismiss) var dismiss
    init(store: IslandStore) {
        self.store = store; _slots = State(initialValue:store.plan.cycle); _anchor = State(initialValue:Clock.parse(store.plan.anchor) ?? store.now)
    }
    var body: some View {
        Form {
            Section("选择模板") {
                ForEach(Roster.templates.indices,id:\.self) { i in
                    Button { slots = Roster.templates[i].map { String($0) } } label: { LabeledContent(Roster.titles[i],value:Roster.templates[i]) }
                }
            }
            Section("自定义循环") {
                DatePicker("第一天",selection:$anchor,displayedComponents:.date)
                Stepper("循环 \(slots.count) 天",onIncrement:{ if slots.count < 14 { slots.append("休") } },onDecrement:{ if slots.count > 2 { slots.removeLast() } })
                ForEach(slots.indices,id:\.self) { i in
                    Picker("第 \(i+1) 天",selection:$slots[i]) { ForEach(store.plan.types) { s in Text(s.name).tag(s.id) } }
                }
            }
            Section {
                Toggle("保留手动调班",isOn:$keep)
                Text("所有日期都会按新周期重排，已经记录的考勤和收入保持不变。关闭保留后会清除手动调班。")
                Button("保存并重排") {
                    var p = store.plan; p.cycle = slots; p.anchor = Clock.key(anchor); p.skipped = nil
                    if !keep { p.overrides = [:] }; store.plan = p; dismiss()
                }
            }
        }.navigationTitle("排班规则")
    }
}
struct DutyEditor: View {
    @ObservedObject var store: IslandStore
    @State private var draft: Roster
    @Environment(\.dismiss) var dismiss
    init(store:IslandStore) { self.store = store; _draft = State(initialValue:store.plan) }
    var body: some View {
        Form {
            Toggle("独立值班轮期",isOn:$draft.dutyOn)
            if draft.dutyOn {
                TextField("值班名称",text:$draft.task.name)
                DatePicker("起算日",selection:Binding(get:{ Clock.parse(draft.dutyStart) ?? store.now },set:{ draft.dutyStart = Clock.key($0) }),displayedComponents:.date)
                Stepper("间隔 \(draft.interval) 天",value:$draft.interval,in:1...365)
                Palette(choice:$draft.task.color)
                Toggle("设置值班时段",isOn:$draft.task.work)
                if draft.task.work {
                    minutePicker("开始",$draft.task.start); minutePicker("结束",$draft.task.finish)
                    Toggle("结束时静默通知",isOn:$draft.dutyNotice)
                    Text("和普通班次重叠的时段只算一次，按两者较早的叫醒时间提醒。")
                }
                Section("未来三次") {
                    ForEach((0...1095).lazy.map { Clock.day(store.now,$0) }.filter { draft.rule.has($0) }.prefix(3).map { $0 },id:\.self) { d in
                        LabeledContent(Clock.key(d),value:Clock.weekday(d))
                    }
                }
            }
            Button("保存轮期") {
                var p = store.plan; p.preserveDuty(store.now); p.interval = draft.interval; p.dutyOn = draft.dutyOn; p.dutyStart = draft.dutyStart
                p.task = draft.task; p.dutyNotice = draft.dutyNotice; store.plan = p
                if p.dutyNotice && p.task.work && p.dutyOn { Task { await store.authorizeNotifications() } }
                dismiss()
            }.disabled(draft.dutyOn && draft.task.name.isEmpty)
        }.navigationTitle("自定义值班轮期")
    }
}
extension Island {
    func tile(_ date: Date,weekly: Bool) -> some View {
        let selected = Clock.distance(weekly ? now : focus,date) == 0, shift = plan.shift(date)
        let hours = store.book.hours(date,plan,now), duty = hours.assignment.duty
        let tone = colors[shift.color]
        return VStack(spacing:4) {
            if weekly { Text(String(Clock.weekday(date).suffix(1))).font(.caption).opacity(0.78) }
            Text(String(Clock.cal.component(.day,from:date))).font(.body.weight(.semibold))
                .frame(width:30,height:30).background { if hours.hasData && !weekly { Ring(values:hours.values,width:2.6) } }
            Text(shift.badge).font(.caption.weight(.medium)).lineLimit(1).minimumScaleFactor(0.6)
                .padding(.vertical,2).padding(.horizontal,5).foregroundStyle(selected ? Color.white : tone)
                .background((selected ? Color.white : tone).opacity(0.14),in:.rect(cornerRadius:7))
                .overlay(alignment:.topTrailing) { if let duty { Circle().fill(colors[duty.color]).frame(width:6,height:6).offset(x:3,y:-2) } }
                .overlay(alignment:.topLeading) { if plan.overrides[Clock.key(date)] != nil { Circle().fill(.orange).frame(width:5,height:5).offset(x:-3,y:-2) } }
            if !weekly {
                Text(hours.review != nil ? "核对" : Clock.hm(hours.hasData ? hours.total : hours.assignment.planned))
                    .font(.system(size:10)).lineLimit(1).minimumScaleFactor(0.65).opacity(0.8)
            }
        }.padding(.vertical,5).frame(maxWidth:.infinity).foregroundStyle(selected ? Color.white : Color.primary)
            .background(selected ? Color.deepBay : Color.clear,in:.rect(cornerRadius:16)).contentShape(Rectangle())
            .onTapGesture { edit(date) }.onLongPressGesture { focus = date; panel = .change }
            .accessibilityElement(children:.combine).accessibilityAddTraits(.isButton).accessibilityAction { edit(date) }
    }
    @ViewBuilder var scheduleContent: some View {
        let month = displayedMonth, first = (Clock.cal.component(.weekday,from:month)+5)%7
        let days = Clock.days(month,Clock.month(month,1)), shifts = days.map { plan.assignment($0) }
        header("排班")
        Frost {
            VStack(spacing:11) {
                HStack {
                    Button { displayedMonth = Clock.month(now); focus = now } label: { Text(verbatim:"\(Clock.cal.component(.year,from:month)) 年 \(Clock.cal.component(.month,from:month)) 月").font(.headline) }
                    Spacer()
                    Button { displayedMonth = Clock.month(month,-1) } label: { Image(systemName:"chevron.left") }.buttonStyle(.glass).accessibilityLabel("上个月")
                    Button { displayedMonth = Clock.month(month,1) } label: { Image(systemName:"chevron.right") }.buttonStyle(.glass).accessibilityLabel("下个月")
                }
                LazyVGrid(columns:Array(repeating:GridItem(.flexible(),spacing:3),count:7),spacing:2) {
                    ForEach(Array("一二三四五六日"),id:\.self) { ch in Text(String(ch)).font(.caption).foregroundStyle(.secondary) }
                    ForEach(0..<first,id:\.self) { _ in Color.clear.frame(height:1) }
                    ForEach(days,id:\.self) { date in tile(date,weekly:false) }
                }
                HStack { ForEach(0..<4,id:\.self) { i in Label { Text(["在岗","外出","午休","未计时"][i]) } icon: { Circle().fill(shades[i]).frame(width:8,height:8) } } }.font(.caption2)
                Divider()
                HStack { Text("排班 \(shifts.filter { $0.working }.count) 天"); Spacer(); Text("夜班 \(shifts.filter { $0.regular.night }.count) 次"); Spacer(); Text("值班 \(shifts.filter { $0.duty != nil }.count) 次") }.font(.footnote)
                LabeledContent("计划工时",value:Clock.hm(shifts.reduce(0) { $0+$1.planned }))
            }
        }
        Frost {
            VStack(spacing:14) {
                Button { panel = .rotation } label: { LabeledContent("自定义值班轮期",value:plan.dutyOn ? "每 \(plan.interval) 天 ›" : "未开启 ›") }
                Divider(); Button { panel = .cycle } label: { LabeledContent("排班规则",value:plan.cycle.map { plan.type($0).badge }.joined()+" ›").lineLimit(1) }
                Divider(); Button { panel = .shifts } label: { LabeledContent("班次类型",value:"\(plan.types.count) 种 ›") }
            }
        }
        Text("点日期查看详情，长按调班。无考勤时显示计划工时。").font(.caption).foregroundStyle(.secondary)
    }
    func dayDetail(_ changing: Bool) -> some View {
        let h = store.book.hours(focus,plan,now), a = h.assignment
        return Form {
            if !changing {
                Section(Clock.label(focus)+" · "+Clock.weekday(focus)) {
                    LabeledContent(a.regular.name,value:a.regular.range)
                    if let duty = a.duty { LabeledContent(duty.name,value:duty.work ? duty.range : "轮值") }
                    LabeledContent("计划 / 实际",value:Clock.hm(a.planned)+" / "+Clock.hm(h.total))
                    LabeledContent("当日收入",value:Payment.money(h.entry.income))
                    Button("查看当日统计") { report(focus) }
                }
            }
            Section("临时调班") {
                ForEach(plan.types) { shift in
                    Button { var p = plan; p.overrides[Clock.key(focus)] = shift.id; p.skipped = nil; store.plan = p; panel = nil } label: {
                        HStack { Text(shift.name); Spacer(); Text(shift.range).font(.caption); if shift.id == a.regular.id { Image(systemName:"checkmark") } }
                    }
                }
                if plan.overrides[Clock.key(focus)] != nil { Button("恢复原排班") { store.plan.overrides[Clock.key(focus)] = nil; panel = nil } }
            }
        }.navigationTitle(changing ? "调整班次" : "当日排班")
    }
}
