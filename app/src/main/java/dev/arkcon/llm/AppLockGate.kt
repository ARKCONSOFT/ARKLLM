package dev.arkcon.llm

/** UI access policy. Only Android authentication callbacks may complete a request. */
class AppLockGate(initiallyEnabled:Boolean) {
    enum class Purpose { UNLOCK, ENABLE, DISABLE }
    class Request internal constructor(val purpose:Purpose)
    var enabled=initiallyEnabled
        private set
    var foreground=false
        private set
    private var authorized=false
    var pending:Request?=null
        private set
    private var authenticatedAt:Long?=null

    val canAccess get()=foreground && pending==null && (!enabled || authorized)

    fun resume() { foreground=true }
    fun pause() { foreground=false;authorized=false }

    fun begin(purpose:Purpose):Request? {
        if(!foreground || pending!=null) return null
        val valid=when(purpose) {
            Purpose.UNLOCK -> enabled && !authorized
            Purpose.ENABLE -> !enabled
            Purpose.DISABLE -> enabled && authorized
        }
        if(!valid) return null
        return Request(purpose).also { pending=it;authenticatedAt=null }
    }

    // The platform's credential UI can pause the Activity. A genuine success
    // arriving before onResume is usable once, during that immediate return only.
    fun authenticated(request:Request,now:Long):Boolean {
        if(pending!==request || authenticatedAt!=null) return false
        authenticatedAt=now
        return true
    }

    enum class Result { NONE, APPLIED, EXPIRED, SAVE_FAILED }
    fun finish(now:Long,save:(Boolean)->Boolean):Result {
        val request=pending ?: return Result.NONE
        val time=authenticatedAt ?: return Result.NONE
        if(!foreground) return Result.NONE
        pending=null;authenticatedAt=null
        if(now<time || now-time>5000L) return Result.EXPIRED
        if(request.purpose!=Purpose.UNLOCK) {
            val next=request.purpose==Purpose.ENABLE
            if(!save(next)) return Result.SAVE_FAILED
            enabled=next
        }
        authorized=true
        return Result.APPLIED
    }

    fun cancel(request:Request):Boolean {
        if(pending!==request) return false
        pending=null;authenticatedAt=null
        return true
    }
}
