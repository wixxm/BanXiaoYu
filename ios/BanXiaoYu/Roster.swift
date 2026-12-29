import Foundation

enum Shift: Int, CaseIterable, Codable {
    case day, night, off
    var name: String { ["白班", "夜班", "休息"][rawValue] }
    var range: String { ["08:00 – 17:30", "20:00 – 次日 08:00", "自由安排"][rawValue] }
    var start: Int { self == .day ? 480 : 1200 }
    var end: Int { self == .day ? 1050 : 1920 }
}

struct Wake: Identifiable, Equatable {
    let date: Date
    let shift: Shift
    var id: Date { date }
}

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

struct Roster: Codable {
    var overrides: [String: Shift] = [:]
    var interval = 6
    var dutyStart = "2026-12-31"
    var lead = 45
    var enabled = true
    var skipped: Date?

    func shift(_ d: Date) -> Shift {
        if let adjusted = overrides[Clock.key(d)] { return adjusted }
        let offset = Clock.distance(Clock.sample, d)
        let cycle: [Shift] = [.day, .day, .night, .night, .off, .off]
        return cycle[(offset % 6 + 6) % 6]
    }
    func duty(_ d: Date) -> Bool {
        Clock.distance(Clock.parse(dutyStart) ?? Clock.sample, d) % max(1, interval) == 0
    }
    func next(_ now: Date, count: Int = 1) -> [Wake] {
        guard enabled else { return [] }
        var result = [Wake]()
        for n in 0...90 {
            let d = Clock.day(now, n), s = shift(d)
            guard s != .off else { continue }
            let when = Clock.at(d, s.start).addingTimeInterval(Double(-lead * 60))
            if when > now && when != skipped { result.append(Wake(date: when, shift: s)) }
            if result.count == count { break }
        }
        return result
    }
    func activeDay(_ now: Date) -> Date {
        let prior = Clock.day(now, -1)
        return shift(prior) == .night && now < Clock.at(prior, Shift.night.end) ? prior : Clock.day(now)
    }
    func countdown(_ now: Date) -> (String, String) {
        let d = activeDay(now), s = shift(d)
        if s == .off { return ("休息日", "好好享受今天") }
        let start = Clock.at(d, s.start), end = Clock.at(d, s.end)
        if now >= end { return ("已下班", "辛苦了，早点休息") }
        let before = now < start
        let minutes = Int(ceil((before ? start : end).timeIntervalSince(now) / 60))
        return (Clock.hm(minutes), before ? "距上班" : "距下班")
    }
}

// Demo records are immutable. Changing the roster must not rewrite observed attendance.
struct SampleHours {
    let minutes: [Int]
    let live: Bool
    var total: Int { minutes[0] + minutes[1] }
    init?(_ date: Date) {
        let n = Clock.distance(Clock.sample, date)
        guard (-28...0).contains(n), Roster().shift(date) != .off else { return nil }
        live = n == 0
        minutes = live ? [293, 25, 60, 132] : [456, 24, 60, 0]
    }
}
