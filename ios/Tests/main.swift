import Foundation

var n = 0
func expect(_ result: Bool, _ title: String) {
    precondition(result, title)
    n += 1
}
let today = Clock.sample
var roster = Roster()
roster.types[3].finish = 1050
let tomorrow = Clock.day(today, 1)
let night = Clock.day(today, 2)
expect(Clock.key(today) == "2026-12-29", "sample anchor")
expect(Clock.weekday(today) == "周二", "weekday")
expect(Clock.key(Clock.week(today).first!) == "2026-12-28", "week Monday")
expect(Clock.key(Clock.week(today).last!) == "2027-01-03", "week Sunday")
expect(Clock.key(Clock.month(today, 1)) == "2027-01-01", "December rollover")
expect(roster.shift(Clock.day(today, -1)) == .off, "negative offset")
expect(roster.shift(Clock.day(today, -6)).id == Shift.base[3].id, "negative cycle")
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
roster.overrides[Clock.key(tomorrow)] = "休"
expect(roster.next(today).first?.date == Clock.at(night, 1155), "temporary rest")
expect(roster.activeDay(Clock.at(Clock.day(night, 1), 30)) == night, "after midnight")
expect(roster.activeDay(Clock.at(Clock.day(night, 1), 480)) == Clock.day(night, 1), "night boundary")
roster.enabled = false
expect(roster.next(today).isEmpty, "disabled")
let encoded = try JSONEncoder().encode(roster)
let saved = try JSONDecoder().decode(Roster.self, from: encoded)
expect(saved.interval == 5 && saved.shift(tomorrow) == .off, "persistence")
let demo = Journal.sample()
let p = Roster()
expect(demo.hours(today,p,today).total == 318,"daily total")
expect(!demo.hours(tomorrow,p,today).hasData,"no simulated future data")
expect(demo.hours(today,p,today).values[1] == 25,"outside included")
expect(demo.hours(today,p,today).values[2] == 60,"lunch excluded")
var four = Roster();four.cycle = Roster.templates[0].map { String($0) }
expect(four.shift(today).id == "早" && four.shift(Clock.day(today,4)).id == "夜","three shifts")
four.leads["夜"] = 60
let before = Clock.at(Clock.day(today,3),1300)
expect(four.next(before).first?.date == Clock.at(Clock.day(today,3),1380),"previous-day wake")
var plan = Roster();plan.task.work = true;plan.dutyStart = Clock.key(today)
plan.task.start = 420;plan.task.finish = 600
expect(plan.assignment(today).planned == 780,"union of work and duty")
expect(plan.next(Clock.day(today)).first?.date == Clock.at(today,375),"earliest wake")
plan.preserveDuty(tomorrow);plan.dutyOn = false
expect(plan.duty(today) && !plan.duty(Clock.day(today,6)),"past duty preserved")
plan.restWake = true
let off = Clock.day(today,4)
expect(plan.next(off).first?.date == Clock.at(off,510),"rest wake")
let feb = Clock.parse("2027-02-28")!
expect(Clock.period(feb,3,31).0 == feb,"short month settlement")
expect(Clock.key(Clock.period(feb,3,31).1) == "2027-03-31","short month end")
expect(Clock.key(Clock.period(Clock.day(feb,-1),3,31).0) == "2027-01-31","previous period")
expect(Payment.parse("129.05") == 12905 && Payment.parse("0.1") == 10,"decimal cents")
expect(Payment.parse("0.001") == nil && Payment.parse("-1") == nil && Payment.parse("1e9") == nil,"invalid amounts")
var book = Journal()
expect(!book.punch(.away,at:Clock.at(today,400),day:today),"no orphan exit")
expect(book.punch(.inside,at:Clock.at(today,480),day:today),"arrival")
expect(!book.punch(.away,at:Clock.at(today,479),day:today),"reject out of order")
expect(book.punch(.away,at:Clock.at(today,600),day:today),"exit")
expect(book.hours(today,p,today).total == 120,"last exit stops time")
book.punch(.inside,at:Clock.at(today,630),day:today)
expect(book.hours(today,p,today).values[1] == 30,"return converts exit to trip")
book.punch(.lunch,at:Clock.at(today,720),day:today);book.punch(.inside,at:Clock.at(today,780),day:today)
book.punch(.end,at:Clock.at(today,840),day:today)
expect(book.hours(today,p,today).values == [270,30,60,360],"four-part accounting")
book[today].payments = [Payment(title:"1",cents:301),Payment(title:"2",cents:699)]
book[today].correction = Record(excluded:true)
expect(book.hours(today,p,today).total == 0 && book[today].income == 1000,"exclude keeps income")
book[today].correction = nil
expect(book.hours(today,p,today).total == 300,"undo")
let report = Report(start:Clock.day(today),end:tomorrow,plan:p,book:book,now:today)
expect(report.total == 300 && report.income == 1000 && report.away == 30,"aggregate")
expect(report.filtered(2).count == 1 && report.byHour[1][8] == 1,"filters and weekday")
book.punch(.inside,at:Clock.at(night,1200),day:night)
let following = Clock.day(night,1)
expect(book.hours(night,p,Clock.day(night,2)).total == 0,"expired open shift")
book.punch(.end,at:Clock.at(following,480),day:night)
expect(book.hours(night,p,Clock.at(following,481)).total == 720,"midnight single shift")
var votes = Evidence()
func vote(_ t: Double,_ d: Double) -> Date? {
    let f = today.addingTimeInterval(t)
    return votes.accept(distance:d,accuracy:10,radius:100,fix:f,now:f,previous:true,smart:true)?.1
}
expect(vote(0,200) == nil && vote(10,200) == nil,"two separate fixes")
expect(vote(15,200) == today,"first verified timestamp")
expect(vote(16,101) == nil && vote(16,80) == nil,"uncertain and duplicate")
expect(vote(20,200) == nil && vote(150,200) == nil,"expired candidate")
expect(vote(160,20) != nil && votes.candidate == nil,"reverse cancels")
var auto = Roster();auto.track.company = Place(lat:30,lon:120,radius:120);auto.track.home = Place(lat:30.01,lon:120,radius:100)
auto.track.automatic = true;auto.track.lunch = true
var engine = TrackingEngine(), actual = Journal()
func fix(_ minute:Int,_ lat:Double) -> String? {
    let time = Clock.at(today,minute)
    return engine.observe(plan:auto,book:&actual,lat:lat,lon:120,accuracy:8,fix:time,now:time)
}
expect(fix(480,30) == "到岗","company fence")
expect(fix(710,30.0099) == nil && fix(711,30.01) == "到家午休","confirmed lunch")
expect(actual.lunchWake(Clock.at(today,720),auto)?.date == Clock.at(today,790),"return reminder")
expect(fix(790,30) == nil && fix(791,30) == "返岗","return verification")
expect(actual.lunchWake(Clock.at(today,791),auto) == nil,"clear reminder")
expect(actual.hours(today,auto,today).values[2] == 79,"pause on confirmed home time")
let state = try JSONDecoder().decode(Journal.self,from:JSONEncoder().encode(book))
expect(state[today].income == 1000 && state[night].record.events.count == 2,"journal persistence")
var quiet = Roster(); quiet.enabled = false; quiet.restWake = false
expect(quiet.next(today).isEmpty,"all alarms disabled")
expect(quiet.questions == 1,"standard confirmation")
quiet.intensity = 2; expect(quiet.questions == 3,"strong confirmation")
quiet.intensity = 0; expect(quiet.questions == 0,"gentle confirmation")
let early = Clock.at(today,120)
var blank = Journal(), earlyEngine = TrackingEngine()
expect(earlyEngine.observe(plan:auto,book:&blank,lat:30,lon:120,accuracy:8,fix:early,now:early) == nil,"do not punch six hours early")
expect(earlyEngine.observe(plan:auto,book:&blank,lat:30,lon:120,accuracy:8,fix:early,now:today) == nil,"reject cached location")
let priorKey = Clock.key(Clock.day(today,-1))
let legacy = Data("{\"overrides\":{\"\(priorKey)\":0},\"lead\":20,\"enabled\":true,\"dutyStart\":\"2026-12-31\",\"interval\":8}".utf8)
let upgraded = Roster.migrated(legacy)
expect(upgraded.lead == 20 && upgraded.interval == 8 && upgraded.overrides[priorKey] == "白","upgrade preview preferences")
var adjusted = actual
adjusted[today].skipLunch = true
expect(adjusted.hours(today,auto,today).values[2] == 0 && adjusted.hours(today,auto,today).values[1] == 80,"cancel lunch restores original trip")
adjusted[today].skipLunch = false
expect(adjusted.hours(today,auto,today).values[2] == 79,"undo lunch cancellation")
var custom = Roster(); custom.cycle = ["早","休"]; custom.anchor = Clock.key(tomorrow)
expect(custom.shift(today).id == "休" && custom.shift(tomorrow).id == "早","custom anchor applies retroactively")
var detailed = Journal();detailed.punch(.inside,at:Clock.at(today,480),day:today)
detailed.punch(.away,at:Clock.at(today,540),day:today);detailed.punch(.end,at:Clock.at(today,650),day:today)
expect(detailed.hours(today,p,today).total == 170 && detailed.hours(today,p,today).values[1] == 110,"finish offsite")
var overlap = auto.track;overlap.home = overlap.company;expect(overlap.overlaps,"overlap blocks home")
let earliest = p.next(today,count:12)
expect(earliest.count == 12 && Set(earliest.map(\.date)).count == 12,"unique rolling alarm window")
expect(Roster().next(today,count:12,lunch:Wake(date:today.addingTimeInterval(300),title:"返岗",lead:10)).first?.title == "返岗","lunch takes earliest slot")
expect(Clock.key(Clock.period(Clock.parse("2028-02-29")!,3,31).0) == "2028-02-29","leap month boundary")
print("PASS: \(n) roster and attendance checks")
