import Foundation

enum Activity: String, Codable, CaseIterable {
    case inside = "在岗", away = "外出", lunch = "午休", end = "下班", field = "外勤"
    var index: Int { switch self { case .inside: return 0; case .away,.field: return 1; case .lunch: return 2; case .end: return 3 } }
}
struct Punch: Codable, Equatable, Identifiable {
    var id = UUID()
    var time: Date
    var kind: Activity
    var automatic = false
}
struct Payment: Codable, Equatable, Identifiable {
    var id = UUID()
    var title = ""
    var cents = 0
    static func parse(_ text: String) -> Int? {
        let s = text.trimmingCharacters(in:.whitespacesAndNewlines)
        guard s.range(of:#"^[0-9]{1,9}([.][0-9]{1,2})?$"#,options:.regularExpression) != nil,
              let decimal = Decimal(string:s,locale:Locale(identifier:"en_US_POSIX")) else { return nil }
        return NSDecimalNumber(decimal:decimal*100).intValue
    }
    static func money(_ cents: Int) -> String { String(format:"¥%d.%02d",cents/100,cents%100) }
}
struct Record: Codable, Equatable {
    var events = [Punch]()
    var note = ""
    var excluded = false
    var last: Activity? { events.last?.kind }
    var validation: String? {
        if excluded { return nil }
        guard events.first?.kind == .inside else { return "第一条必须是到岗记录" }
        for (a,b) in zip(events,events.dropFirst()) {
            if b.time <= a.time { return "请按先后顺序填写，时间不能相同" }
            if a.kind == .end || a.kind == b.kind { return "请检查重复状态或下班后的记录" }
        }
        if events.last!.time.timeIntervalSince(events.first!.time) > 36*3600 { return "一条班次不能超过 36 小时" }
        return nil
    }
}
struct Entry: Codable, Equatable {
    var raw = Record()
    var correction: Record?
    var payments = [Payment]()
    var skipLunch: Bool?
    var record: Record {
        if let correction { return correction }
        guard skipLunch == true else { return raw }
        var copy = raw
        copy.events.removeAll { $0.kind == .lunch }
        // A manual pause and resume can leave two adjacent arrival events.
        var compact = [Punch]()
        for event in copy.events where event.kind != compact.last?.kind { compact.append(event) }
        copy.events = compact
        return copy
    }
    var income: Int { payments.reduce(0) { $0+$1.cents } }
}
struct Segment {
    let from: Date, to: Date, kind: Activity
    var minutes: Int { max(0, Int(floor(to.timeIntervalSince1970/60))-Int(floor(from.timeIntervalSince1970/60))) }
}
struct Hours: Identifiable {
    var id: Date { day }
    let day: Date, entry: Entry, assignment: Assignment
    var pieces = [Segment]()
    var values = [0,0,0,0]
    var review: String?
    var status = "暂无记录"
    var total: Int { values[0] + values[1] }
    var over: Int { closed ? max(0,total-assignment.planned) : 0 }
    var closed: Bool { entry.record.last == .end || entry.record.last == .away }
    var hasData: Bool { !entry.record.events.isEmpty && !entry.record.excluded }
    init(_ d: Date, _ plan: Roster, _ item: Entry, _ now: Date) {
        day = Clock.day(d); entry = item; assignment = plan.assignment(d)
        let r = item.record, events = r.events
        values[3] = assignment.planned
        if r.excluded { status = "已排除"; return }
        guard let first = events.first, let last = events.last else { return }
        if (last.kind == .inside || last.kind == .field) && now.timeIntervalSince(first.time) > 86400 {
            review = "超过 24 小时未记下班，未计入汇总"; status = "待核对"; return
        }
        if !assignment.working && assignment.duty == nil { review = "休息日有记录" }
        switch last.kind {
        case .inside: status = "在岗中"
        case .away: status = now < assignment.end ? "外出中" : "已离开"
        case .field: status = "外勤中"
        case .lunch:
            status = now < assignment.end ? "午休中" : "未返岗"
            if now >= assignment.end { review = "午休后未记录返岗" }
        case .end: status = "已下班"
        }
        for (i,event) in events.enumerated() where event.kind != .end {
            let until: Date
            if i+1 < events.count { until = min(events[i+1].time,now) }
            else if event.kind == .away { continue }
            else if event.kind == .lunch { until = min(now,assignment.end) }
            else { until = now }
            if until > event.time {
                let segment = Segment(from:event.time,to:until,kind:event.kind)
                pieces.append(segment); values[event.kind.index] += segment.minutes
            }
        }
        values[3] = max(0,assignment.planned-total-values[2])
    }
}
struct Journal: Codable {
    var days = [String:Entry]()
    var active: String?
    subscript(_ d: Date) -> Entry {
        get { days[Clock.key(d)] ?? Entry() }
        set { days[Clock.key(d)] = newValue }
    }
    func displayDay(_ now: Date, _ plan: Roster) -> Date {
        if let key = active, let d = Clock.parse(key), let r = days[key]?.record,
           let t = r.events.first?.time, now.timeIntervalSince(t) < 86400, !r.excluded, r.last != .end,
           now < plan.assignment(d).end.addingTimeInterval(21600) { return d }
        return plan.activeDay(now)
    }
    func hours(_ d: Date,_ plan: Roster,_ now: Date) -> Hours { Hours(d,plan,self[d],now) }
    func lunchWake(_ now: Date,_ plan: Roster) -> Wake? {
        guard plan.track.remind,plan.track.automatic,let key = active,let d = Clock.parse(key),days[key]?.record.last == .lunch,
              days[key]?.record.excluded == false, days[key]?.correction == nil, let window = plan.track.window(plan.assignment(d)),
              let time = days[key]?.record.events.last?.time, time >= window.start, time < window.end else { return nil }
        let wake = window.end.addingTimeInterval(-Double(plan.track.lead * 60))
        return wake > now ? Wake(date:wake,title:"午休结束 · 返岗",lead:plan.track.lead) : nil
    }
    @discardableResult mutating func punch(_ kind: Activity, at time: Date, day: Date, auto: Bool = false) -> Bool {
        let key = Clock.key(day)
        var item = self[day]
        if auto && item.correction != nil { return false }
        var record = item.correction ?? item.raw
        guard !record.excluded, record.last != .end, record.last != kind,
              (record.events.isEmpty ? kind == .inside : time > record.events.last!.time) else { return false }
        if kind == .lunch { item.skipLunch = nil }
        if kind == .end && record.last == .away {
            record.events[record.events.count-1].kind = .field
        }
        record.events.append(Punch(time:time,kind:kind,automatic:auto))
        guard record.validation == nil else { return false }
        if item.correction != nil { item.correction = record } else { item.raw = record }
        self[day] = item; active = kind == .end ? nil : key
        return true
    }
    static func sample() -> Journal {
        var book = Journal()
        for offset in -28...0 {
            let d = Clock.day(Clock.sample,offset), shift = Roster().shift(d)
            if !shift.work { continue }
            let s = shift.start
            for (m,k) in [(0,Activity.inside),(120,.away),(145,.inside),(240,.lunch),(300,.inside)] {
                book.punch(k,at:Clock.at(d,s+m),day:d)
            }
            if offset < 0 { book.punch(.end,at:Clock.at(d,s+540),day:d) }
        }
        return book
    }
}

// Only independent, accurate location fixes can change a shift. Events from fences and motion only request a fix.
struct Evidence {
    var latest = Date.distantPast
    var candidate: (inside: Bool, time: Date)?
    var marginal: Date?
    var reason = "等待定位"
    static func side(_ distance: Double, _ accuracy: Double, _ radius: Int) -> Bool? {
        guard distance.isFinite, accuracy > 0, accuracy <= min(100, Double(radius)*0.7),
              abs(distance-Double(radius)) > max(10,accuracy) else { return nil }
        return distance < Double(radius)
    }
    mutating func accept(distance: Double, accuracy: Double, radius: Int, fix: Date, now: Date,
                         previous: Bool?, smart: Bool) -> (Bool,Date)? {
        guard fix > latest, (-1.0...45.0).contains(now.timeIntervalSince(fix)) else { reason = "重复或过期"; return nil }
        latest = fix
        if let c = candidate, fix.timeIntervalSince(c.time) > 120 { candidate = nil }
        if let t = marginal, fix.timeIntervalSince(t) > 300 { marginal = nil }
        guard let inside = Self.side(distance,accuracy,radius) else {
            if previous == nil, accuracy > 0, accuracy <= min(70,Double(radius)*0.5), distance <= Double(radius)*0.8,
               Double(radius)-distance >= accuracy*0.65, marginal == nil { marginal = fix }
            reason = "精度不足或误差覆盖边界"; return nil
        }
        reason = inside ? "公司内" : "公司外"
        if !inside { marginal = nil }
        if previous == nil {
            let first = marginal; marginal = nil; candidate = nil
            if let t = first, inside, fix.timeIntervalSince(t) >= 10 { return (true,t) }
            return (inside,fix)
        }
        if !smart || previous == inside { candidate = nil; return (inside,fix) }
        reason = inside ? "等待返岗复核" : "等待离开复核"
        guard let c = candidate, c.inside == inside else { candidate = (inside,fix); return nil }
        guard fix.timeIntervalSince(c.time) >= 15 else { return nil }
        candidate = nil; reason = inside ? "确认返岗" : "确认离开"; return (inside,c.time)
    }
}
struct TrackingEngine {
    var evidence = Evidence()
    var nextDelay: TimeInterval = 300
    var leftHome = false
    var shiftKey: String?
    var burstUntil = Date.distantPast, cooldown = Date.distantPast
    mutating func movement(at time: Date, near: Bool = false) {
        if time < cooldown { return }
        burstUntil = time.addingTimeInterval(near ? 300 : 120); cooldown = time.addingTimeInterval(600)
    }
    mutating func observe(plan: Roster, book: inout Journal, lat: Double, lon: Double, accuracy: Double, fix: Date, now: Date) -> String? {
        let track = plan.track
        guard track.automatic, let c = track.company else { return nil }
        let distance = c.distance(lat,lon)
        let active = book.active.flatMap(Clock.parse)
        let current = active.flatMap { d -> Date? in
            guard let first = book[d].raw.events.first, now.timeIntervalSince(first.time) < 86400,
                  book[d].raw.last != .end, now < plan.assignment(d).end.addingTimeInterval(21600) else { return nil }
            if book[d].raw.last != .inside, now >= plan.assignment(d).end, plan.arrivalDay(now) != d { return nil }
            return d
        }
        guard let d = current ?? plan.arrivalDay(fix) else { nextDelay = 900; evidence = Evidence(); leftHome = false; return nil }
        if shiftKey != Clock.key(d) { shiftKey = Clock.key(d); evidence = Evidence(); leftHome = false }
        let a = plan.assignment(d), r = book[d].raw
        if r.last == .end || book[d].correction != nil { nextDelay = 900; return nil }
        if r.events.isEmpty && a.start.timeIntervalSince(fix) > 14400 { nextDelay = min(1800,a.start.timeIntervalSince(fix)); return nil }
        let effective = book[d].record
        let previous: Bool? = effective.events.isEmpty ? nil : effective.last == .inside
        let near = abs(distance - Double(c.radius)) <= max(25,min(100,Double(c.radius)*0.4))
        if track.smart && near { movement(at:now,near:true) }
        let confirmed = evidence.accept(distance:distance,accuracy:accuracy,radius:c.radius,fix:fix,now:now,previous:previous,smart:track.smart && now < a.end)
        defer {
            let age = now.timeIntervalSince(a.start)
            let state = book[d].raw
            if evidence.candidate != nil || (age >= 0 && age < 300 && state.events.isEmpty) || now < burstUntil { nextDelay = 30 }
            else if state.last == .lunch,let window = track.window(a) {
                let wake = window.end.addingTimeInterval(-Double(track.lead*60))
                if now < wake { nextDelay = min(600,wake.timeIntervalSince(now)) }
                else { nextDelay = now.timeIntervalSince(wake) < 1200 ? 120 : 600 }
            }
            else if state.last == .away {
                let elapsed = now.timeIntervalSince(state.events.last!.time)
                nextDelay = distance > Double(c.radius+1000) && state.last != .lunch ? 720 : (elapsed < 1200 ? 120 : 300)
            } else if now >= a.end.addingTimeInterval(-300) { nextDelay = now.timeIntervalSince(a.end) > 1800 ? 600 : 60 }
            else if state.events.isEmpty { nextDelay = min(1800,max(30,([0,600,1200,1800].first { Double($0) > age }.map(Double.init) ?? (age+1800))-age)) }
            else { nextDelay = 1800 }
            if let t = track.window(a) {
                if state.last != .lunch && now >= t.start && now <= t.end.addingTimeInterval(1200) { nextDelay = min(nextDelay,120) }
                if now < t.start { nextDelay = min(nextDelay,t.start.timeIntervalSince(now)) }
            }
            if now < a.end { nextDelay = min(nextDelay,max(15,a.end.timeIntervalSince(now))) }
        }
        guard let (inside,stamp) = confirmed else { return nil }
        if inside {
            if r.events.isEmpty && (!a.working || stamp >= a.end) { return nil }
            if book.punch(.inside,at:stamp,day:d,auto:true) { leftHome = false; return r.events.isEmpty ? "到岗" : "返岗" }
            return nil
        }
        var change: String?
        if previous == true && book.punch(.away,at:stamp,day:d,auto:true) { change = "离开公司" }
        guard let home = track.home, !track.overlaps, let window = track.window(a), fix >= window.start,
              book[d].raw.last == .away || book[d].raw.last == .lunch else { return change }
        let atHome = Evidence.side(home.distance(lat,lon),accuracy,home.radius)
        if book[d].raw.last == .lunch, let atHome { leftHome = !atHome }
        if book[d].skipLunch != true, atHome == true, fix < window.end, !r.events.contains(where: { $0.kind == .lunch }),
           book.punch(.lunch,at:fix,day:d,auto:true) { leftHome = false; return "到家午休" }
        return change
    }
}
