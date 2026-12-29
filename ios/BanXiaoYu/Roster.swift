import Foundation

enum Clock {
    static var cal: Calendar {
        var c = Calendar(identifier: .gregorian)
        c.firstWeekday = 2
        c.timeZone = .autoupdatingCurrent
        return c
    }
    static var sample: Date { cal.date(from: DateComponents(year: 2026, month: 12, day: 29, hour: 14, minute: 18))! }
    static func day(_ d: Date, _ n: Int = 0) -> Date {
        cal.date(byAdding: .day, value: n, to: cal.startOfDay(for: d))!
    }
    static func distance(_ a: Date, _ b: Date) -> Int {
        cal.dateComponents([.day], from: day(a), to: day(b)).day ?? 0
    }
    static func at(_ d: Date, _ minute: Int) -> Date {
        let start = day(d, minute / 1440)
        return cal.date(bySettingHour: minute / 60 % 24, minute: minute % 60, second: 0, of: start) ?? start
    }
    static func key(_ d: Date) -> String {
        let c = cal.dateComponents([.year, .month, .day], from: d)
        return String(format: "%04d-%02d-%02d", c.year!, c.month!, c.day!)
    }
    static func parse(_ key: String) -> Date? {
        let v = key.split(separator: "-").compactMap { Int($0) }
        guard v.count == 3 else { return nil }
        return cal.date(from: DateComponents(year: v[0], month: v[1], day: v[2]))
    }
    static func label(_ d: Date) -> String { "\(cal.component(.month, from: d))月\(cal.component(.day, from: d))日" }
    static func weekday(_ d: Date) -> String { "周" + String(Array("日一二三四五六")[cal.component(.weekday, from: d)-1]) }
    static func hm(_ m: Int) -> String { String(format: "%02d:%02d", m / 60, m % 60) }
    static func time(_ d: Date) -> String { hm(cal.component(.hour, from: d) * 60 + cal.component(.minute, from: d)) }
    static func week(_ d: Date) -> [Date] {
        let delta = (cal.component(.weekday, from: d) + 5) % 7
        return (0..<7).map { day(d, $0-delta) }
    }
    static func month(_ d: Date, _ delta: Int = 0) -> Date {
        let first = cal.date(from: cal.dateComponents([.year, .month], from: d))!
        return cal.date(byAdding: .month, value: delta, to: first)!
    }
}


extension Clock {
    static func minute(_ date: Date) -> Int { cal.component(.hour, from: date) * 60 + cal.component(.minute, from: date) }
    static func stamp(_ date: Date, relativeTo day: Date) -> String {
        let n = distance(day, date)
        return (n == 0 ? "" : n == 1 ? "次日 " : n == -1 ? "前日 " : label(date) + " ") + time(date)
    }
    static func days(_ start: Date, _ end: Date) -> [Date] { (0..<max(0,distance(start,end))).map { day(start,$0) } }
    static func boundary(_ d: Date, _ n: Int) -> Date {
        day(month(d), min(max(1,n),cal.range(of: .day,in: .month,for: d)!.count)-1)
    }
    static func period(_ focus: Date, _ kind: Int, _ settlement: Int) -> (Date, Date) {
        if kind == 0 { let a = week(focus)[0]; return (a, day(a,7)) }
        if kind == 2 {
            let a = cal.date(from: cal.dateComponents([.year],from: focus))!
            return (a,month(a,12))
        }
        if kind == 3 {
            let n = day(focus) < boundary(focus,settlement) ? -1 : 0
            return (boundary(month(focus,n),settlement),boundary(month(focus,n+1),settlement))
        }
        return (month(focus), month(focus,1))
    }
}

