package dev.arkcon.llm

import android.content.Context
import android.graphics.*
import android.view.View

// Use the approved artwork at its original proportions, fitting both blocks independently.
class Splash(ctx:Context):View(ctx) {
    private val art=BitmapFactory.decodeResource(resources,resources.getIdentifier("ark_splash","drawable",ctx.packageName))
    private val mark=Rect(668,365,1506,680)
    private val footer=Rect(800,813,1506,917)
    private val paint=Paint(Paint.FILTER_BITMAP_FLAG)
    var reveal=0f
        set(value){ field=value;invalidate() }
    override fun onDraw(canvas:Canvas) {
        val portrait=height>width
        val right=width*.94f
        fun drawPart(src:Rect,w:Float,center:Float,f:Float) {
            val h=w*src.height()/src.width()
            val y=center-h/2+(1-f)*h*.1f
            paint.alpha=(255*f).toInt()
            canvas.drawBitmap(art,src,RectF(right-w,y,right,y+h),paint)
        }
        val w=minOf(width*(if(portrait) .88f else .53f),height*1.05f)
        drawPart(mark,w,height*.52f,(reveal*3.5f).coerceIn(0f,1f))
        drawPart(footer,w*.84f,height*.87f,((reveal-.14f)*3.5f).coerceIn(0f,1f))
    }
}
