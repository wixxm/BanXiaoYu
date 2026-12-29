import SwiftUI
import AlarmKit
import UIKit

@main
struct BanXiaoYuApp: App {
    @UIApplicationDelegateAdaptor(IslandDelegate.self) var delegate
    var body: some Scene { WindowGroup { Island() } }
}

extension Color {
    static let sea = Color(red: 0.04, green: 0.53, blue: 0.56)
    static let mintBay = Color(red: 0.10, green: 0.71, blue: 0.65)
    static let deepBay = Color(red: 0.05, green: 0.33, blue: 0.45)
}

struct Frost<Content: View>: View {
    @Environment(\.colorScheme) var scheme
    let content: Content
    init(@ViewBuilder content: () -> Content) { self.content = content() }
    var body: some View {
        content.padding(16).frame(maxWidth: .infinity)
            .background(scheme == .dark ? Color.white.opacity(0.04) : Color.white.opacity(0.42))
            .background(.thinMaterial, in: .rect(cornerRadius: 26))
            .clipShape(.rect(cornerRadius: 26))
            .overlay { RoundedRectangle(cornerRadius: 26).stroke(.white.opacity(scheme == .dark ? 0.14 : 0.7)) }
            .shadow(color: .blue.opacity(0.055), radius: 13, y: 5)
    }
}


