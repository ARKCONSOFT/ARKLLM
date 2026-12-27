package dev.arkcon.llm

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.SystemClock
import android.view.View
import android.widget.LinearLayout
import kotlin.math.sin

/** Pure frame calculation shared by both centre-fade dividers. */
data class ComposerGlowFrame(val rgb:Int,val glowing:Boolean,val strength:Float,val extent:Float,val animating:Boolean) {
    fun halfWidth(width:Float)=width.coerceAtLeast(0f)*extent/2f
}
fun composerGlowFrame(phase:String,beforeFirst:Boolean,elapsedMillis:Long,animationsEnabled:Boolean):ComposerGlowFrame {
    val rgb=when(phase) {
        "Checking","Loading","Download","Closing"->0xF5A623
        "Generating"->if(beforeFirst) 0x4285FF else 0x29D17D
        "Retry"->0xFF3333
        else->0x666666
    }
    val glowing=phase in listOf("Checking","Loading","Download","Closing","Generating")
    val animating=glowing && animationsEnabled
    if(!animating) return ComposerGlowFrame(rgb,glowing,1f,1f,false)
    val elapsed=elapsedMillis.coerceAtLeast(0L)
    val t=(elapsed/480f).coerceIn(0f,1f)
    // Smooth reveal from a small central light towards both ends.
    val extent=.06f+.94f*t*t*(3f-2f*t)
    val strength=.58f+.42f*(.5f+.5f*sin((elapsed%2_199L)/350f))
    return ComposerGlowFrame(rgb,true,strength,extent,true)
}

/** A single canvas and clock flank the composer; independent animations cannot drift. */
class ActivityDivider(context:Context):LinearLayout(context) {
    private val ink=Paint(Paint.ANTI_ALIAS_FLAG)
    private val density=resources.displayMetrics.density
    private var phase="Idle"
    private var processing=false
    private var startedAt=SystemClock.uptimeMillis()
    init {
        orientation=VERTICAL
        val strip=(13f*density+.5f).toInt()
        setPadding(0,strip,0,strip)
        clipToPadding=false
        clipChildren=false
    }
    fun update(next:String,beforeFirst:Boolean) {
        if(next!=phase || beforeFirst!=processing) {
            phase=next
            processing=beforeFirst
            startedAt=SystemClock.uptimeMillis()
            invalidate()
        }
    }
    override fun dispatchDraw(canvas:Canvas) {
        super.dispatchDraw(canvas)
        if(width<=0 || height<=0) return
        val frame=composerGlowFrame(phase,processing,SystemClock.uptimeMillis()-startedAt,ValueAnimator.areAnimatorsEnabled())
        val middle=width/2f
        val half=frame.halfWidth(width.toFloat())
        if(half<=0f) return
        val left=middle-half
        val right=middle+half
        val top=paddingTop/2f
        val bottom=height-paddingBottom/2f
        // Reuse the exact same gradient and opacity for both lines on each layer.
        for((lineWidth,alpha) in listOf(9f to 22,5f to 56,1.3f to 220)) {
            if(!frame.glowing && lineWidth>2f) continue
            val bright=frame.rgb or ((alpha*frame.strength).toInt() shl 24)
            ink.shader=LinearGradient(left,0f,right,0f,intArrayOf(frame.rgb,bright,frame.rgb),null,Shader.TileMode.CLAMP)
            val radius=lineWidth*density/2f
            canvas.drawRect(left,top-radius,right,top+radius,ink)
            canvas.drawRect(left,bottom-radius,right,bottom+radius,ink)
        }
        ink.shader=null
        if(frame.animating && isShown && windowVisibility==View.VISIBLE) postInvalidateDelayed(40)
    }
}
