import SwiftUI
import AlarmKit
import UniformTypeIdentifiers

extension Island {
    func dayLabel(_ date:Date) -> String {
        switch Clock.distance(now,date) { case 0:return "今天"; case 1:return "明天"; default:return Clock.label(date) }
    }
    var alarmRow: some View {
        let wake = store.wakes.first, undo = (plan.skipped ?? .distantPast) > now
        return Frost {
            HStack(spacing:10) {
                Image(systemName:"alarm.fill").font(.title2).foregroundStyle(.white).frame(width:46,height:46)
                    .background(LinearGradient(colors:[.orange,.red.opacity(0.7)],startPoint:.topLeading,endPoint:.bottomTrailing),in:.rect(cornerRadius:16))
                Button { tab = 2 } label: {
                    VStack(alignment:.leading,spacing:3) {
                        if let w = wake {
                            HStack(alignment:.firstTextBaseline) {
                                Text(Clock.time(w.date)).font(.system(.title,design:.rounded,weight:.semibold)); Text(dayLabel(w.date)).font(.subheadline.bold())
                            }.lineLimit(1).minimumScaleFactor(0.65)
                            let scheduled = store.pending.contains { store.alarmTime($0) == w.date }
                            Text(w.title+(scheduled ? " · 已登记" : " · 仅预估")+(w.lead > 0 ? " · 提前 \(w.lead) 分钟" : "")).font(.caption).foregroundStyle(.secondary)
                        } else { Text("暂无叫醒计划").bold() }
                    }
                }.buttonStyle(.plain)
                Spacer(minLength:0)
                if wake != nil || undo {
                    Button(undo ? "撤销跳过" : "跳过一次") {
                        if undo { store.plan.skipped = nil } else { skip = wake }
                    }.font(.footnote.bold()).buttonStyle(.glass)
                }
            }
        }
    }
    @ViewBuilder var alarmContent: some View {
        header("闹钟"); alarmRow
        Frost {
            VStack(alignment:.leading,spacing:12) {
                Toggle("自动登记系统闹钟",isOn:Binding(get:{plan.sync},set:{ if $0 { alarmConfirm = true } else { store.plan.sync = false } })).disabled(IslandStore.demo)
                Text(IslandStore.demo ? "示例模式不会创建系统闹钟" : store.syncing ? "正在同步…" : store.alarmStatus).font(.footnote).foregroundStyle(.secondary)
                if plan.sync { Button("重新核对与补排") { store.requestSync() } }
                if !store.pending.isEmpty {
                    DisclosureGroup("系统已登记 · \(store.pending.count) 次") {
                        ForEach(store.pending,id:\.id) { a in
                            let time = store.alarmTime(a)
                            HStack {
                                Text(Clock.label(time)+"  "+Clock.time(time)).monospacedDigit(); Spacer()
                                if WakeService.saved[a.id] == nil { Button("取消单次",role:.destructive) { store.cancel(a) } }
                                else { Text("跟随排班").font(.caption) }
                            }.padding(.vertical,4)
                        }
                    }
                }
                Text("预先登记最近 12 次。打开应用、调整排班或识别午休时更新。长期不打开可能用完已排日期。关闭后只移除受管的未来闹钟。").font(.caption).foregroundStyle(.secondary)
            }
        }.alert("按班表登记闹钟？",isPresented:$alarmConfirm) {
            Button("取消",role:.cancel) {}; Button("允许并登记") { Task { await store.enableAlarms() } }
        } message: { Text("请先核对下方计划。开启后调班和跳过会同步修改系统闹钟。") }
        Frost {
            VStack(spacing:13) {
                Toggle("上班前叫醒",isOn:$store.plan.enabled)
                Button { panel = .alerts } label: { LabeledContent("分班次提前时间",value:"默认 \(plan.lead) 分钟 ›") }
                Divider(); Toggle("休息日叫醒",isOn:$store.plan.restWake)
                if plan.restWake { minutePicker("叫醒时间",$store.plan.restTime) }
                Divider(); Button { panel = .lunch } label: { LabeledContent("午休与返岗",value:plan.track.lunch ? "已开启 ›" : "设置 ›") }
            }
        }
        Frost {
            VStack(spacing:12) {
                Button { panel = .tones } label: { LabeledContent("闹钟铃声",value:(Tone.names[plan.tone] ?? "系统")+" ›") }
                Picker("渐强",selection:$store.plan.intensity) { Text("温和").tag(0); Text("标准").tag(1); Text("强力").tag(2) }.pickerStyle(.segmented)
                Text(["直接关闭","关闭后进入 1 道清醒确认题","关闭后连续答对 3 题"][plan.intensity]).font(.footnote)
                if plan.questions > 0 { Button("试答清醒题") { store.questions = plan.questions } }
                Toggle("允许小睡 5 分钟",isOn:$store.plan.snooze)
                Button("15 秒后测试响铃") { testConfirm = true }.buttonStyle(.bordered).disabled(IslandStore.demo)
                Text("渐强作用于提示音文件。最终音量、振动和锁屏由 iOS 控制。清醒题不会阻止系统关闭闹钟。").font(.caption).foregroundStyle(.secondary)
            }
        }.alert("创建一次真实测试闹钟？",isPresented:$testConfirm) { Button("取消",role:.cancel) {}; Button("开始测试") { Task { await store.testAlarm() } } }
        Frost {
            VStack(alignment:.leading,spacing:10) {
                Text("接下来的叫醒计划").font(.headline)
                ForEach(store.wakes.prefix(6)) { w in
                    Divider(); HStack { Text(Clock.label(w.date));Text(w.title).font(.caption).foregroundStyle(.secondary);Spacer();Text(Clock.time(w.date)).font(.title3.bold()).monospacedDigit() }
                }
            }
        }
    }
    var leadContent: some View {
        Form {
            Section("默认提前 1 至 240 分钟") {
                Stepper("提前 \(plan.lead) 分钟",value:$store.plan.lead,in:1...240)
                HStack { ForEach([15,30,45,60,90],id:\.self) { m in Button(String(m)) { store.plan.lead = m }.buttonStyle(.bordered) } }
                TextField("手动输入分钟",value:Binding(get:{plan.lead},set:{ store.plan.lead = max(1,min(240,$0)) }),format:.number).keyboardType(.numberPad)
            }
            ForEach(plan.types.filter { $0.work }+[plan.task]) { s in
                Section(s.name) {
                    Toggle("单独设置",isOn:Binding(get:{plan.leads[s.id] != nil},set:{store.plan.leads[s.id] = $0 ? plan.lead : nil}))
                    if let m = plan.leads[s.id] {
                        Stepper("提前 \(m) 分钟",value:Binding(get:{ plan.leads[s.id] ?? plan.lead },set:{store.plan.leads[s.id] = $0}),in:1...240)
                    }
                }
            }
        }.navigationTitle("提前叫醒")
    }
    var toneContent: some View {
        Form {
            Section("点名称选用，播放键试听") {
                ForEach(Tone.available,id:\.self) { id in
                    HStack {
                        Button { store.preview(id) } label: { Image(systemName:"play.circle.fill").font(.title2) }.accessibilityLabel("试听")
                        Button { store.plan.tone = id } label: {
                            HStack { Text(id == "custom" ? store.soundName : Tone.names[id] ?? id); Spacer(); if plan.tone == id { Image(systemName:"checkmark") } }
                        }
                    }.buttonStyle(.borderless)
                }
                Button("停止试听") { store.preview(nil) }
            }
            Section("我的音乐") {
                Button("从文件导入") { importing = true }
                Text("选择不超过 32 MB 的本地音频，保留前 29 秒的离线副本。替换或移除不会修改原文件。")
                if Tone.available.contains("custom") { Button("移除导入音乐",role:.destructive) { removeTone = true } }
            }
        }.navigationTitle("铃声").onDisappear { store.preview(nil) }
        .alert("移除本地副本？",isPresented:$removeTone) { Button("取消",role:.cancel) {}; Button("移除",role:.destructive) { store.preview(nil); Tone.removeCustom(); store.soundName = "我的音乐"; UserDefaults.standard.removeObject(forKey:"importedName"); if plan.tone == "custom" { store.plan.tone = "dawn" } } }
        .fileImporter(isPresented:$importing,allowedContentTypes:[.audio]) { result in
            do {
                let url = try result.get(); try Tone.importSound(url)
                store.soundName = url.lastPathComponent; UserDefaults.standard.set(store.soundName,forKey:"importedName")
                store.plan.tone = "custom"; if plan.sync { store.requestSync() }
            } catch { store.message = error.localizedDescription }
        }
    }
}


struct WakeQuiz: View {
    let needed: Int
    let done: () -> Void
    @State private var correct = 0
    @State private var first = Int.random(in:11...19)
    @State private var second = Int.random(in:3...9)
    @State private var answer = ""
    @State private var feedback = ""
    var body: some View {
        VStack(spacing:22) {
            Image(systemName:"sunrise.fill").font(.largeTitle).foregroundStyle(.orange)
            Text("清醒确认 · 第 \(correct+1) / \(needed) 题").font(.headline)
            Text("\(first) + \(second) = ?").font(.largeTitle.bold())
            TextField("答案",text:$answer).keyboardType(.numberPad).multilineTextAlignment(.center).font(.title)
            Button("确认答案") {
                if Int(answer) == first + second {
                    if correct + 1 >= needed { done(); return }
                    correct += 1; feedback = "回答正确，继续下一题"
                } else { correct = 0; feedback = "再试一次" }
                first = Int.random(in:11...19); second = Int.random(in:3...9); answer = ""
            }.buttonStyle(.borderedProminent).disabled(answer.isEmpty)
            Text(feedback); Button("退出练习",action:done).font(.footnote)
        }.padding(24)
    }
}