final class IslandDelegate: NSObject, UIApplicationDelegate {
    func application(_ application: UIApplication,didFinishLaunchingWithOptions options: [UIApplication.LaunchOptionsKey:Any]? = nil) -> Bool {
        _ = IslandStore.shared
        return true
    }
}
let colors: [Color] = [.red,.orange,.green,.sea,.blue,.indigo,.purple,.pink,.brown,.gray]
let shades: [Color] = [.mintBay,.blue,.orange,Color(red:0.67,green:0.75,blue:0.83)]
func minutePicker(_ label: String,_ minute: Binding<Int>) -> some View {
    DatePicker(label,selection: Binding(get:{ Clock.at(Clock.sample,minute.wrappedValue) },set:{ minute.wrappedValue = Clock.minute($0) }),displayedComponents:.hourAndMinute)
        .environment(\.locale,Locale(identifier:"zh_CN"))
}
struct Island: View {
    @ObservedObject var store = IslandStore.shared
    @AppStorage("night") var night = false
    @Environment(\.scenePhase) var scene
    @State var tab = Int(ProcessInfo.processInfo.environment["BXY_PREVIEW_TAB"] ?? "0") ?? 0
    @State var focus = IslandStore.demo ? Clock.sample : Date()
    @State var displayedMonth = Clock.month(IslandStore.demo ? Clock.sample : Date())
    @State var summary = 0
    @State var period = 1
    @State var filter = 0
    @State var panel: Panel?
    @State var skip: Wake?
    @State var importing = false
    @State var alarmConfirm = false
    @State var removeTone = false
    @State var testConfirm = false
    @State var showSleep = false
    enum Panel: Int,Identifiable {
        case edit, change, cycle, shifts, rotation, date, correction, payment, location, home, lunch, logs, about, alerts, tones, status, settlement
        var id: Int { rawValue }
    }
    var plan: Roster { store.plan }
    var now: Date { store.now }
    var tint: Color { night ? .mint : .sea }
    func edit(_ d: Date) { focus = d; panel = .edit }
    func report(_ d: Date) { focus = d; summary = 0; panel = nil; tab = 3 }
    var body: some View {
        TabView(selection:$tab) {
            Tab("今天",systemImage:"house.fill",value:0) { page(home:true) { homeContent } }
            Tab("排班",systemImage:"calendar",value:1) { page { scheduleContent } }
            Tab("闹钟",systemImage:"alarm.fill",value:2) { page { alarmContent } }
            Tab("统计",systemImage:"chart.bar.fill",value:3) { page { reportContent } }
            Tab("我的",systemImage:"person.fill",value:4) { page { profileContent } }
        }
        .tint(tint).preferredColorScheme(night ? .dark : .light)
        .environment(\.locale,Locale(identifier:"zh_CN"))
        .onChange(of:store.questions) { _,n in if n > 0 { panel = nil } }
        .fullScreenCover(isPresented:Binding(get:{store.questions > 0},set:{if !$0 { store.questions = 0 }})) {
            WakeQuiz(needed:store.questions) { store.questions = 0 }
        }
        .sheet(item:$panel) { item in
            NavigationStack {
                sheetContent(item).toolbar {
                    ToolbarItem(placement:.cancellationAction) { Button("关闭") { panel = nil } }
                }
            }.presentationDragIndicator(.visible).environment(\.locale,Locale(identifier:"zh_CN"))
                .alert("班小屿",isPresented:visible($store.message)) { Button("知道了") {} } message: { Text(store.message ?? "") }
        }
        .onChange(of:scene) { _,phase in if phase == .active { store.refresh() } }
        .onChange(of:tab) { _,i in if i == 2 { store.refreshAlarms() } }
        .onReceive(NotificationCenter.default.publisher(for:UIApplication.significantTimeChangeNotification)) { _ in store.refresh() }
        .task(id:scene) {
            guard scene == .active,!IslandStore.demo else { return }
            while !Task.isCancelled {
                store.clock = Date()
                let delay = 60 - Clock.cal.component(.second,from:now)
                try? await Task.sleep(for:.seconds(delay))
                if Task.isCancelled { return }
                if Clock.minute(Date()) % 60 == 0 { store.refresh() }
            }
        }
        .alert("班小屿",isPresented:Binding(get:{panel == nil && store.message != nil},set:{ if !$0 { store.message = nil } })) { Button("知道了") {} } message: { Text(store.message ?? "") }
        .alert("跳过这次叫醒？",isPresented:visible($skip),presenting:skip) { w in
            Button("取消",role:.cancel) {}; Button("跳过") { store.plan.skipped = w.date }
        } message: { w in Text("\(Clock.label(w.date)) \(Clock.time(w.date)) · \(w.title)") }
    }
    func visible<T>(_ b: Binding<T?>) -> Binding<Bool> { Binding(get:{b.wrappedValue != nil},set:{if !$0 { b.wrappedValue = nil }}) }
    @ViewBuilder func sheetContent(_ item: Panel) -> some View {
        switch item {
        case .cycle: CycleEditor(store:store)
        case .shifts: TypeList(store:store)
        case .rotation: DutyEditor(store:store)
        case .edit,.change: dayDetail(item == .change)
        case .date: DatePicker("查看日期",selection:$focus,displayedComponents:.date).datePickerStyle(.graphical).padding()
        case .correction: RecordEditor(store:store, date:focus)
        case .payment: MoneyEditor(store:store,date:focus)
        case .location,.home: PlaceEditor(store:store, home:item == .home)
        case .lunch: LunchEditor(store:store)
        case .logs: LogView(store:store)
        case .about: aboutContent
        case .alerts: leadContent
        case .tones: toneContent
        case .status: statusContent
        case .settlement: Form { Stepper("每月 \(plan.settlement) 日起算",value:$store.plan.settlement,in:1...31); Text("短月自动使用月末。") }.navigationTitle("结算周期")
        }
    }
    func page<C: View>(home: Bool = false, @ViewBuilder content: () -> C) -> some View {
        let pageContent = content()
        return GeometryReader { proxy in
            let width = proxy.size.width
            ScrollView {
                VStack(spacing: 13) { pageContent }
                    .padding(.horizontal, 16).padding(.bottom, 32)
                    .frame(width: width)
                    .background(alignment: .top) {
                        Image(night ? "Dusk" : "Dawn").resizable()
                            .frame(width: width, height: width * 1.05)
                            .mask(LinearGradient(colors: [.black, .clear], startPoint: UnitPoint(x: 0, y: home ? 0.76 : 0), endPoint: UnitPoint(x: 0, y: home ? 1 : 0.55)))
                            .offset(y: -proxy.safeAreaInsets.top).allowsHitTesting(false)
                    }
            }.scrollIndicators(.hidden)
        }
        .background((night ? Color(red: 0.05, green: 0.11, blue: 0.20) : Color(red: 0.91, green: 0.95, blue: 1)).ignoresSafeArea())
    }
    var theme: some View {
        Button { night.toggle() } label: { Image(systemName: night ? "sun.max.fill" : "moon.fill").frame(width: 26, height: 30) }
            .buttonStyle(.glass).foregroundStyle(.primary).accessibilityLabel("切换昼夜")
    }
    func header(_ title: String) -> some View {
        HStack { Text(title).font(.largeTitle.bold()); Spacer(); theme }.padding(.horizontal, 5).padding(.top, 10)
    }

