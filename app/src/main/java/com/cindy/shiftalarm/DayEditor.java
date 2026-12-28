package com.cindy.shiftalarm;

import android.app.*;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.widget.*;
import java.time.*;
import java.util.*;
import java.util.function.LongConsumer;

/** Date-scoped editing sheets. Cancel discards all draft changes. */
final class DayEditor {
    private final Activity act;
    private final LocalDate date;
    private final Store.State st;
    private final Runnable done;
    private final Store.AttRecord source;
    private final Correction draft;
    private final long originalEnd;
    private Dialog sheet;
    private LinearLayout rows;
    private EditText note;
    private DayEditor(Activity a, LocalDate date, Runnable done) {
        act=a;this.date=date;this.done=done;st=Store.get(a);
        source=st.attendanceOf(date);draft=new Correction(source);originalEnd=source==null?0:source.end();
    }
    static TextView button(Activity a,String text,boolean primary,Runnable action) {
        TextView view=Ui.tv(a,text,14,primary?Ui.SURFACE:Ui.BRAND,1);
        view.setGravity(Gravity.CENTER);
        view.setBackground(Ui.rippleWith(Ui.bg(primary?Ui.BRAND:Ui.BRAND_SOFT,14)));
        view.setMinHeight(Ui.dp(44));view.setOnClickListener(v->action.run());return view;
    }
    static void pair(Activity a,LinearLayout root,String left,Runnable first,String right,Runnable second) {
        LinearLayout line=Ui.horizontal(a);
        line.addView(button(a,left,false,first),Ui.lp(0,-2,1));
        LinearLayout.LayoutParams lp=Ui.lp(0,-2,1);lp.leftMargin=Ui.dp(10);
        line.addView(button(a,right,true,second),lp);
        root.addView(line,Ui.lp(-1,-2));
    }
    private EditText input(String hint,String content,boolean money) {
        EditText field=new EditText(act);
        field.setSingleLine(true);field.setHint(hint);field.setTextSize(15);
        field.setTextColor(Ui.INK);field.setHintTextColor(Ui.MUTED);
        field.setInputType(money?InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL:InputType.TYPE_CLASS_TEXT);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(money?12:100)});
        field.setBackground(Ui.bg(Ui.SOFT,13));
        field.setPadding(Ui.dp(13),Ui.dp(11),Ui.dp(13),Ui.dp(11));field.setText(content);
        field.setSelection(content.length());return field;
    }
    static void income(Activity a,LocalDate date,Runnable done) {new DayEditor(a,date,done).payments(-1);}
    private void payments(int edit) {
        List<Journal.Entry> items=new ArrayList<>(st.journal.income.getOrDefault(date,Collections.emptyList()));
        Journal.Entry old=edit>=0?items.get(edit):null;
        LinearLayout root=Dialogs.sheetRoot(act,Fmt.full(date)+" · 收入","按当天实际金额记录，可分多笔录入。点击已有项目可修改。 ");
        if(!items.isEmpty()) {
            root.addView(Ui.tv(act,"当日合计   "+WorkReport.money(st.journal.amount(date)),19,Ui.BRAND,2));
            for(int i=0;i<items.size();i++) {
                int index=i;Journal.Entry item=items.get(i);
                LinearLayout line=Ui.horizontal(act);line.setGravity(Gravity.CENTER_VERTICAL);
                line.setBackground(Ui.rippleWith(Ui.bg(i==edit?Ui.BRAND_SOFT:0,12)));
                line.setPadding(Ui.dp(6),Ui.dp(12),Ui.dp(6),Ui.dp(12));
                line.addView(Ui.tv(act,item.name,14,Ui.INK,1),Ui.lp(0,-2,1));
                line.addView(Ui.tv(act,WorkReport.money(item.cents)+"   ›",14,Ui.INK,1));
                line.setOnClickListener(v->{sheet.dismiss();payments(index);});root.addView(line,Ui.lp(-1,-2));
            }
            root.addView(Ui.hairline(act));root.addView(Ui.spacer(act,10));
        }
        root.addView(Ui.tv(act,edit<0?"新增一笔":"修改这笔收入",13,Ui.MUTED,1));
        EditText name=input("收入名称，如计件、补贴（选填）",old==null?"":old.name,false);
        EditText amount=input("金额（元）",old==null?"":java.math.BigDecimal.valueOf(old.cents,2).toPlainString(),true);
        amount.setContentDescription("收入金额");name.setContentDescription("收入名称");
        root.addView(Ui.spacer(act,8));root.addView(amount,Ui.lp(-1,-2));
        root.addView(Ui.spacer(act,8));root.addView(name,Ui.lp(-1,-2));root.addView(Ui.spacer(act,14));
        Runnable save=()->{
            if(items.isEmpty())st.journal.income.remove(date);else st.journal.income.put(date,items);
            st.save();sheet.dismiss();done.run();
        };
        pair(act,root,old==null?"取消":"返回",()->{sheet.dismiss();if(old!=null)payments(-1);},"保存收入",()->{
            try {
                long cents=WorkReport.parseMoney(amount.getText().toString());
                String label=name.getText().toString().trim();
                Journal.Entry entry=new Journal.Entry(label.isEmpty()?"当日收入":label,cents);
                if(old==null)items.add(entry);else items.set(edit,entry);
                save.run();
            } catch(IllegalArgumentException e) {message(e.getMessage());}
        });
        if(old!=null) {
            TextView remove=button(act,"删除这笔收入",false,()->confirm("删除这笔收入？",()->{items.remove(edit);save.run();}));
            remove.setTextColor(0xFFAF422D);remove.setBackground(Ui.rippleClear());root.addView(remove,Ui.lp(-1,-2));
        }
        sheet=Dialogs.showSheet(act,root);
    }
    private void message(String text) {Toast.makeText(act,text,Toast.LENGTH_LONG).show();}
    private void confirm(String text,Runnable ok) {
        new AlertDialog.Builder(act).setMessage(text).setNegativeButton("取消",null).setPositiveButton("确认",(d,w)->ok.run()).show();
    }
    static void attendance(Activity act,LocalDate date,Runnable done) { new DayEditor(act,date,done).edit(); }
    private void edit() {
        boolean corrected=st.journal.edits.containsKey(date);
        LinearLayout root=Dialogs.sheetRoot(act,Fmt.date(date)+(source==null?" · 补录考勤":" · 修正考勤"),
                "按开班日归档。点击时间修改，跨夜可选次日。保存后按修正记录统计，原始记录仍保留。 ");
        WorkPlan plan=new WorkPlan(st,date);
        long now=System.currentTimeMillis()/60000L*60000L;
        long start=plan.work?plan.from:WorkPlan.at(date,540);
        long end=plan.work?plan.to:WorkPlan.at(date,1080);
        if(source==null) {
            if(start>=now)start=Math.max(WorkPlan.at(date,0),now-3600000L);
            draft.append("in",start);
        }
        if(draft.home>0 && draft.back==0) {
            long back=Math.min(now-60000L,Math.max(draft.home+60000L,new Lunch(st,plan).expected));
            draft.append("in",back);draft.back=back;
        }
        if(draft.events.size()%2==1) {
            long last=draft.events.get(draft.events.size()-1).time;
            draft.append("out",Math.min(now,end>last?end:last+3600000L));
        }
        if(source!=null && (source.out==0 || source.waiting())) {
            TextView alert=Ui.tv(act,"下班或返岗时间为预填值，请核对后保存。保存后当天按手动记录结算。",13,0xFF985800,1);
            root.addView(alert);root.addView(Ui.spacer(act,8));
        }
        rows=Ui.vertical(act);root.addView(rows,Ui.lp(-1,-2));drawRows();
        root.addView(Ui.spacer(act,12));
        note=input("备注，如临时加班、外勤、培训",st.journal.notes.getOrDefault(date,""),false);
        root.addView(note,Ui.lp(-1,-2));root.addView(Ui.spacer(act,14));
        pair(act,root,"取消",()->sheet.dismiss(),"保存考勤",this::save);
        if(source!=null) {
            TextView exclude=button(act,"排除当天误记",false,()->confirm("当天考勤将不计入统计，收入不变。可撤销。",()->{
                st.journal.edits.put(date,new Store.AttRecord());st.journal.notes.remove(date);finish();
            }));
            exclude.setBackground(Ui.rippleClear());exclude.setTextColor(0xFFA44335);root.addView(exclude,Ui.lp(-1,-2));
        }
        if(corrected) {
            Store.AttRecord raw=st.rawAttendance(date);
            String original=raw==null?"当天没有原始考勤": "原始记录  "+AttendanceStats.time(date,raw.in)+" – "+(raw.out==0?"未下班":AttendanceStats.time(date,raw.end()));
            root.addView(Ui.tv(act,original,13,Ui.MUTED,0));root.addView(Ui.spacer(act,8));
            root.addView(button(act,"撤销修正，恢复原始记录",false,()->confirm("撤销此日的手动考勤和备注？收入不受影响。",()->{
                st.journal.restore(date);finish();
            })),Ui.lp(-1,-2));
        }
        sheet=Dialogs.showSheet(act,root);
    }
    private void drawRows() {
        rows.removeAllViews();
        for(int i=0;i<draft.events.size();i++) {
            final int index=i;
            Store.AttEvent event=draft.events.get(i);
            boolean last=i==draft.events.size()-1;
            String label=i==0?"上班":last?(draft.field>0?"最后离开":"下班"):i%2==1?"离开公司":"返回公司";
            if(!last && i%2==1) {
                boolean lunch=draft.home>0 && draft.back==draft.events.get(i+1).time;
                LinearLayout line=Ui.horizontal(act);line.setGravity(Gravity.CENTER_VERTICAL);
                line.addView(Ui.tv(act,lunch?"午休时段":"中途外出",13,Ui.MUTED,1),Ui.lp(0,-2,1));
                TextView remove=button(act,"移除这段",false,()->{draft.removeGap(index);drawRows();});
                remove.setTextColor(0xFFA44335);remove.setBackground(Ui.rippleClear());line.addView(remove);rows.addView(line);
            }
            timeRow(label,event.time,t->draft.change(index,t));
            if(!last && i%2==1 && draft.home>0 && draft.back==draft.events.get(i+1).time)
                timeRow("到家暂停",draft.home,t->draft.home=t);
        }
        if(draft.field>0) {
            timeRow("外勤结束",draft.field,t->draft.field=t);
            rows.addView(button(act,"移除外勤补记",false,()->{draft.field=0;drawRows();}),Ui.lp(-1,-2));
        }
        rows.addView(Ui.spacer(act,8));
        LinearLayout add=Ui.horizontal(act);
        add.addView(button(act,"＋ 外出时段",false,()->addGap(false)),Ui.lp(0,-2,1));
        if(draft.home==0) {
            LinearLayout.LayoutParams lp=Ui.lp(0,-2,1);lp.leftMargin=Ui.dp(8);
            add.addView(button(act,"＋ 午休时段",false,()->addGap(true)),lp);
        }
        rows.addView(add,Ui.lp(-1,-2));
        TextView preview=Ui.tv(act,"",13,Ui.BRAND,1);
        preview.setGravity(Gravity.CENTER);
        try {
            Store.AttRecord sample=draft.finish(System.currentTimeMillis(),st.attendanceOf(date.minusDays(1)),st.attendanceOf(date.plusDays(1)));
            preview.setText("修正后工时  "+AttendanceStats.durationText(AttendanceStats.workMillis(sample,date,System.currentTimeMillis())));
        } catch(IllegalArgumentException e) {preview.setText(e.getMessage());preview.setTextColor(0xFFA44335);}
        rows.addView(Ui.spacer(act,10));rows.addView(preview,Ui.lp(-1,-2));
    }
    private void addGap(boolean lunch) {
        int insert=-1;long length=0;
        for(int i=0;i<draft.events.size()-1;i+=2) {
            long available=draft.events.get(i+1).time-draft.events.get(i).time;
            if(available>length){insert=i+1;length=available;}
        }
        if(length<180000){message("请先调整上下班时间，预留至少 3 分钟");return;}
        long a=draft.events.get(insert-1).time, b=draft.events.get(insert).time;
        long span=Math.min(length/3,(lunch?60:30)*60000L)/60000L*60000L;
        long from=(a+(b-a-span)/2)/60000L*60000L;
        if(from<=a)from+=60000;
        draft.events.add(insert,new Store.AttEvent("out",from,Double.NaN,Double.NaN));
        draft.events.add(insert+1,new Store.AttEvent("in",from+span,Double.NaN,Double.NaN));
        if(lunch){draft.home=from;draft.back=from+span;}
        drawRows();
    }
    private void timeRow(String title,long value,LongConsumer apply) {
        LinearLayout row=Ui.horizontal(act);row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Ui.dp(51));row.addView(Ui.tv(act,title,15,Ui.INK,1),Ui.lp(0,-2,1));
        LocalDate local=WorkPlan.date(value);
        LocalTime time=Instant.ofEpochMilli(value).atZone(ZoneId.systemDefault()).toLocalTime();
        int minute=time.getHour()*60+time.getMinute();
        TextView when=button(act,local.equals(date)?"当天":local.isAfter(date)?"次日":"前日",false,()->{
            new AlertDialog.Builder(act).setTitle(title+"日期").setItems(new String[]{"前日 · "+Fmt.date(date.minusDays(1)),"当天 · "+Fmt.date(date),"次日 · "+Fmt.date(date.plusDays(1))},(dialog,which)->{
                apply.accept(WorkPlan.at(date.plusDays(which-1),minute));drawRows();
            }).show();
        });
        when.setBackground(Ui.rippleClear());when.setContentDescription(title+"日期 "+when.getText());
        row.addView(when,Ui.lp(Ui.dp(65),-2));
        TextView clock=button(act,Fmt.hm(value),false,()->{
            new TimePickerDialog(act,(view,h,m)->{apply.accept(WorkPlan.at(local,h*60+m));drawRows();},time.getHour(),time.getMinute(),true).show();
        });
        clock.setContentDescription(title+"时间 "+clock.getText());row.addView(clock,Ui.lp(Ui.dp(96),-2));rows.addView(row);
    }
    private void save() {
        if(st.attendanceOf(date)!=source || (source!=null && source.end()!=originalEnd)) {
            message("考勤已更新，请重新打开当天记录");return;
        }
        try {
            Store.AttRecord result=draft.finish(System.currentTimeMillis(),st.attendanceOf(date.minusDays(1)),st.attendanceOf(date.plusDays(1)));
            if(result.in>=WorkPlan.at(date,1440) || result.end()<=WorkPlan.at(date,0))throw new IllegalArgumentException("工作时段需与所选日期相交");
            st.journal.edits.put(date,result);st.journal.notes.put(date,note.getText().toString().trim());finish();
        } catch(IllegalArgumentException e){message(e.getMessage());}
    }
    private void finish(){st.save();sheet.dismiss();done.run();}
}
