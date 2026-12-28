package com.cindy.shiftalarm;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import java.time.LocalTime;

/** A vector seascape drawn once per layout. No timer or continuous background animation. */
final class Coast extends Drawable {
    enum Kind { SKY, SHIFT, TOTAL, INTRO, RING }
    private final Kind kind;
    private final boolean night;
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Path path=new Path();
    private final RectF area=new RectF();
    private final Path mask=new Path();
    private final Paint sky=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint[] haze={new Paint(),new Paint(),new Paint()};
    private int opacity=255;
    private float rise=1;
    Coast(Kind kind) {
        this.kind=kind;
        int hour=LocalTime.now().getHour();
        night=kind==Kind.RING || (kind==Kind.SHIFT && (hour<6 || hour>=18));
    }
    void setRise(float v) {rise=v;invalidateSelf();}
    @Override protected void onBoundsChange(Rect b) {
        int w=b.width(), h=b.height();
        if(w==0 || h==0) return;
        area.set(b);mask.reset();
        boolean card=kind==Kind.SHIFT || kind==Kind.TOTAL;
        float r=card?Ui.dp(26):0;
        mask.addRoundRect(area,r,r,Path.Direction.CW);
        int[] colors;
        if(kind==Kind.SKY) colors=Ui.dark?new int[]{0xFF091B39,0xFF263F61,0xFF11243C}:new int[]{0xFF98CBF2,0xFFDBEAF7,0xFFD3E5F5};
        else if(kind==Kind.INTRO) colors=new int[]{0xFF062D49,0xFF063E51,0xFF098788};
        else if(kind==Kind.RING) colors=new int[]{0xFF0B394D,0xFF0A293D,0xFF07192D};
        else if(night) colors=new int[]{0xFF0A2946,0xFF254575,0xFF8676A1};
        else colors=new int[]{0xFF065366,0xFF178B93,0xFF8BD9C4};
        sky.setShader(new LinearGradient(0,0,card?w:w*.12f,card?h*.3f:h,colors,null,Shader.TileMode.CLAMP));
        glow(0,w*.05f,h*.05f,w*.82f,kind==Kind.SKY?(Ui.dark?0x65344E77:0x8290C6F4):0x5045C4B2);
        glow(1,w*.97f,h*.38f,w*.72f,kind==Kind.SKY?(Ui.dark?0x80705177:0xBCFFE1CB):0x39B4E1FF);
        glow(2,w*.21f,h*.9f,w*.78f,kind==Kind.SKY?(Ui.dark?0x78205467:0xA3B4DFEC):0x432587A0);
    }
    private void glow(int i,float x,float y,float r,int color) {
        haze[i].setShader(new RadialGradient(x,y,r,color,color&0xFFFFFF,Shader.TileMode.CLAMP));
    }
    private void color(int c) {ink.setShader(null);ink.setStyle(Paint.Style.FILL);ink.setColor(c);}
    private void line(Canvas c,float x,float y,float u,float v,int col,float sw) {
        color(col);ink.setStrokeWidth(sw);ink.setStrokeCap(Paint.Cap.ROUND);c.drawLine(x,y,u,v,ink);
    }
    private void poly(Canvas c,int col,float... pts) {
        path.reset();path.moveTo(pts[0],pts[1]);
        for(int i=2;i<pts.length;i+=2) path.lineTo(pts[i],pts[i+1]);
        path.close();color(col);c.drawPath(path,ink);
    }
    private void bird(Canvas c,float x,float y,float size) {
        color(0xDBFFFFFF);ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(1.45f);
        path.reset();path.moveTo(x-size,y-size*.32f);path.quadTo(x-size*.34f,y-size*.4f,x,y);
        path.quadTo(x+size*.34f,y-size*.6f,x+size,y-size*.63f);c.drawPath(path,ink);
    }
    private void beacon(Canvas c,boolean dark) {
        // Facets of the tower, lantern room, copper roof and balcony.
        int side=dark?0xFF799FB2:0xFF91C5C4;
        poly(c,0xFFF6F9E6,302,73,314,73,321,124,295,124);
        poly(c,side,310,73,314,73,321,124,311,124);
        poly(c,0xFFE66D4F,300,87,316,87,317,96,299,96);
        poly(c,0xFFAF5345,310,87,316,87,317,96,311,96);
        color(0xFF103F51);c.drawRoundRect(303,110,308,124,2.5f,2.5f,ink);
        line(c,305,80,305,83,0xFF1A5363,2.2f);
        line(c,306,101,306,104,0xFF1A5363,2.3f);
        if(dark) poly(c,0x33FFF2B3,309,62,208,44,208,73,309,67);
        color(0xFF123E53);c.drawRect(301,57,315,72,ink);
        color(0xFFFFD387);c.drawRect(303,59,313,68,ink);
        line(c,308,59,308,68,0xFF745547,1);
        line(c,308,48,308,57,0xFF123E53,1.6f);
        poly(c,0xFFFF865C,298,57,308,49,318,57);
        line(c,298,57,318,57,0xFF173E51,1.7f);
        line(c,296,72,320,72,0xFF103B50,3.1f);
        line(c,296,66,320,66,0xFF103B50,1);
        for(int x=296;x<=320;x+=4) line(c,x,66,x,71,0xFF103B50,1);
        if(dark){color(0x28FFE099);c.drawCircle(308,64,14,ink);}
    }
    private void landscape(Canvas c,boolean dark,float aspect) {
        float sunX=259, sunY=82+(1-rise)*30;
        int sun=c.save();
        c.scale(Math.min(1f,aspect),Math.min(1f,1f/aspect),sunX,sunY);
        color(0x1FFFF2BD);c.drawCircle(sunX,sunY,47,ink);
        color(0x30FFF0C0);c.drawCircle(sunX,sunY,34,ink);
        color(dark?0xFFF5F4E2:0xFFFFDD88);c.drawCircle(sunX,sunY,24,ink);
        if(dark){color(0xFF54668E);c.drawCircle(sunX+10,sunY-8,21,ink);}
        c.restoreToCount(sun);
        if(dark){
            for(int i=0;i<24;i++){
                color(0xBBFFFFFF);c.drawCircle(152+(i*83)%205,8+(i*23)%65,i%4==0?1.2f:.65f,ink);
            }
        } else {
            bird(c,214,69,7);bird(c,230,55,5);bird(c,202,85,4);
            line(c,249,75,275,75,0x55FFF8E0,2);
        }
        poly(c,dark?0xFF596695:0xFF8AD7C4,127,112,183,79,223,102,238,99,259,111,283,88,302,99,336,76,360,85,360,150,125,150);
        poly(c,dark?0xFF3B557D:0xFF4AAFA8,115,131,178,104,206,108,235,118,274,107,309,116,360,91,360,156,115,155);
        color(dark?0xFF436688:0xFF65C5BB);c.drawRect(115,113,360,210,ink);
        for(int i=0;i<9;i++) {
            float dx=(i*7)%13-6, w=16-i*1.25f, y=115+i*3;
            line(c,256+dx-w,y,256+dx+w,y,0xA5FFF3C3,1.35f);
        }
        for(int i=0;i<16;i++){
            float x=149+(i*61)%143,y=116+(i*37)%39;
            line(c,x,y,x+3+i%8,y,0x70D9FFF6,1);
        }
        int tower=c.save();
        c.scale(Math.min(1.1f,aspect),Math.min(1f,1f/aspect),308,120);
        beacon(c,dark);
        c.restoreToCount(tower);
        poly(c,dark?0xFF1C405E:0xFF176771,244,152,266,132,289,125,298,116,323,117,342,106,360,102,360,204,160,204);
        poly(c,dark?0xFF18344E:0xFF104E5D,165,174,239,144,277,142,294,128,338,120,361,106,361,209,165,209);
        for(int i=0;i<6;i++){
            int x=327+i*7,y=119-i*2,h=12+(i*13)%20;
            poly(c,0xFF134C59,x-5,y,x,y-h,x+5,y);
        }
        color(0xFF094B5B);ink.setShader(new LinearGradient(0,0,296,0,new int[]{0xFF054454,0xF5065262,0x00065363},new float[]{0,.52f,.95f},Shader.TileMode.CLAMP));
        c.drawRect(0,0,360,210,ink);
        ink.setShader(new LinearGradient(0,118,0,180,0x00042E43,0xF9083649,Shader.TileMode.CLAMP));c.drawRect(0,118,360,210,ink);
        ink.setShader(new LinearGradient(0,0,0,59,0xCC05384B,0x0006384B,Shader.TileMode.CLAMP));c.drawRect(0,0,360,55,ink);
    }
    @Override public void draw(Canvas canvas) {
        float w=area.width(),h=area.height();if(w<=0||h<=0)return;
        int base=canvas.save();canvas.clipPath(mask);
        sky.setAlpha(opacity);canvas.drawRect(area,sky);
        if(kind==Kind.SKY || kind==Kind.INTRO || kind==Kind.RING) {
            for(Paint p:haze)canvas.drawRect(area,p);
            if(kind!=Kind.SKY) {
                color(0x20C2FFF4);ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(Ui.dp(1));
                for(int i=0;i<4;i++) canvas.drawCircle(w*.5f,h*.5f,w*(.26f+i*.14f)*(.7f+.3f*rise),ink);
                for(int i=0;i<3;i++) {
                    float y=h*(.84f+.055f*i);
                    color(0x2042DCCE);path.reset();path.moveTo(0,y);
                    path.cubicTo(w*.32f,y-h*.14f,w*.58f,y+h*.12f,w,y-h*.055f);
                    path.lineTo(w,h);path.lineTo(0,h);path.close();canvas.drawPath(path,ink);
                }
            }
        } else {
            int level=canvas.save();canvas.scale(w/360f,h/200f);
            landscape(canvas,night,(h/200f)/(w/360f));
            canvas.restoreToCount(level);
            color(0x65FFFFFF);ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(Ui.dp(1));canvas.drawPath(mask,ink);
        }
        canvas.restoreToCount(base);
    }
    @Override public void getOutline(Outline outline) {outline.setRoundRect(getBounds(),Ui.dp(26));}
    @Override public void setAlpha(int value){opacity=value;invalidateSelf();}
    @Override public void setColorFilter(ColorFilter filter){sky.setColorFilter(filter);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