    var homeContent: some View {
        let current = plan.activeDay(now), assignment = plan.assignment(current)
        let shift = assignment.visible(now), countdown = plan.countdown(now)
        let work = store.book.hours(store.day,plan,now)
        return VStack(spacing:13) {
            GeometryReader { size in
                VStack(alignment: .leading, spacing: 6) {
                    HStack {
                        Button { displayedMonth = Clock.month(now); focus = now; tab = 1 } label: {
                            HStack(alignment: .firstTextBaseline) {
                                Text(Clock.label(now)).font(.title2.bold()); Text(Clock.weekday(now)).font(.subheadline)
                            }
                        }.buttonStyle(.plain)
                        Spacer(); theme
                    }.padding(.bottom, 6)
                    Button { edit(current) } label: {
                        HStack(spacing: 6) {
                            Image(systemName: shift.night ? "moon.fill" : "sun.max.fill").foregroundStyle(.orange)
                            Text((Clock.distance(current, now) == 1 ? "昨日 · " : "") + shift.name).bold()
                            if shift.work { Text(shift.range) }
                        }.font(.footnote).lineLimit(1).minimumScaleFactor(0.75)
                    }.buttonStyle(.glass).foregroundStyle(.primary)
                    Text(countdown.0).font(.system(size: 68, weight: .semibold, design: .rounded))
                        .monospacedDigit().tracking(-2).lineLimit(1).minimumScaleFactor(0.45)
                        .frame(width: size.size.width * 0.57, alignment: .leading)
                    Text(countdown.1).font(.subheadline.weight(.medium))
                }.padding(.horizontal, 7).padding(.top, 8)
            }.frame(height: 244)

            alarmRow
            if let duty = assignment.duty {
                Frost { LabeledContent(duty.name,value:duty.work ? duty.range : "今日轮值").foregroundStyle(colors[duty.color]) }
            }
            WorkCard(hours:work) { report(store.day) }
            punchControls(work)
            Frost {
                VStack(spacing:10) {
                    HStack { Text("本周排班").font(.headline); Spacer(); Button("日历 ›") { focus = now; displayedMonth = Clock.month(now); tab = 1 }.font(.subheadline) }
                    HStack(spacing:3) { ForEach(Clock.week(now),id:\.self) { date in tile(date,weekly:true) } }
                }
            }
            Frost { DisclosureGroup("睡眠建议",isExpanded:$showSleep) {
                Text(shift.night ? "夜班后尽量遮光补觉，班前可安排一次短睡。" : shift.work ? "根据下次叫醒时间预留 7 至 9 小时睡眠。" : "今天休息，尽量保持规律作息。")
                    .font(.subheadline).padding(.top,8)
            } }
            if IslandStore.demo { Text("模拟器预览 · 示例数据").font(.caption).foregroundStyle(.secondary) }
        }
    }
    @ViewBuilder func punchControls(_ work: Hours) -> some View {
        if !IslandStore.demo {
            Frost {
                VStack(spacing:12) {
                    if plan.track.automatic { Text(store.locationStatus).font(.footnote).foregroundStyle(.secondary) }
                    if work.review != nil || work.entry.record.excluded || work.entry.record.last == .end {
                        Button("核对考勤与收入") { report(work.day) }
                    } else {
                        HStack {
                            switch work.entry.record.last {
                            case nil: Button("手动到岗") { store.punch(.inside) }
                            case .inside:
                                Button("外出") { store.punch(.away) }; Button("午休") { store.punch(.lunch) }; Button("下班") { store.punch(.end) }
                            case .away,.lunch,.field:
                                Button("我已返岗") { store.punch(.inside) }
                                if work.entry.record.last != .lunch { Button("外勤结束") { store.punch(.end) } }
                            case .end: EmptyView()
                            }
                        }.buttonStyle(.bordered)
                    }
                }
            }
        }
    }
}
