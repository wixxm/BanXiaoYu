import SwiftUI
import AlarmKit

@main
struct BanXiaoYuApp: App {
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

struct Island: View {
    @AppStorage("night") var night = false
    @AppStorage("liveMode") var live = false
    @Environment(\.scenePhase) var scene
    @State var plan = (UserDefaults.standard.data(forKey: "roster.v1").flatMap { try? JSONDecoder().decode(Roster.self, from: $0) }) ?? Roster()
    #if targetEnvironment(simulator)
    @State var tab = Int(ProcessInfo.processInfo.environment["BXY_PREVIEW_TAB"] ?? "0") ?? 0
    #else
    @State var tab = 0
    #endif
    @State var focus = Clock.sample
    @State var displayedMonth = Clock.month(Clock.sample)
    @State var summary = false
    @State var panel: Panel?
    @State var skipConfirmation: Wake?
    @State var registerConfirmation: Wake?
    @State var pending: [Alarm] = []
    @State var problem: String?
    @State var busy = false
    @State var tick = Date()
    enum Panel: Int, Identifiable { case edit, rotation, date, about; var id: Int { rawValue } }
    var now: Date { live ? tick : Clock.sample }
    var tint: Color { night ? .mint : .sea }
    var body: some View {
        TabView(selection: $tab) {
            Tab("今天", systemImage: "house.fill", value: 0) { page(home: true) { homeContent } }
            Tab("排班", systemImage: "calendar", value: 1) { page { scheduleContent } }
            Tab("闹钟", systemImage: "alarm.fill", value: 2) { page { alarmContent } }
            Tab("统计", systemImage: "chart.bar.fill", value: 3) { page { reportContent } }
            Tab("我的", systemImage: "person.fill", value: 4) { page { profileContent } }
        }
        .tint(tint).preferredColorScheme(night ? .dark : .light)
        .sheet(item: $panel) { item in sheetContent(item).presentationDetents([.medium, .large]).presentationDragIndicator(.visible) }
        .onAppear { restart() }
        .onChange(of: live) { _, _ in restart() }
        .onChange(of: scene) { _, phase in if phase == .active { tick = Date(); checkAlarms() } }
        .onChange(of: tab) { _, index in if index == 2 { checkAlarms() } }
        .task(id: live && scene == .active) {
            guard live && scene == .active else { return }
            while !Task.isCancelled {
                tick = Date()
                let delay = 60 - Clock.cal.component(.second, from: tick)
                try? await Task.sleep(for: .seconds(delay))
            }
        }
        .alert("跳过这一次叫醒？", isPresented: visible($skipConfirmation), presenting: skipConfirmation) { wake in
            Button("取消", role: .cancel) {}
            Button("跳过") { plan.skipped = wake.date; save() }
        } message: { wake in Text("\(Clock.label(wake.date)) \(Clock.time(wake.date)) · 只改变班表预估，不会取消已登记的系统闹钟。") }
        .alert("登记一次系统闹钟？", isPresented: visible($registerConfirmation), presenting: registerConfirmation) { wake in
            Button("取消", role: .cancel) {}
            Button("登记") { Task { await register(wake) } }
        } message: { wake in Text("\(Clock.label(wake.date)) \(Clock.time(wake.date)) · \(wake.shift.name)。后续调班不会自动改动这次系统闹钟。") }
        .alert("闹钟状态", isPresented: visible($problem)) { Button("知道了") {} } message: { Text(problem ?? "") }
    }
    func visible<T>(_ value: Binding<T?>) -> Binding<Bool> {
        Binding(get: { value.wrappedValue != nil }, set: { if !$0 { value.wrappedValue = nil } })
    }
    func restart() {
        tick = Date(); focus = now; displayedMonth = Clock.month(now); summary = false
        checkAlarms()
    }
    func save() {
        if let data = try? JSONEncoder().encode(plan) { UserDefaults.standard.set(data, forKey: "roster.v1") }
    }
    func revise() { plan.skipped = nil; save() }
    func edit(_ d: Date) { focus = d; panel = .edit }
    func report(_ d: Date) { focus = d; summary = false; panel = nil; tab = 3 }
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
        let current = plan.activeDay(now), shift = plan.shift(current), countdown = plan.countdown(now)
        return VStack(spacing: 13) {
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
                            Image(systemName: shift == .night ? "moon.fill" : "sun.max.fill").foregroundStyle(.orange)
                            Text((Clock.distance(current, now) == 1 ? "昨日 · " : "") + shift.name).bold()
                            if shift != .off { Text(shift.range) }
                        }.font(.footnote).lineLimit(1).minimumScaleFactor(0.75)
                    }.buttonStyle(.glass).foregroundStyle(.primary)
                    Text(countdown.0).font(.system(size: 68, weight: .semibold, design: .rounded))
                        .monospacedDigit().tracking(-2).lineLimit(1).minimumScaleFactor(0.45)
                        .frame(width: size.size.width * 0.56, alignment: .leading)
                    Text(countdown.1).font(.subheadline.weight(.medium))
                }.padding(.horizontal, 7).padding(.top, 8)
            }.frame(height: 244)
            alarmRow
            if live { Frost { Text("实时时钟模式 · 尚未开启考勤记录").font(.subheadline) } }
            else { WorkCard(date: now) { report(now) } }
            Frost {
                VStack(spacing: 10) {
                    HStack {
                        Text("本周排班").font(.headline); Spacer()
                        Button("日历 ›") { focus = now; displayedMonth = Clock.month(now); tab = 1 }.font(.subheadline)
                    }
                    HStack(spacing: 3) { ForEach(Clock.week(now), id: \.self) { date in tile(date, weekly: true) } }
                }
            }
            Text(live ? "班表推算仅供参考，系统闹钟需单独登记" : "示例数据 · 2026 年 12 月 29 日 14:18 · 在「我的」切换实时时钟")
                .font(.caption).foregroundStyle(.secondary).multilineTextAlignment(.center)
        }
    }
}
