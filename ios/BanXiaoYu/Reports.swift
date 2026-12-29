import Foundation

struct Report {
    let start: Date, end: Date, rows: [Hours]
    var total = 0, income = 0, planned = 0, extra = 0, away = 0, rest = 0
    var days = 0, nights = 0, longDays = 0, longest = 0, streak = 0, nightStreak = 0, overlaps = 0
    var gap: Int?
    var byHour = Array(repeating:Array(repeating:0,count:24),count:7)
    var weeks: [(String,Int)] = []
    init(start: Date,end: Date,plan: Roster,book: Journal,now: Date) {
        self.start = start; self.end = end
        rows = Clock.days(start,end).map { book.hours($0,plan,now) }
        var run = 0, nightRun = 0, previous: Date?
        var week = 0, from = start
        for h in rows {
            planned += h.assignment.planned; total += h.total; extra += h.over; away += h.values[1]; rest += h.values[2]; income += h.entry.income
            week += h.total
            if Clock.cal.component(.weekday,from:h.day) == 1 || Clock.day(h.day,1) == end {
                weeks.append((Clock.label(from)+" – "+Clock.label(h.day),week)); week = 0; from = Clock.day(h.day,1)
            }
            guard h.total > 0 else { run = 0; nightRun = 0; continue }
            days += 1; run += 1; streak = max(streak,run); longest = max(longest,h.total)
            if h.assignment.shifts.contains(where:{ $0.night }) { nights += 1; nightRun += 1; nightStreak = max(nightStreak,nightRun) } else { nightRun = 0 }
            if h.total >= 600 { longDays += 1 }
            if let last = previous, let first = h.entry.record.events.first?.time {
                let seconds = first.timeIntervalSince(last)
                if seconds < 0 { overlaps += 1 } else { gap = min(gap ?? Int.max,Int(seconds/60)) }
            }
            previous = h.closed ? h.entry.record.events.last?.time : nil
        }
        // Natural clock hours may belong to the previous shift date. Include only the overlapping portion.
        for offset in -1..<Clock.distance(start,end) {
            let a = plan.assignment(Clock.day(start,offset))
            for shift in a.shifts {
                var t = max(start,Clock.at(a.day,shift.start))
                let limit = min(end,Clock.at(a.day,shift.end))
                while t < limit {
                    let day = (Clock.cal.component(.weekday,from:t)+5)%7
                    let hour = Clock.cal.component(.hour,from:t)
                    byHour[day][hour] += 1
                    t = Clock.cal.dateInterval(of:.hour,for:t)?.end ?? t.addingTimeInterval(3600)
                }
            }
        }
    }
    func filtered(_ i: Int) -> [Hours] {
        rows.reversed().filter { h in
            switch i {
            case 1: return h.assignment.duty != nil
            case 2: return h.values[1] > 0
            case 3: return h.over > 0
            case 4: return h.review != nil
            default: return h.hasData || h.entry.correction != nil || h.entry.income > 0
            }
        }
    }
}
