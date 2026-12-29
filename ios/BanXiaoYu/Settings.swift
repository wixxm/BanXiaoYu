import SwiftUI
import CoreLocation
import UIKit
import UniformTypeIdentifiers

struct PlaceEditor: View {
    @ObservedObject var store: IslandStore
    let home: Bool
    @State private var draft: Place?
    @State private var radius: Int
    @State private var removing = false
    @Environment(\.dismiss) var dismiss
    init(store:IslandStore,home:Bool) {
        self.store = store; self.home = home
        let value = home ? store.plan.track.home : store.plan.track.company
        _draft = State(initialValue:value); _radius = State(initialValue:value?.radius ?? (home ? 100 : 150))
    }
    var body: some View {
        Form {
            Section(home ? "仅用于午休与返岗" : "到达工作地点时设置") {
                if let p = draft {
                    DisclosureGroup("所选位置 · 查看坐标") {
                        Text(String(format:"%.5f, %.5f",p.lat,p.lon)).monospacedDigit().privacySensitive()
                    }
                }
                Button("获取当前位置") { store.locate(manual:true) }
                if let loc = store.fix {
                    Text("\(Clock.time(loc.timestamp)) · 精度约 \(Int(loc.horizontalAccuracy)) 米")
                    if let p = draft { Text("距所选地点约 \(Int(p.distance(loc.coordinate.latitude,loc.coordinate.longitude))) 米") }
                    Button("使用这次定位") {
                        guard abs(loc.timestamp.timeIntervalSinceNow) <= 45,loc.horizontalAccuracy > 0,loc.horizontalAccuracy <= min(100,Double(radius)*0.7) else { store.message = "定位已过期或误差较大，请到开阔处重新获取。"; return }
                        draft = Place(lat:loc.coordinate.latitude,lon:loc.coordinate.longitude,radius:radius)
                    }
                }
                Stepper("识别范围 \(radius) 米",value:$radius,in:50...(home ? 500 : 1000),step:10)
                Button("保存地点") {
                    var t = store.plan.track; draft?.radius = radius
                    if home { t.home = draft } else { t.company = draft }
                    if t.overlaps { store.message = "公司和家庭范围重叠，请缩小半径或重新定位。"; return }
                    store.plan.track = t; dismiss()
                }.disabled(draft == nil)
                Button("移除地点",role:.destructive) { removing = true }
            }
            if !home {
                Section("自动考勤") {
                    Toggle("自动记录到岗和离开",isOn:Binding(get:{store.plan.track.automatic},set:{ on in
                        if on && !store.canLocate { store.locate(manual:true); return }
                        store.plan.track.automatic = on
                        if on { store.authorizeBackground(); Task { await store.authorizeNotifications() } }
                    })).disabled(store.plan.track.company == nil || IslandStore.demo)
                    Toggle("智能模式",isOn:$store.plan.track.smart)
                    Text(store.locationStatus)
                    if let at = store.checkAt { LabeledContent("下次计划复查",value:Clock.time(at)) }
                    DisclosureGroup("今日定位计划") {
                        let a = store.plan.assignment(store.day)
                        Text(a.working ? "当班 " + Clock.time(a.start)+" – "+Clock.stamp(a.end,relativeTo:a.day) : "无工作班")
                        Text("开班后的前 5 分钟内未到岗时，每 30 秒尝试复查。班中通常每 30 分钟复查，运动或靠近边界时增加检查。外出前 20 分钟约每 2 分钟，之后每 5 分钟，远离 1 公里后每 12 分钟。系统可能推迟执行。")
                    }
                    Text("先保存公司地点，再开启自动考勤。智能模式利用运动和围栏触发检查。班中进出须有相隔至少 15 秒、最多 2 分钟的两次有效定位，以首次时间记账。")
                    Text("后台需要始终允许与精确位置。系统可能延迟或暂停更新，强制退出后请重新打开。可在每日统计修正误记。")
                    Button("请求后台权限") { store.authorizeBackground() }
                }
            }
        }.navigationTitle(home ? "家庭地点" : "公司与自动考勤")
        .alert("确认移除地点？",isPresented:$removing) {
            Button("取消",role:.cancel) {}; Button("移除",role:.destructive) {
                var t = store.plan.track; t.lunch = false
                if home { t.home = nil } else { t.company = nil; t.automatic = false }
                store.plan.track = t; dismiss()
            }
        } message: { Text("历史考勤不变，自动午休将关闭。") }
    }
}
struct LunchEditor: View {
    @ObservedObject var store: IslandStore
    @State private var draft: Tracking
    @Environment(\.dismiss) var dismiss
    init(store:IslandStore) { self.store = store; _draft = State(initialValue:store.plan.track) }
    var body: some View {
        Form {
            NavigationLink("家庭地点") { PlaceEditor(store:store,home:true) }
            Toggle("午休到家暂停，返岗恢复",isOn:$draft.lunch)
            minutePicker("午休窗口开始",$draft.begins); minutePicker("预计返岗",$draft.returns)
            Toggle("提前提醒返岗",isOn:$draft.remind)
            if draft.remind { Stepper("提前 \(draft.lead) 分钟",value:$draft.lead,in:1...120) }
            Text("自动识别需要公司、家庭地点和自动考勤。到家确认后才登记返岗闹钟，需要另行开启系统闹钟。返岗自动移除未响提醒。")
            Button("保存午休规则") {
                let duration = (draft.returns-draft.begins+1440)%1440
                if draft.lunch && (!(1...360).contains(duration) || (draft.remind && duration <= draft.lead)) { store.message = "午休须在 6 小时以内并长于提前时间。"; return }
                var current = store.plan.track
                if draft.lunch && (current.home == nil || current.company == nil || current.overlaps || !current.automatic) { store.message = "请先设置两处互不重叠的地点并开启自动考勤。";return }
                current.lunch = draft.lunch; current.begins = draft.begins; current.returns = draft.returns; current.lead = draft.lead; current.remind = draft.remind
                store.plan.track = current; dismiss()
            }
        }.navigationTitle("午休与返岗")
    }
}
struct LogFile: FileDocument {
    static var readableContentTypes: [UTType] { [.plainText] }
    var text: String
    init(_ text:String) { self.text = text }
    init(configuration:ReadConfiguration) throws { text = String(decoding:configuration.file.regularFileContents ?? Data(),as:UTF8.self) }
    func fileWrapper(configuration:WriteConfiguration) throws -> FileWrapper { FileWrapper(regularFileWithContents:Data(text.utf8)) }
}
struct LogView: View {
    @ObservedObject var store: IslandStore
    @State var filter = "全部"
    @State var export = false
    @State var clear = false
    var body: some View {
        Form {
            Section("仅保留最近 7 天") {
                Toggle("诊断日志",isOn:$store.debug.on)
                if store.debug.on {
                    ForEach(Diagnostics.categories,id:\.self) { key in
                        Toggle(key,isOn:Binding(get:{store.debug.kinds.contains(key)},set:{ on in
                            if on { store.debug.kinds.insert(key) } else { store.debug.kinds.remove(key) }
                        }))
                    }
                }
                Text("导出含全部类别与作息，可能包含定位精度，不含经纬度、收入与备注。")
                Button("导出全部日志") { export = true }; Button("清空日志",role:.destructive) { clear = true }
            }
            Section("最近 100 条") {
                Picker("筛选",selection:$filter) { ForEach(["全部"]+Diagnostics.categories,id:\.self) { c in Text(c).tag(c) } }
                ForEach(Array(store.logs.reversed().filter { filter == "全部" || $0.category == filter }.prefix(100))) { line in Text(line.line).font(.footnote) }
            }
        }.navigationTitle("诊断日志").onAppear { store.prune() }
        .alert("清空本机日志？",isPresented:$clear) { Button("取消",role:.cancel) {}; Button("清空",role:.destructive) { store.logs = []; store.prune() } }
        .fileExporter(isPresented:$export,document:LogFile(store.logs.map(\.line).joined(separator:"\n")),contentType:.plainText,defaultFilename:"班小屿诊断.txt") { result in if case .failure(let err) = result { store.message = err.localizedDescription } }
    }
}
extension Island {
    func option(_ name:String,_ value:String,_ target:Panel) -> some View {
        Button { panel = target } label: { HStack { Text(name).foregroundStyle(.primary);Spacer(); Text(value).font(.subheadline); Image(systemName:"chevron.right").font(.caption) } }
    }
    @ViewBuilder var profileContent: some View {
        header("我的")
        Frost {
            HStack(spacing:16) {
                Image("Dawn").resizable().scaledToFill().frame(width:70,height:70).clipShape(.rect(cornerRadius:20))
                VStack(alignment:.leading) { Text("班小屿").font(.title.bold()); Text("iOS · 0.2.0").foregroundStyle(.secondary) }; Spacer()
            }
        }
        Frost {
            VStack(spacing:15) {
                Toggle("深色外观",isOn:$night);Divider()
                option("公司与自动考勤",plan.track.automatic ? "已开启" : "未开启",.location);Divider()
                option("家庭地点",plan.track.home.map { "\($0.radius) 米" } ?? "未设置",.home);Divider()
                option("结算周期","每月 \(plan.settlement) 日",.settlement)
            }
        }
        Frost {
            VStack(spacing:15) {
                option("权限与运行状态","",.status); Divider();option("诊断日志",store.debug.on ? "开启" : "关闭",.logs);Divider();option("关于班小屿","检查更新",.about)
            }
        }
        let recent = store.book.days.keys.sorted(by:>).compactMap { Clock.parse($0) }.filter { !store.book[$0].raw.events.isEmpty }.prefix(8)
        if !recent.isEmpty {
            Frost {
                VStack(alignment:.leading,spacing:12) {
                    Text("最近考勤").font(.headline)
                    ForEach(Array(recent),id:\.self) { d in
                        let h = store.book.hours(d,plan,now)
                        Button { report(d) } label: { LabeledContent(Clock.label(d)+" · "+h.status,value:Clock.hm(h.total)+" ›") }
                    }
                }
            }
        }
        if IslandStore.demo { Text("模拟器示例模式 · 不写入真实考勤").font(.caption) }
    }
    var statusContent: some View {
        Form {
            LabeledContent("系统闹钟",value:store.alarmAllowed ? "已允许" : "未允许")
            LabeledContent("通知",value:store.noticeAllowed ? "已允许" : "未允许")
            LabeledContent("定位",value:store.permission == .authorizedAlways ? "始终" : store.canLocate ? "使用时" : "未授权")
            LabeledContent("精确位置",value:store.precise && store.canLocate ? "已开启" : "未开启")
            if let loc = store.fix { LabeledContent("最近定位",value:Clock.time(loc.timestamp)+" · ±\(Int(loc.horizontalAccuracy)) 米") }
            Text(store.locationStatus);Text(store.alarmStatus)
            Button("允许通知") { Task { await store.authorizeNotifications() } }
            Button("打开系统设置") { if let url = URL(string:UIApplication.openSettingsURLString) { UIApplication.shared.open(url) } }
            Text("真实响铃请在闹钟页测试。定位受精度、锁屏、省电及应用退出影响，请核对当天明细。")
        }.navigationTitle("权限与运行状态")
    }
    var aboutContent: some View {
        Form {
            Section("班小屿 · iOS 0.2.0") {
                Text(store.updateText);Button("检查更新") { Task { await store.checkUpdate() } }
                if let link = store.updateURL { Link("查看 iOS 发布说明",destination:link) }
                Link("GitHub 项目",destination:URL(string:"https://github.com/wixxm/BanXiaoYu")!)
            }
            Section("更新记录") {
                DisclosureGroup("0.2.0 · 本地记录与排班叫醒") { Text("自定义班次、值班时段、系统叫醒、午休返岗、自动考勤、修正、收入与统计。") }
                DisclosureGroup("0.1.0 · 海岸预览") { Text("小鲸鱼昼夜海景、示例排班和单次系统闹钟。") }
            }
            Section("数据与隐私") { Text("排班、地点、收入和考勤保存在本机。启用自动考勤后会在后台判断进出，不存储行走轨迹。手动检查更新只读取 GitHub 的公开版本信息。") }
        }.navigationTitle("关于班小屿")
    }
}
