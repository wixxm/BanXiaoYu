package com.cindy.shiftalarm;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.view.animation.AnimationUtils;

/** Artwork from the design preview. Only the beam and sail move while visible. */
final class Shore extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Path wedge=new Path(),sail=new Path(),hull=new Path();
    private final RectF bounds=new RectF(0,0,400,460);
    private final Bitmap image,harbor;
    private final Shader light;
    private final boolean night=Ui.dark;
    private int scroll;
    private boolean active;
    Shore(Context context){
        super(context);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        image=BitmapFactory.decodeResource(getResources(),night?R.drawable.shore_dusk:R.drawable.shore_dawn);
        harbor=BitmapFactory.decodeResource(getResources(),night?R.drawable.harbor_dusk:R.drawable.harbor_dawn);
        light=new LinearGradient(105,0,326,0,0x00FFF2BB,0x9AFEE9BA,Shader.TileMode.CLAMP);

        wedge.moveTo(94,114);wedge.lineTo(326,165);wedge.lineTo(326,170);wedge.lineTo(94,199);wedge.close();
        sail.moveTo(-1,-19);sail.lineTo(-10,-2);sail.lineTo(-1,-2);sail.close();
        hull.moveTo(-11,0);hull.lineTo(10,0);hull.lineTo(6,3);hull.lineTo(-7,3);hull.close();
    }
    void scroll(int y){scroll=y;invalidate();}
    private boolean header;
    void page(int index){active=index==0;header=index==1||index==3;invalidate();}
    @Override protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);invalidate();}
    @Override protected void onDraw(Canvas canvas){
        if(image==null)return;
        if(header){
            if(scroll>=Ui.dp(184)||harbor==null)return;
            canvas.save();canvas.translate(0,-scroll);
            float w=getWidth();paint.setShader(null);paint.setAlpha(225);
            canvas.drawBitmap(harbor,null,new RectF(0,0,w,Ui.dp(184)),paint);
            canvas.restore();return;
        }
        if(!active)return;
        float height=Ui.dp(436);
        if(scroll>=height)return;
        canvas.save();canvas.translate(0,-scroll);canvas.scale(getWidth()/400f,height/460f);
        paint.setShader(null);paint.setAlpha(255);canvas.drawBitmap(image,null,bounds,paint);
        boolean moving=active&&Ui.motion()&&getWindowVisibility()==VISIBLE&&isShown()&&scroll<height*.64f;
        float t=moving?(AnimationUtils.currentAnimationTimeMillis()%36000)/1000f:0;
        if(active){
            paint.setAlpha(255);
            if(night){canvas.save();canvas.rotate((float)(Math.sin(t*Math.PI/4.5)*11),326,167);paint.setShader(light);canvas.drawPath(wedge,paint);canvas.restore();}
            paint.setShader(null);canvas.save();canvas.translate(105+(float)Math.sin(t*Math.PI/9)*12,268+(float)Math.sin(t*Math.PI/2)*1.4f);
            canvas.rotate((float)Math.sin(t*Math.PI/3)*3);paint.setColor(0xFFFCF3CD);canvas.drawPath(sail,paint);
            paint.setColor(0xFF233852);paint.setStrokeWidth(1);canvas.drawLine(0,-21,0,0,paint);canvas.drawPath(hull,paint);canvas.restore();
        }
        canvas.restore();
        if(moving)postInvalidateDelayed(64);
    }
}
