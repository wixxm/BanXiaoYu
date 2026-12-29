import SwiftUI

struct Ring: View {
    let values: [Int], width: CGFloat
    var body: some View {
        let sum = CGFloat(max(1,values.reduce(0,+)))
        ZStack {
            Circle().stroke(.secondary.opacity(0.12),lineWidth:width)
            ForEach(0..<4,id:\.self) { i in
                let start = CGFloat(values.prefix(i).reduce(0,+))/sum
                let size = CGFloat(values[i])/sum
                if size > 0 {
                    Circle().trim(from:start,to:start+size-min(0.008,size/5)).stroke(shades[i],lineWidth:width).rotationEffect(.degrees(-90))
                }
            }
        }
    }
}
struct WorkCard: View {
    let hours: Hours
    var open: (() -> Void)? = nil
    var body: some View {
        Frost {
            VStack(alignment:.leading,spacing:15) {
                HStack {
                    Text(open == nil ? "当日工时" : "当班工时").font(.headline)
                    Text(hours.status).font(.caption2.bold()).foregroundStyle(Color.sea).padding(.vertical,5).padding(.horizontal,9).background(.mint.opacity(0.12),in:Capsule())
                    Spacer(); if let open { Button("详情 ›",action:open).font(.subheadline) }
                }
                if hours.hasData {
                    HStack(spacing:16) {
                        ZStack {
                            Ring(values:hours.values,width:9)
                            VStack(spacing:3) { Text(Clock.hm(hours.total)).font(.system(.title2,design:.rounded,weight:.bold)); Text("累计工时").font(.caption).foregroundStyle(.secondary) }
                        }.frame(width:100,height:100).padding(5)
                        LazyVGrid(columns:[GridItem(.flexible()),GridItem(.flexible())],spacing:12) {
                            ForEach(0..<4,id:\.self) { i in
                                VStack(alignment:.leading,spacing:2) {
                                    HStack(spacing:5) { Circle().fill(shades[i]).frame(width:8,height:8); Text(["在岗","外出","午休","未计时"][i]).font(.caption).foregroundStyle(.secondary) }
                                    Text(Clock.hm(hours.values[i])).font(.system(.title3,design:.rounded,weight:.semibold)).lineLimit(1).minimumScaleFactor(0.65).padding(.leading,12)
                                }
                            }
                        }
                    }
                }
                if let reason = hours.review { Label(reason,systemImage:"exclamationmark.circle").font(.footnote).foregroundStyle(.orange) }
                if hours.entry.correction != nil { Text("已手动修正 · 可撤销").font(.caption) }
            }
        }
    }
}
struct RecordEditor: View {
    @ObservedObject var store: IslandStore
    var date: Date
    @State private var draft: Record
    @Environment(\.dismiss) var dismiss
    init(store:IslandStore,date:Date) {
        self.store = store; self.date = date
        var record = store.book[date].record; record.excluded = false
        if record.events.isEmpty {
            let a = store.plan.assignment(date)
            let from = min(a.working ? a.start : Clock.at(date,480),store.now)
            record.events = [Punch(time:from,kind:.inside)]
            if a.working && a.end < store.now { record.events.append(Punch(time:a.end,kind:.end)) }
        }
        _draft = State(initialValue:record)
    }
    func save(_ value:Record?) {
        store.book[date].correction = value
        if let first = store.book[date].record.events.first, store.now.timeIntervalSince(first.time) < 86400,
           store.book[date].record.last != .end, !store.book[date].record.excluded { store.book.active = Clock.key(date) }
        if store.plan.sync { store.requestSync() }; dismiss()
    }
    var body: some View {
        Form {
            Section("按时间顺序填写，可跨午夜") {
                ForEach($draft.events) { $p in
                    VStack {
                        Picker("状态",selection:$p.kind) { ForEach(Activity.allCases,id:\.self) { k in Text(k.rawValue).tag(k) } }
                        DatePicker("时间",selection:$p.time,in:Clock.day(date,-1)...store.now,displayedComponents:[.date,.hourAndMinute])
                    }
                }.onDelete { draft.events.remove(atOffsets:$0) }
                Button("添加时间点") {
                    let t = draft.events.last?.time.addingTimeInterval(1800) ?? Clock.day(date)
                    let k: Activity = draft.last == .inside ? .away : .inside
                    draft.events.append(Punch(time:min(t,store.now),kind:k))
                }
                Text("外出后返岗计外出工时，最后一次离开默认结束计时。外勤持续至下一条记录。午休不计工时。左滑移除时间点。 ").font(.footnote)
            }
            TextField("备注",text:$draft.note,axis:.vertical)
            if let reason = draft.validation { Text(reason).foregroundStyle(.orange) }
            else {
                let preview = Hours(date,store.plan,Entry(raw:draft),store.now)
                LabeledContent("修正后工时",value:Clock.hm(preview.total))
            }
            Button("保存修正") { save(draft) }.disabled(draft.validation != nil)
            if !store.book[date].raw.events.isEmpty { Button("排除误记，保留收入",role:.destructive) { var r = draft; r.excluded = true; save(r) } }
            if store.book[date].correction != nil { Button("撤销修正，恢复原始考勤") { save(nil) } }
            Text("修正保留原始记录。为免定位覆盖，修正后的该班次需手动维护，撤销后恢复自动识别。").font(.caption)
        }.navigationTitle(Clock.label(date)+" · 考勤")
    }
}
struct MoneyEditor: View {
    @ObservedObject var store: IslandStore
    var date: Date
    @State var name = ""
    @State var amount = ""
    @State var editing: UUID?
    var body: some View {
        Form {
            Section("当日收入 · "+Payment.money(store.book[date].income)) {
                ForEach(store.book[date].payments) { p in
                    Button { editing = p.id; name = p.title; amount = String(Payment.money(p.cents).dropFirst()) } label: { LabeledContent(p.title,value:Payment.money(p.cents)) }
                }.onDelete { offsets in store.book[date].payments.remove(atOffsets:offsets); clear() }
            }
            Section(editing == nil ? "新增一笔" : "编辑这笔收入") {
                TextField("名称，如计件、补贴",text:$name); TextField("金额（元）",text:$amount).keyboardType(.decimalPad)
                Button("保存收入") {
                    guard let cents = Payment.parse(amount) else { return }
                    let p = Payment(id:editing ?? UUID(),title:name.isEmpty ? "当日收入" : name,cents:cents)
                    if let i = store.book[date].payments.firstIndex(where: { $0.id == p.id }) { store.book[date].payments[i] = p }
                    else { store.book[date].payments.append(p) }; clear()
                }.disabled(Payment.parse(amount) == nil)
                if editing != nil { Button("取消编辑") { clear() } }
            }
        }.navigationTitle(Clock.label(date)+" · 收入")
    }
    func clear() { editing = nil; name = ""; amount = "" }
}
extension Island {
    @ViewBuilder var reportContent: some View {
        header("统计")
        Picker("统计",selection:$summary) { Text("每日").tag(0);Text("汇总").tag(1);Text("热力").tag(2) }.pickerStyle(.segmented)
        if summary == 1 {
            Picker("周期",selection:$period) { Text("周").tag(0); Text("月").tag(1); Text("年").tag(2); Text("结算期").tag(3) }.pickerStyle(.segmented)
        }
        HStack {
            Button { move(-1) } label: { Image(systemName:"chevron.left") }.buttonStyle(.glass).accessibilityLabel("上一期")
            Spacer(); Button { panel = .date } label: { Text(Clock.key(focus)+" · "+Clock.weekday(focus)).font(.headline) }.buttonStyle(.plain); Spacer()
            Button { move(1) } label: { Image(systemName:"chevron.right") }.buttonStyle(.glass).accessibilityLabel("下一期")
        }
        if summary == 0 { dayReport }
        else if summary == 1 { totals }
        else { HeatView(store:store,date:$focus,open:report) }
    }
    func move(_ n:Int) {
        if summary == 0 { focus = Clock.day(focus,n); return }
        if summary == 1 && period == 0 { focus = Clock.day(focus,7*n); return }
        if summary == 1 && period == 3 {
            let start = Clock.period(focus,3,plan.settlement).0
            focus = Clock.boundary(Clock.month(start,n),plan.settlement); return
        }
        focus = Clock.month(focus,summary == 1 && period == 2 ? n*12 : n)
    }
    @ViewBuilder var dayReport: some View {
        let h = store.book.hours(focus,plan,now)
        WorkCard(hours:h)
        Frost {
            VStack(spacing:12) {
                LabeledContent(h.assignment.regular.name,value:h.assignment.regular.range)
                if let duty = h.assignment.duty { LabeledContent(duty.name,value:duty.work ? duty.range : "轮值") }
                LabeledContent("计划 / 超计划",value:Clock.hm(h.assignment.planned)+" / "+Clock.hm(h.over))
                if Clock.day(focus) <= Clock.day(now) {
                    HStack { Button(h.hasData ? "修正考勤" : "补录考勤") { panel = .correction }; Spacer(); Button("收入 · "+Payment.money(h.entry.income)+" ›") { panel = .payment } }
                }
                if !h.entry.record.note.isEmpty { Text(h.entry.record.note) }
            }
        }
        if h.hasData {
            Frost {
                VStack(alignment:.leading,spacing:14) {
                    Text("进出时间线").font(.headline)
                    ForEach(h.entry.record.events) { event in
                        HStack {
                            Circle().fill(shades[event.kind.index]).frame(width:10,height:10)
                            Text(event.kind.rawValue); if event.automatic { Text("自动").font(.caption).foregroundStyle(.secondary) }
                            Spacer(); Text(Clock.stamp(event.time,relativeTo:focus)).monospacedDigit()
                        }
                    }
                    if h.entry.correction == nil && h.entry.raw.events.contains(where:{ $0.kind == .lunch }) {
                        Button(h.entry.skipLunch == true ? "恢复这次午休" : "取消这次午休") {
                            store.book[focus].skipLunch = h.entry.skipLunch != true
                            if plan.sync { store.requestSync() }
                        }
                    }
                    if h.entry.record.last == .away { Text("最后一次离开暂作下班，再次到岗自动计入中途外出。").font(.footnote) }
                }
            }
        }
        if !h.entry.payments.isEmpty { Frost { VStack { ForEach(h.entry.payments) { p in LabeledContent(p.title,value:Payment.money(p.cents)) } } } }
    }
    @ViewBuilder var totals: some View {
        let bounds = Clock.period(focus,period,plan.settlement)
        let r = Report(start:bounds.0,end:bounds.1,plan:plan,book:store.book,now:now)
        Frost {
            VStack(spacing:11) {
                Text(Clock.key(r.start)+" 至 "+Clock.key(Clock.day(r.end,-1))).font(.subheadline.bold())
                LabeledContent("累计工时",value:Clock.hm(r.total)); LabeledContent("出勤 / 夜班",value:"\(r.days) 天 / \(r.nights) 天")
                LabeledContent("外出 / 午休",value:Clock.hm(r.away)+" / "+Clock.hm(r.rest)); LabeledContent("超出计划",value:Clock.hm(r.extra))
                DisclosureGroup("收入 · "+Payment.money(r.income)) {
                    ForEach(r.rows.filter { !$0.entry.payments.isEmpty }) { h in
                        Button { report(h.day) } label: { LabeledContent(Clock.label(h.day),value:Payment.money(h.entry.income)) }
                    }
                }
                if bounds.0 <= now {
                    Menu("记收入 · 选择本期日期") {
                        ForEach(r.rows.filter { $0.day <= now }.reversed()) { h in
                            Button(Clock.label(h.day)+" · "+h.assignment.regular.name) { focus = h.day; panel = .payment }
                        }
                    }
                }
                if period == 3 { Button("每月 \(plan.settlement) 日起算 · 修改") { panel = .settlement } }
            }
        }
        if period == 1 || period == 3 {
            Frost {
                VStack(alignment:.leading,spacing:9) {
                    Text("每周工时").font(.headline)
                    ForEach(r.weeks.indices,id:\.self) { i in
                        LabeledContent(r.weeks[i].0,value:Clock.hm(r.weeks[i].1))
                        ProgressView(value:Double(r.weeks[i].1),total:Double(max(1,r.weeks.map { $0.1 }.max() ?? 1)))
                    }
                    Text("出勤日历").font(.headline)
                    LazyVGrid(columns:Array(repeating:GridItem(.flexible()),count:7)) {
                        ForEach(0..<((Clock.cal.component(.weekday,from:r.start)+5)%7),id:\.self) { _ in Color.clear.frame(height:1) }
                        ForEach(r.rows,id:\.day) { h in
                            Button { report(h.day) } label: { Text(String(Clock.cal.component(.day,from:h.day))).frame(width:30,height:30).background(Color.sea.opacity(h.total > 0 ? 0.35 : 0.04),in:Circle()) }
                        }
                    }
                }
            }
        }
        Frost {
            VStack(spacing:9) {
                Text("工作强度").font(.headline)
                LabeledContent("最长连续上班 / 夜班",value:"\(r.streak) 天 / \(r.nightStreak) 天")
                LabeledContent("≥ 10 小时",value:"\(r.longDays) 天")
                LabeledContent("日均 / 最长",value:Clock.hm(r.total/max(1,r.days))+" / "+Clock.hm(r.longest))
                LabeledContent("最短休息间隔",value:r.gap.map(Clock.hm) ?? "—")
                if r.nightStreak >= 2 { Text("本期连续夜班较多，注意安排休息。").font(.caption).foregroundStyle(.secondary) }
                if r.overlaps > 0 { Text("有 \(r.overlaps) 处工时重叠，请核对").foregroundStyle(.orange) }
            }
        }
        Frost {
            LazyVStack(spacing:14) {
                Picker("每日明细",selection:$filter) { ForEach(0..<5,id:\.self) { i in Text(["全部","值班","外出","超计划","待核对"][i]).tag(i) } }.pickerStyle(.segmented)
                let rows = r.filtered(filter)
                if rows.isEmpty { Text("本期没有符合条件的记录").foregroundStyle(.secondary) }
                ForEach(rows) { h in
                    Button { report(h.day) } label: { LabeledContent(Clock.label(h.day)+" · "+h.assignment.regular.name,value:h.review == nil ? Clock.hm(h.total) : "待核对 ›") }
                }
                Text("跨夜归开班日。超计划按每天结束后的差额相加，超过 24 小时未下班的记录不计入。").font(.caption).foregroundStyle(.secondary)
            }
        }
    }
}
struct HeatView: View {
    @ObservedObject var store: IslandStore
    @Binding var date: Date
    var open: (Date)->Void
    var body: some View {
        let bounds = Clock.period(date,1,1)
        let r = Report(start:bounds.0,end:bounds.1,plan:store.plan,book:store.book,now:store.now)
        let year = Clock.period(date,2,1)
        let days = Clock.days(year.0,year.1)
        VStack(spacing:13) {
            Frost {
                VStack(alignment:.leading,spacing:7) {
                    Text("本月轮班节律").font(.headline)
                    HStack { Text("    00"); Spacer(); Text("06"); Spacer(); Text("12"); Spacer(); Text("18"); Spacer(); Text("23") }.font(.caption2)
                    ForEach(0..<7,id:\.self) { i in
                        HStack(spacing:2) {
                            Text(String(Array("一二三四五六日")[i])).font(.caption)
                            ForEach(0..<24,id:\.self) { j in
                                RoundedRectangle(cornerRadius:2).fill(Color.sea.opacity(min(1,0.08+Double(r.byHour[i][j])*0.19))).frame(height:18)
                                    .accessibilityLabel("\(j) 点 · \(r.byHour[i][j]) 班")
                            }
                        }
                    }
                    Text("按自然小时统计计划班次，颜色越深排班越多。").font(.caption)
                }
            }
            Frost {
                VStack(alignment:.leading) {
                    Text("全年实际工时").font(.headline)
                    LazyVGrid(columns:Array(repeating:GridItem(.flexible(),spacing:3),count:14),spacing:3) {
                        ForEach(days,id:\.self) { d in
                            let h = store.book.hours(d,store.plan,store.now)
                            Button { open(d) } label: {
                                RoundedRectangle(cornerRadius:4).fill(Color.sea.opacity(min(1,0.07+Double(h.total)/780))).aspectRatio(1,contentMode:.fit)
                                    .overlay { if Clock.cal.component(.day,from:d) == 1 { Text(String(Clock.cal.component(.month,from:d))).font(.system(size:9)) } }
                            }.accessibilityLabel(Clock.label(d)+Clock.hm(h.total))
                        }
                    }
                    Text("数字标记月初，点方格看当日统计。").font(.caption)
                }
            }
        }
    }
}
