import SwiftUI
import AlarmKit
import CoreLocation
import CoreMotion
import UserNotifications
import AVFoundation

struct Diagnostics: Codable {
    static let categories = ["定位","考勤","运动触发","连续确认","闹钟","系统"]
    var on = false, kinds = Set(Diagnostics.categories)
}
struct LogLine: Codable, Identifiable {
    var id = UUID()
    let at: Date, category: String, text: String
    var line: String { Clock.key(at)+" "+Clock.time(at)+" ["+category+"] "+text }
}
struct Archive: Codable {
    var plan: Roster
    var book = Journal()
    var debug = Diagnostics()
}
@MainActor final class IslandStore: NSObject, ObservableObject, CLLocationManagerDelegate {
    static let shared = IslandStore()
    static let demo = ProcessInfo.processInfo.environment["BXY_PREVIEW_TAB"] != nil
    static var stateURL: URL { FileManager.default.urls(for:.applicationSupportDirectory,in:.userDomainMask)[0].appendingPathComponent("BanXiaoYu", isDirectory:true) }
    @Published var plan: Roster { didSet {
        guard plan != oldValue else { return }
        persist()
        if plan.track != oldValue.track { engine = TrackingEngine(); configureLocation() }
        if plan.rule != oldValue.rule || plan.dutyNotice != oldValue.dutyNotice { refreshNotices() }
        if plan.sync || oldValue.sync { requestSync() }
        if plan.track.automatic && plan.track == oldValue.track && (plan.cycle != oldValue.cycle || plan.anchor != oldValue.anchor || plan.overrides != oldValue.overrides || plan.types != oldValue.types || plan.rule != oldValue.rule) { configureLocation() }
    } }
    @Published var book: Journal { didSet { persist() } }
    @Published var debug: Diagnostics { didSet { persist() } }
    @Published var logs = [LogLine]()
    @Published var message: String?
    @Published var questions = 0
    @Published var checkAt: Date?
    @Published var pending: [Alarm] = []
    @Published var alarmStatus = "尚未开启自动登记"
    @Published var syncing = false
    @Published var locationStatus = "未开启自动考勤"
    @Published var fix: CLLocation?
    @Published var permission: CLAuthorizationStatus = .notDetermined
    @Published var noticeAllowed = false
    @Published var clock = Date()
    @Published var updateText = "仅点按时连接 GitHub"
    @Published var updateURL: URL?
    @Published var soundName = UserDefaults.standard.string(forKey:"importedName") ?? "我的音乐"
    private let locator = CLLocationManager()
    private let motion = CMMotionManager()
    private var engine = TrackingEngine()
    private var next: Timer?
    private var once = false, dirty = false, locked = false, activeMotion = false
    private var player: AVAudioPlayer?

