package dev.arkcon.llm
import android.content.Context
import android.graphics.*
import android.view.View
import android.os.SystemClock
class ActivityDivider(context:Context):View(context) {
    private val ink=Paint(Paint.ANTI_ALIAS_FLAG)
    private var phase="Idle"
    private var processing=false
    fun update(next:String,beforeFirst:Boolean) {
        if(next!=phase || beforeFirst!=processing) {phase=next;processing=beforeFirst;invalidate()}
    }
    override fun onDraw(c:Canvas) {
        val d=resources.displayMetrics.density
        val color=when(phase) {
            "Checking","Loading","Download","Closing"->Color.rgb(245,166,35)
            "Generating"->if(processing) Color.rgb(66,133,255) else Color.rgb(41,209,125)
            "Retry"->Color.rgb(255,51,51)
            else->Color.rgb(102,102,102)
        }
        val animate=phase in listOf("Checking","Loading","Download","Closing","Generating")
        val enabled=android.animation.ValueAnimator.areAnimatorsEnabled()
        val strength=if(animate && enabled) .58f+.42f*(.5f+.5f*kotlin.math.sin(SystemClock.uptimeMillis()/350f)) else 1f
        val center=height/2f
        for((w,a) in listOf(7f to 20,4f to 55,1.3f to 220)) {
            if(!animate && w>2f) continue
            val middle=(color and 0xffffff) or ((a*strength).toInt() shl 24)
            ink.shader=LinearGradient(0f,0f,width.toFloat(),0f,intArrayOf(Color.TRANSPARENT,middle,Color.TRANSPARENT),null,Shader.TileMode.CLAMP)
            c.drawRect(0f,center-w*d/2,width.toFloat(),center+w*d/2,ink)
        }
        if(animate && enabled && isShown) postInvalidateDelayed(45)
    }
}
