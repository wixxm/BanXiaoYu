import SwiftUI
import AlarmKit
import AppIntents
import ActivityKit
import UserNotifications
import AVFoundation

struct Tone {
    static let names = ["dawn":"晨光","grove":"林间跳跃","coast":"海岸漫步","stars":"星河","drive":"出发","classic":"经典提示音","custom":"我的音乐"]
    static var folder: URL { FileManager.default.urls(for:.libraryDirectory,in:.userDomainMask)[0].appendingPathComponent("Sounds",isDirectory:true) }
    static var custom: URL { folder.appendingPathComponent("personal.caf") }
    static var available: [String] { ["dawn","grove","coast","stars","drive","classic"] + (FileManager.default.fileExists(atPath:custom.path) ? ["custom"] : []) }
    static func source(_ name: String) -> URL? { name == "custom" ? custom : Bundle.main.url(forResource:name,withExtension:"caf") }
    static func prepareFolder() throws {
        try FileManager.default.createDirectory(at:folder,withIntermediateDirectories:true)
        var url = folder, values = URLResourceValues(); values.isExcludedFromBackup = true; try url.setResourceValues(values)
    }
    static func importSound(_ url: URL) throws {
        let access = url.startAccessingSecurityScopedResource()
        defer { if access { url.stopAccessingSecurityScopedResource() } }
        guard let size = try url.resourceValues(forKeys:[.fileSizeKey]).fileSize,size <= 32*1024*1024 else { throw AlarmIssue.tooLarge }
        try prepareFolder()
        let temp = folder.appendingPathComponent(UUID().uuidString+".caf")
        defer { try? FileManager.default.removeItem(at:temp) }
        try render(url,temp,fade:0)
        try Data(contentsOf:temp).write(to:custom,options:.atomic)
        for i in 0...2 { try? FileManager.default.removeItem(at:folder.appendingPathComponent("custom-\(i).caf")) }
    }
    static func removeCustom() {
        for name in ["personal","custom-0","custom-1","custom-2"] {
            try? FileManager.default.removeItem(at:folder.appendingPathComponent(name+".caf"))
        }
    }
    // iOS owns the volume. Apply the envelope to a bounded, mono PCM copy in Library/Sounds.
    static func render(_ url: URL,_ output: URL,fade: Int) throws {
        let input = try AVAudioFile(forReading:url), format = input.processingFormat
        let rate = format.sampleRate
        guard (8000...192000).contains(rate),input.length > 0,
              let buffer = AVAudioPCMBuffer(pcmFormat:format,frameCapacity:AVAudioFrameCount(min(input.length,Int64(rate * 29)))) else { throw AlarmIssue.invalid }
        try input.read(into:buffer)
        guard let channels = buffer.floatChannelData,buffer.frameLength > 0 else { throw AlarmIssue.invalid }
        let sampleRate = 22050.0
        let length = fade == 0 ? min(29,Double(buffer.frameLength)/rate) : 29
        let frames = Int(length * sampleRate)
        guard frames > 0, let mono = AVAudioFormat(standardFormatWithSampleRate:sampleRate,channels:1),
              let result = AVAudioPCMBuffer(pcmFormat:mono,frameCapacity:AVAudioFrameCount(frames)),let out = result.floatChannelData else { throw AlarmIssue.invalid }
        result.frameLength = AVAudioFrameCount(frames)
        for i in 0..<frames {
            let sec = Double(i)/sampleRate
            let index = Int(sec*rate) % Int(buffer.frameLength)
            let gain = fade == 0 ? 1 : 0.16 + 0.84*min(1,sec/Double(fade))
            out[0][i] = channels[0][index]*Float(gain)
        }
        let settings: [String:Any] = [AVFormatIDKey:kAudioFormatLinearPCM,AVSampleRateKey:sampleRate,AVNumberOfChannelsKey:1,AVLinearPCMBitDepthKey:16,AVLinearPCMIsFloatKey:false,AVLinearPCMIsBigEndianKey:false]
        let file = try AVAudioFile(forWriting:output,settings:settings)
        try file.write(from:result)
    }
    static func sound(_ plan: Roster) throws -> String {
        try prepareFolder()
        let name = "\(plan.tone)-\(plan.intensity).caf", dest = folder.appendingPathComponent(name)
        if !FileManager.default.fileExists(atPath:dest.path) {
            guard let url = source(plan.tone) else { throw AlarmIssue.invalid }
            let temp = folder.appendingPathComponent(UUID().uuidString+".caf")
            defer { try? FileManager.default.removeItem(at:temp) }
            try render(url,temp,fade:[29,20,10][plan.intensity]);try FileManager.default.moveItem(at:temp,to:dest)
        }
        return name
    }
}
enum AlarmIssue: LocalizedError {
    case denied, invalid, tooLarge, past
    var errorDescription: String? {
        switch self {
        case .denied: return "请在系统设置允许班小屿使用闹钟。"
        case .invalid: return "无法解码音频，请换一个系统可播放的本地文件。"
        case .tooLarge: return "请使用 32 MB 以内的文件。"
        case .past: return "时间已过，请重新安排。"
        }
    }
}
struct ConfirmWake: LiveActivityIntent {
    static var title: LocalizedStringResource = "起床确认"
    static var openAppWhenRun: Bool = true
    @Parameter(title:"题数") var count: Int
    init() {}
    init(count: Int) { self.count = count }
    @MainActor func perform() async throws -> some IntentResult {
        IslandStore.shared.questions = count
        return .result()
    }
}
struct FiveMore: LiveActivityIntent {
    static var title: LocalizedStringResource = "小睡 5 分钟"
    static var openAppWhenRun: Bool = false
    @Parameter(title:"闹钟") var identifier: String
    @Parameter(title:"声音") var sound: String
    @Parameter(title:"题数") var count: Int
    init() {}
    init(id: UUID, sound: String,count: Int) { self.identifier = id.uuidString; self.sound = sound; self.count = count }
    @MainActor func perform() async throws -> some IntentResult {
        let next = Wake(date:Date().addingTimeInterval(300),title:"小睡结束",lead:0)
        _ = try await WakeService.install(next,sound:sound,snooze:true,questions:count)
        if let id = UUID(uuidString:identifier) { try? AlarmManager.shared.stop(id:id) }
        return .result()
    }
}
private struct ShiftMetadata: AlarmMetadata { let name: String }
struct Registered: Codable, Equatable {
    let wake: Wake, sound: String, snooze: Bool
    var questions: Int?
}
@MainActor enum WakeService {
    static let manager = AlarmManager.shared
    static var saved: [UUID:Registered] {
        get { UserDefaults.standard.data(forKey:"registered").flatMap { try? JSONDecoder().decode([UUID:Registered].self,from:$0) } ?? [:] }
        set { UserDefaults.standard.set(try? JSONEncoder().encode(newValue),forKey:"registered") }
    }
    static func authorize() async throws {
        guard try await manager.requestAuthorization() == .authorized else { throw AlarmIssue.denied }
    }
    static func install(_ w: Wake,sound: String,snooze: Bool,questions: Int) async throws -> UUID {
        guard w.date > Date() else { throw AlarmIssue.past }
        let id = UUID()
        let stop = AlarmButton(text:"关闭",textColor:.white,systemImageName:"stop.circle")
        let later = AlarmButton(text:"小睡 5 分钟",textColor:.white,systemImageName:"zzz")
        let alert = AlarmPresentation.Alert(title:"班小屿 · \(w.title)",stopButton:stop,secondaryButton:snooze ? later : nil,secondaryButtonBehavior:snooze ? .custom : nil)
        let attrs = AlarmAttributes<ShiftMetadata>(presentation:AlarmPresentation(alert:alert),metadata:ShiftMetadata(name:w.title),tintColor:.teal)
        let intent: FiveMore? = snooze ? FiveMore(id:id,sound:sound,count:questions) : nil
        let confirm: ConfirmWake? = questions > 0 ? ConfirmWake(count:questions) : nil
        let config = AlarmManager.AlarmConfiguration<ShiftMetadata>.alarm(schedule:.fixed(w.date),attributes:attrs,stopIntent:confirm,secondaryIntent:intent,sound:sound.isEmpty ? .default : .named(sound))
        _ = try await manager.schedule(id:id,configuration:config)
        return id
    }
    static func synchronize(_ desired: [Wake],_ plan: Roster) async throws -> Int {
        guard manager.authorizationState == .authorized else { throw AlarmIssue.denied }
        let sound = (try? Tone.sound(plan)) ?? ""
        let active = try manager.alarms.map(\.id)
        var existing = saved.filter { active.contains($0.key) }
        let target = desired.map { Registered(wake:$0,sound:sound,snooze:plan.snooze,questions:plan.questions) }
        // Limit changes to this client's managed alarms. Manual tests, legacy one-shots and snoozes stay independent.
        saved = existing
        // Keep the old wake while registering replacements. A scheduling error must not erase all wake-ups.
        for item in target where !existing.values.contains(item) {
            if item.wake.date <= Date() { continue }
            let id = try await install(item.wake,sound:sound,snooze:item.snooze,questions:plan.questions)
            existing[id] = item; saved = existing
        }
        for (id,old) in existing where !target.contains(old) {
            if old.wake.date > Date() { try manager.cancel(id:id) }
            existing[id] = nil; saved = existing
        }
        return existing.count
    }
    static func notices(_ plan: Roster) async throws {
        let center = UNUserNotificationCenter.current()
        let existing = await center.pendingNotificationRequests().map(\.identifier).filter { $0.hasPrefix("duty-") }
        try Task.checkCancellation()
        center.removePendingNotificationRequests(withIdentifiers:existing)
        guard plan.dutyOn,plan.dutyNotice,plan.task.work else { return }
        let permission = await center.notificationSettings().authorizationStatus
        guard permission == .authorized || permission == .provisional else { return }
        var n = 0
        for i in -1...3650 {
            let d = Clock.day(Date(),i)
            guard let s = plan.dutyShift(d), s.work else { continue }
            let end = Clock.at(d,s.end)
            if end <= Date() { continue }
            let content = UNMutableNotificationContent(); content.title = s.name; content.body = "值班结束 · " + Clock.time(end)
            let trigger = UNCalendarNotificationTrigger(dateMatching: Clock.cal.dateComponents([.year,.month,.day,.hour,.minute],from:end), repeats:false)
            try Task.checkCancellation()
            try await center.add(UNNotificationRequest(identifier:"duty-"+Clock.key(d),content:content,trigger:trigger))
            n += 1; if n == 8 { break }
        }
    }
}