struct Shift: Identifiable, Equatable, Codable {
    var id: String
    var name: String
    var badge: String
    var start: Int
    var finish: Int
    var color: Int
    var work = true
    var end: Int { work ? finish + (finish <= start ? 1440 : 0) : 0 }
    var night: Bool { work && (start < 300 || start >= 1080) }
    var range: String { work ? Clock.hm(start) + (end >= 1440 ? " – 次日 " : " – ") + Clock.hm(finish) : "全天休息" }
    static let base = [
        Shift(id:"早",name:"早班",badge:"早",start:480,finish:960,color:1),
        Shift(id:"中",name:"中班",badge:"中",start:960,finish:0,color:4),
        Shift(id:"夜",name:"夜班",badge:"夜",start:0,finish:480,color:5),
        Shift(id:"白",name:"白班",badge:"白",start:480,finish:1200,color:3),
        Shift(id:"晚",name:"晚班",badge:"晚",start:1200,finish:480,color:6),
        Shift(id:"休",name:"休息",badge:"休",start:0,finish:0,color:9,work:false)
    ]
    static var off: Shift { base[5] }
}
struct Assignment {
    let day: Date
    let regular: Shift
    let duty: Shift?
    var shifts: [Shift] { ([regular] + [duty].compactMap { $0 }).filter { $0.work }.sorted { $0.start < $1.start } }
    var working: Bool { !shifts.isEmpty }
    var start: Date { Clock.at(day, shifts.first?.start ?? 0) }
    var end: Date { Clock.at(day, shifts.map(\.end).max() ?? 0) }
    var planned: Int {
        var sum = 0, cursor = 0
        for shift in shifts { sum += max(0, shift.end - max(cursor, shift.start)); cursor = max(cursor, shift.end) }
        return sum
    }
    func visible(_ now: Date) -> Shift {
        shifts.first { Clock.at(day,$0.end) > now } ?? shifts.last ?? regular
    }
}
struct Wake: Identifiable, Equatable, Codable {
    let date: Date
    let title: String
    let lead: Int
    var id: Date { date }
}
struct Place: Equatable, Codable {
    var lat: Double
    var lon: Double
    var radius: Int
    func distance(_ a: Double, _ b: Double) -> Double {
        let rad = Double.pi / 180
        let y = sin((a-lat)*rad/2), x = sin((b-lon)*rad/2)
        let h = y*y + cos(lat*rad)*cos(a*rad)*x*x
        return 12742000 * asin(sqrt(min(1,max(0,h))))
    }
}
struct Tracking: Equatable, Codable {
    var company: Place?
    var home: Place?
    var automatic = false, smart = true, lunch = false, remind = true
    var begins = 690, returns = 810, lead = 20
    var overlaps: Bool {
        guard let c = company, let h = home else { return false }
        return c.distance(h.lat,h.lon) <= Double(c.radius + h.radius)
    }
    func window(_ assignment: Assignment) -> DateInterval? {
        let duration = (returns - begins + 1440) % 1440
        guard lunch, assignment.working, (1...360).contains(duration) else { return nil }
        var s = begins
        if Clock.at(assignment.day,s + duration) <= assignment.start { s += 1440 }
        let start = max(assignment.start,Clock.at(assignment.day,s)), end = Clock.at(assignment.day,s+duration)
        return end > start && end < assignment.end ? DateInterval(start:start,end:end) : nil
    }
}
struct Roster: Codable, Equatable {
    static let templates = ["早早中中夜夜休休","白晚休休","白白晚晚休休","白白白白白休休"]
    static let titles = ["四班三倒","白晚休休","两班倒 · 上四休二","长白班 · 上五休二"]
    var types = Shift.base
    var cycle = templates[2].map { String($0) }
    var anchor = "2026-12-29"
    var overrides: [String:String] = [:]
    var interval = 6, dutyStart = "2026-12-31"
    var dutyOn = true, dutyNotice = true
    var task = Shift(id:"duty",name:"值班",badge:"值",start:480,finish:1020,color:1,work:false)
    var lead = 45, enabled = true, restWake = false, restTime = 510
    var leads: [String:Int] = [:]
    var skipped: Date?
    var sync = false, snooze = true, tone = "dawn", intensity = 1
    var questions: Int { [0,1,3][intensity] }
    var track = Tracking()
    var settlement = 1
    var history: [String:DutyRule] = [:]
    struct DutyRule: Codable, Equatable {
        var anchor: String, every: Int, shift: Shift
        func has(_ d: Date) -> Bool {
            every > 0 && Clock.distance(Clock.parse(anchor) ?? Clock.sample,d) % every == 0
        }
    }
    var rule: DutyRule { DutyRule(anchor:dutyStart,every:dutyOn ? interval : 0,shift:task) }
    mutating func preserveDuty(_ today: Date) {
        let key = Clock.key(today)
        if history[key] == nil { history[key] = rule }
    }
    func type(_ code: String) -> Shift { types.first { $0.id == code } ?? .off }
    func shift(_ d: Date) -> Shift {
        if let code = overrides[Clock.key(d)] { return type(code) }
        guard !cycle.isEmpty else { return .off }
        let n = Clock.distance(Clock.parse(anchor) ?? Clock.sample,d), count = cycle.count
        return type(cycle[(n % count + count) % count])
    }
    func duty(_ d: Date) -> Bool { dutyShift(d) != nil }
    func dutyShift(_ d: Date) -> Shift? {
        let key = Clock.key(d)
        let r = history.keys.filter { $0 > key }.min().flatMap { history[$0] } ?? rule
        return r.has(d) ? r.shift : nil
    }
    func assignment(_ d: Date) -> Assignment { Assignment(day:Clock.day(d),regular:shift(d),duty:dutyShift(d)) }
    func next(_ now: Date, count: Int = 1, lunch: Wake? = nil) -> [Wake] {
        var list = [Wake]()
        if let w = lunch, w.date > now, w.date != skipped { list.append(w) }
        if !enabled && !restWake { return list }
        for n in 0...400 {
            if list.count >= count + 2 { break }
            let d = Clock.day(now,n), a = assignment(d)
            let wake: Wake?
            if a.working {
                guard enabled else { continue }
                wake = a.shifts.map { s -> Wake in
                    let m = leads[s.id] ?? lead
                    return Wake(date:Clock.at(d,s.start).addingTimeInterval(-Double(m * 60)),title:s.name,lead:m)
                }.min { $0.date < $1.date }
            } else {
                wake = restWake ? Wake(date:Clock.at(d,restTime),title:"休息日",lead:0) : nil
            }
            if let w = wake, w.date > now, w.date != skipped, !list.contains(where: { $0.date == w.date }) { list.append(w) }
        }
        return Array(list.sorted { $0.date < $1.date }.prefix(count))
    }
    func activeDay(_ now: Date) -> Date {
        let prior = Clock.day(now,-1)
        return now < assignment(prior).end ? prior : Clock.day(now)
    }
    func arrivalDay(_ now: Date) -> Date? {
        let d = activeDay(now), a = assignment(d), b = assignment(Clock.day(now,1))
        if a.working && now < a.end { return d }
        if b.working && b.start.timeIntervalSince(now) <= 14400 { return b.day }
        return nil
    }
    func countdown(_ now: Date) -> (String,String) {
        let d = activeDay(now), shift = assignment(d).visible(now)
        if !shift.work { return ("休息日","好好享受今天") }
        let start = Clock.at(d,shift.start), end = Clock.at(d,shift.end)
        if now >= end { return ("已下班","辛苦了，早点休息") }
        let before = now < start
        return (Clock.hm(Int(ceil((before ? start : end).timeIntervalSince(now)/60))),before ? "距上班" : "距下班")
    }
    static func migrated(_ data: Data?) -> Roster {
        struct Legacy: Decodable { var overrides:[String:Int]; var lead:Int; var enabled:Bool; var dutyStart:String; var interval:Int; var skipped:Date? }
        var result = Roster()
        if let data, let old = try? JSONDecoder().decode(Legacy.self,from:data) {
            result.types[3].finish = 1050; result.types[4].name = "夜班"; result.types[4].badge = "夜"
            result.overrides = old.overrides.mapValues { [0:"白",1:"晚"][$0] ?? "休" }
            result.interval = max(1,old.interval); result.lead = old.lead; result.enabled = old.enabled
            result.dutyStart = old.dutyStart; result.skipped = old.skipped
        }
        return result
    }
}