    private var noticeTask: Task<Void,Never>?
    var now: Date { Self.demo ? Clock.sample : clock }
    var day: Date { book.displayDay(now,plan) }
    var wakes: [Wake] { plan.next(now,count:12,lunch:book.lunchWake(now,plan)) }
    var alarmAllowed: Bool { AlarmManager.shared.authorizationState == .authorized }
    var canLocate: Bool { permission == .authorizedAlways || permission == .authorizedWhenInUse }
    var precise: Bool { locator.accuracyAuthorization == .fullAccuracy }
    override init() {
        let file = Self.stateURL.appendingPathComponent("data.json")
        var state = Archive(plan:Roster.migrated(UserDefaults.standard.data(forKey:"roster.v1")))
        var failed = false
        if Self.demo {
            state = Archive(plan:Roster(),book:.sample()); state.plan.types[3].finish = 1050
            state.plan.types[4].name = "夜班"; state.plan.types[4].badge = "夜"
        } else if FileManager.default.fileExists(atPath:file.path) {
            do { state = try JSONDecoder().decode(Archive.self,from:Data(contentsOf:file)) } catch { failed = true }
        } else if UserDefaults.standard.data(forKey:"roster.v1") == nil {
            state.plan.anchor = Clock.key(Date()); state.plan.dutyOn = false; state.plan.dutyStart = Clock.key(Date())
        }
        plan = state.plan; book = state.book; debug = state.debug
        super.init()
        if failed { locked = true; message = "无法读取本地数据，为避免覆盖原记录已暂停写入。请解锁后重新打开。"; return }
        guard !Self.demo else { return }
        if let data = try? Data(contentsOf:Self.stateURL.appendingPathComponent("log.json")),let lines = try? JSONDecoder().decode([LogLine].self,from:data) { logs = lines; prune() }
        locator.delegate = self; permission = locator.authorizationStatus
        persist(); configureLocation(); refresh(); log("系统","启动应用")
    }
    func write<T: Encodable>(_ item:T,_ name:String) throws {
        var dir = Self.stateURL
        try FileManager.default.createDirectory(at:dir,withIntermediateDirectories:true)
        var attr = URLResourceValues(); attr.isExcludedFromBackup = true; try dir.setResourceValues(attr)
        try JSONEncoder().encode(item).write(to:dir.appendingPathComponent(name),options:[.atomic,.completeFileProtectionUntilFirstUserAuthentication])
    }
    func persist() {
        guard !Self.demo,!locked else { return }
        do { try write(Archive(plan:plan,book:book,debug:debug),"data.json") }
        catch { message = "保存失败，请检查设备存储空间。" }
    }
    func prune() {
        let cutoff = Clock.day(Date(),-6)
        logs.removeAll { $0.at < cutoff }
        var bytes = 0
        for i in logs.indices.reversed() where Clock.cal.isDateInToday(logs[i].at) {
            bytes += logs[i].line.utf8.count + 120
            if bytes > 512*1024 { logs.remove(at:i) }
        }
        if !Self.demo && !locked { try? write(logs,"log.json") }
    }
    func log(_ category:String,_ text:String) {
        guard debug.on,debug.kinds.contains(category) else { return }
        logs.append(LogLine(at:Date(),category:category,text:text)); prune()
    }
    func refresh() {
        clock = Date(); guard !Self.demo,!locked else { return }
        permission = locator.authorizationStatus
        if !canLocate && plan.track.automatic { plan.track.automatic = false }
        if plan.track.automatic { locate() }
        refreshNotices(); refreshAlarms()
        if plan.sync || !WakeService.saved.isEmpty { requestSync() }
    }
    func refreshAlarms() {
        guard !Self.demo,alarmAllowed else { pending = []; if plan.sync { alarmStatus = "没有闹钟权限" }; return }
        do { pending = try AlarmManager.shared.alarms.sorted { alarmTime($0) < alarmTime($1) } }
        catch { alarmStatus = error.localizedDescription }
    }
    func alarmTime(_ alarm: Alarm) -> Date { if case .fixed(let date)? = alarm.schedule { return date }; return .distantFuture }
    func requestSync() {
        guard !Self.demo,!locked else { return }
        dirty = true
        if syncing { return }
        syncing = true
        Task {
            defer { syncing = false }
            while dirty {
                dirty = false
                do {
                    guard alarmAllowed else { alarmStatus = "请在系统设置允许闹钟"; break }
                    let time = Date(), lunch = book.lunchWake(time,plan)
                    let target = plan.sync ? plan.next(time,count:12,lunch:lunch) : []
                    let n = try await WakeService.synchronize(target,plan)
                    alarmStatus = n == 0 ? "无自动登记的闹钟" : "已登记 \(n) 次 · 至 " + Clock.label(target.last?.date ?? time)
                    if n > 0 && WakeService.saved.values.contains(where:{ $0.sound.isEmpty }) { alarmStatus += " · 使用系统备用音" }
                    log("闹钟","自动登记 \(n) 次")
                } catch { alarmStatus = "登记未完成 · " + error.localizedDescription; log("闹钟","登记未完成") }
                refreshAlarms()
            }
        }
    }
    func enableAlarms() async {
        guard !Self.demo else { return }
        do { try await WakeService.authorize(); plan.sync = true; requestSync() } catch { message = error.localizedDescription }
    }
    func cancel(_ alarm: Alarm) {
        do {
            try AlarmManager.shared.cancel(id:alarm.id)
            if let old = WakeService.saved.removeValue(forKey:alarm.id) { plan.skipped = old.wake.date }
            refreshAlarms()
        } catch { message = error.localizedDescription }
    }
    func testAlarm() async {
        guard !Self.demo else { return }
        do {
            try await WakeService.authorize()
            let sound = (try? Tone.sound(plan)) ?? ""
            _ = try await WakeService.install(Wake(date:Date().addingTimeInterval(15),title:"测试响铃",lead:0),sound:sound,snooze:plan.snooze,questions:plan.questions)
            refreshAlarms(); message = "测试闹钟已登记，请锁屏等待 15 秒。"
        } catch { message = error.localizedDescription }
    }
    func preview(_ name:String?) {
        player?.stop(); guard let name else { return }
        do {
            var p = plan; p.tone = name
            let sound = try Tone.sound(p)
            player = try AVAudioPlayer(contentsOf:Tone.folder.appendingPathComponent(sound)); player?.play()
        } catch { message = error.localizedDescription }
    }
    func refreshNotices() {
        guard !Self.demo else { return }
        noticeTask?.cancel()
        noticeTask = Task {
            let auth = await UNUserNotificationCenter.current().notificationSettings().authorizationStatus
            if Task.isCancelled { return }
            noticeAllowed = auth == .authorized || auth == .provisional
            do { try await WakeService.notices(plan) } catch { log("系统","值班结束提醒未登记") }
        }
    }
    func authorizeNotifications() async {
        guard !Self.demo else { return }
        do { _ = try await UNUserNotificationCenter.current().requestAuthorization(options:[.alert,.sound]); refreshNotices() }
        catch { message = error.localizedDescription }
    }
    func authorizeBackground() { if !Self.demo { locator.requestAlwaysAuthorization() } }
    func locate(manual: Bool = false) {
        guard !Self.demo else { return }
        if manual { once = true }
        if permission == .notDetermined { locator.requestWhenInUseAuthorization(); return }
        guard canLocate else { once = false; locationStatus = "定位权限未开启"; return }
        locator.requestLocation()
    }
    func configureLocation() {
        guard !Self.demo,!locked else { return }
        next?.invalidate(); checkAt = nil; motion.stopAccelerometerUpdates(); activeMotion = false; engine = TrackingEngine()
        locator.stopMonitoringSignificantLocationChanges(); locator.stopUpdatingLocation()
        for region in locator.monitoredRegions { locator.stopMonitoring(for:region) }
        guard canLocate,plan.track.automatic,let c = plan.track.company else { locationStatus = "未开启自动考勤"; return }
        locator.desiredAccuracy = kCLLocationAccuracyBest
        locator.distanceFilter = 35; locator.pausesLocationUpdatesAutomatically = true
        locator.allowsBackgroundLocationUpdates = permission == .authorizedAlways
        if permission == .authorizedAlways {
            if CLLocationManager.significantLocationChangeMonitoringAvailable() { locator.startMonitoringSignificantLocationChanges() }
            if CLLocationManager.isMonitoringAvailable(for:CLCircularRegion.self) {
                for (tag,place) in [("work",Optional(c)),("home",plan.track.lunch ? plan.track.home : nil)] {
                    if let p = place {
                        locator.startMonitoring(for:CLCircularRegion(center:.init(latitude:p.lat,longitude:p.lon),radius:Double(p.radius),identifier:tag))
                    }
                }
            }
        }
        locator.startUpdatingLocation(); locationStatus = "等待有效位置"; scheduleCheck(30)
    }
    func scheduleCheck(_ after: TimeInterval) {
        next?.invalidate(); guard plan.track.automatic else { return }
        checkAt = Date().addingTimeInterval(max(5,after))
        next = Timer.scheduledTimer(withTimeInterval:max(5,after),repeats:false) { [weak self] _ in
            Task { @MainActor in self?.locate(); self?.scheduleCheck(60) }
        }
    }
    func motionWatch() {
        let on = plan.track.automatic && plan.track.smart && book[day].raw.last == .inside && now < plan.assignment(day).end
        guard on != activeMotion else { return }; activeMotion = on
        if !on { motion.stopAccelerometerUpdates(); return }
        guard motion.isAccelerometerAvailable else { return }
        motion.accelerometerUpdateInterval = 0.5
        motion.startAccelerometerUpdates(to:.main) { [weak self] data,_ in
            guard let a = data?.acceleration,abs(sqrt(a.x*a.x+a.y*a.y+a.z*a.z)-1) > 0.21 else { return }
            Task { @MainActor in
                guard let self, self.activeMotion,Date() >= self.engine.cooldown else { return }
                self.engine.movement(at:Date()); self.log("运动触发","运动后复查"); self.locate()
            }
        }
    }
    func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        permission = manager.authorizationStatus
        if permission == .denied || permission == .restricted { plan.track.automatic = false; once = false; fix = nil }
        configureLocation(); if once && canLocate { locate() }
    }
    func locationManager(_ manager: CLLocationManager,didFailWithError error: Error) {
        locationStatus = "定位失败，等待重试"; log("定位",locationStatus)
        if once { once = false; message = error.localizedDescription }
    }
    func locationManager(_ manager: CLLocationManager,didEnterRegion region: CLRegion) { fence() }
    func locationManager(_ manager: CLLocationManager,didExitRegion region: CLRegion) { fence() }
    func locationManagerDidPauseLocationUpdates(_ manager: CLLocationManager) { locationStatus = "系统已暂停连续定位"; scheduleCheck(60) }
    func fence() {
        guard plan.track.automatic else { return }; log("运动触发","围栏变化")
        locator.startUpdatingLocation(); locate()
    }
    func locationManager(_ manager: CLLocationManager,didUpdateLocations locations: [CLLocation]) {
        guard let last = locations.last,canLocate else { return }
        clock = Date(); fix = last; once = false
        guard plan.track.automatic else { return }
        var journal = book
        let change = engine.observe(plan:plan,book:&journal,lat:last.coordinate.latitude,lon:last.coordinate.longitude,accuracy:last.horizontalAccuracy,fix:last.timestamp,now:clock)
        locationStatus = engine.evidence.reason + (engine.leftHome ? " · 已离家" : "")
        log("定位",locationStatus + " · 精度 \(Int(max(0,last.horizontalAccuracy))) 米")
        if engine.evidence.candidate != nil { log("连续确认",engine.evidence.reason) }
        if let change {
            book = journal; log("考勤",change)
            if plan.sync { requestSync() }
            if noticeAllowed {
                let content = UNMutableNotificationContent(); content.title = "班小屿 · " + change; content.body = Clock.time(clock)
                UNUserNotificationCenter.current().add(UNNotificationRequest(identifier:"attendance",content:content,trigger:nil)) { _ in }
            }
        }
        let shift = plan.assignment(book.displayDay(clock,plan))
        let nearWork = shift.working && shift.start.timeIntervalSince(clock) < 14400 && clock.timeIntervalSince(shift.end) < 21600
        locator.distanceFilter = nearWork ? (engine.nextDelay <= 30 ? 10 : 75) : 500
        locator.desiredAccuracy = nearWork ? kCLLocationAccuracyNearestTenMeters : kCLLocationAccuracyKilometer
        motionWatch(); scheduleCheck(engine.nextDelay)
    }
    func punch(_ kind: Activity) {
        if !Self.demo { clock = Date() }
        let d = book[day].record.events.isEmpty ? (plan.arrivalDay(now) ?? day) : day
        if book.punch(kind,at:now,day:d) { log("考勤","手动" + kind.rawValue); if plan.sync { requestSync() }; motionWatch() }
        else { message = "请在每日统计中修正这条记录。" }
    }
    func checkUpdate() async {
        updateText = "正在查询…"; updateURL = nil
        do {
            let endpoint = URL(string:"https://api.github.com/repos/wixxm/BanXiaoYu/releases?per_page=50")!
            var request = URLRequest(url:endpoint,cachePolicy:.reloadIgnoringLocalCacheData,timeoutInterval:12)
            request.setValue("BanXiaoYu-iOS",forHTTPHeaderField:"User-Agent")
            let (data,response) = try await URLSession.shared.data(for:request)
            guard (response as? HTTPURLResponse)?.statusCode == 200 else { throw URLError(.badServerResponse) }
            struct Release: Decodable { let tag_name:String, prerelease:Bool, draft:Bool; let body:String? }
            let releases = try JSONDecoder().decode([Release].self,from:data)
            let ios = releases.filter { !$0.prerelease && !$0.draft && $0.tag_name.range(of:#"^ios-v[0-9]+\.[0-9]+\.[0-9]+$"#,options:.regularExpression) != nil }
            guard let latest = ios.max(by: { $0.tag_name.compare($1.tag_name,options:.numeric) == .orderedAscending }) else { updateText = "暂未发布 iOS 正式版"; return }
            let version = String(latest.tag_name.dropFirst(5)), installed = Bundle.main.object(forInfoDictionaryKey:"CFBundleShortVersionString") as? String ?? "0.2.0"
            if version.compare(installed,options:.numeric) == .orderedDescending {
                updateText = "发现 iOS \(version)\n" + String((latest.body ?? "").prefix(600))
                updateURL = URL(string:"https://github.com/wixxm/BanXiaoYu/releases/tag/" + latest.tag_name)
            } else { updateText = "已是最新版本" }
        } catch { updateText = "查询失败，请稍后重试" }
    }
}
