import Foundation

var n = 0
func expect(_ result: Bool, _ title: String) {
    precondition(result, title)
    n += 1
}
let today = Clock.sample
var roster = Roster()
let tomorrow = Clock.day(today, 1)
let night = Clock.day(today, 2)
expect(Clock.key(today) == "2026-12-29", "sample anchor")
expect(Clock.weekday(today) == "周二", "weekday")
expect(Clock.key(Clock.week(today).first!) == "2026-12-28", "week Monday")
expect(Clock.key(Clock.week(today).last!) == "2027-01-03", "week Sunday")
expect(Clock.key(Clock.month(today, 1)) == "2027-01-01", "December rollover")
expect(roster.shift(Clock.day(today, -1)) == .off, "negative offset")
expect(roster.shift(Clock.day(today, -6)) == .day, "negative cycle")
expect(roster.countdown(today).0 == "03:12", "countdown")
expect(roster.next(today).first?.date == Clock.at(tomorrow, 435), "day wake")
expect(roster.next(today, count: 5).count == 5, "wake list")
expect(roster.duty(night) && roster.duty(Clock.day(night, -6)), "duty before anchor")
roster.interval = 5
expect(roster.duty(Clock.day(night, 5)), "custom duty")
expect(!roster.duty(Clock.day(night, 6)), "old interval removed")
roster.skipped = roster.next(today).first?.date
expect(roster.next(today).first?.date == Clock.at(night, 1155), "skip to night")
roster.skipped = nil
roster.overrides[Clock.key(tomorrow)] = .off
expect(roster.next(today).first?.date == Clock.at(night, 1155), "temporary rest")
expect(roster.activeDay(Clock.at(Clock.day(night, 1), 30)) == night, "after midnight")
expect(roster.activeDay(Clock.at(Clock.day(night, 1), 480)) == Clock.day(night, 1), "night boundary")
roster.enabled = false
expect(roster.next(today).isEmpty, "disabled")
let encoded = try JSONEncoder().encode(roster)
let saved = try JSONDecoder().decode(Roster.self, from: encoded)
expect(saved.interval == 5 && saved.shift(tomorrow) == .off, "persistence")
expect(SampleHours(today)?.total == 318, "daily total")
expect(SampleHours(tomorrow) == nil, "no simulated future data")
print("PASS: \(n) roster checks")
