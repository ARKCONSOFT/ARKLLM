package dev.arkcon.llm

fun main() {
    val off=AppLockGate(false)
    val gate=off
    var saved=false
    var writes=0
    val save:(Boolean)->Boolean={ saved=it;writes++;true }
    check(!gate.canAccess && gate.begin(AppLockGate.Purpose.ENABLE)==null)
    gate.resume()
    check(gate.canAccess && !gate.enabled)
    val canceled=gate.begin(AppLockGate.Purpose.ENABLE)!!
    check(!gate.canAccess && gate.begin(AppLockGate.Purpose.ENABLE)==null)
    check(gate.cancel(canceled))
    check(!gate.authenticated(canceled,100) && writes==0 && !gate.enabled && gate.canAccess)
    val failed=gate.begin(AppLockGate.Purpose.ENABLE)!!
    check(gate.authenticated(failed,110))
    check(gate.finish(111){false}==AppLockGate.Result.SAVE_FAILED)
    check(!gate.enabled && gate.canAccess)
    val enable=gate.begin(AppLockGate.Purpose.ENABLE)!!
    check(gate.authenticated(enable,120))
    check(!gate.authenticated(enable,121))
    check(gate.finish(122,save)==AppLockGate.Result.APPLIED)
    check(gate.enabled && gate.canAccess && saved && writes==1)
    gate.pause()
    check(!gate.canAccess)
    gate.resume()
    check(!gate.canAccess && gate.begin(AppLockGate.Purpose.DISABLE)==null)
    val unlock=gate.begin(AppLockGate.Purpose.UNLOCK)!!
    gate.pause()
    check(gate.authenticated(unlock,200))
    check(gate.finish(201,save)==AppLockGate.Result.NONE && !gate.canAccess)
    gate.resume()
    check(gate.finish(202,save)==AppLockGate.Result.APPLIED && gate.canAccess && writes==1)
    val disableCanceled=gate.begin(AppLockGate.Purpose.DISABLE)!!
    gate.pause()
    check(gate.cancel(disableCanceled))
    gate.resume()
    check(!gate.canAccess && gate.enabled && writes==1)
    val expired=gate.begin(AppLockGate.Purpose.UNLOCK)!!
    gate.pause()
    check(gate.authenticated(expired,300))
    gate.resume()
    check(gate.finish(5301,save)==AppLockGate.Result.EXPIRED)
    check(!gate.canAccess && !gate.authenticated(expired,5302))
    val unlockAgain=gate.begin(AppLockGate.Purpose.UNLOCK)!!
    check(gate.authenticated(unlockAgain,5400))
    check(gate.finish(5401,save)==AppLockGate.Result.APPLIED && gate.canAccess)
    val failedDisable=gate.begin(AppLockGate.Purpose.DISABLE)!!
    check(gate.authenticated(failedDisable,5500))
    check(gate.finish(5501){false}==AppLockGate.Result.SAVE_FAILED && gate.enabled)
    val disable=gate.begin(AppLockGate.Purpose.DISABLE)!!
    gate.pause()
    check(gate.authenticated(disable,5600))
    check(gate.finish(5601,save)==AppLockGate.Result.NONE && saved)
    gate.resume()
    check(gate.finish(5602,save)==AppLockGate.Result.APPLIED)
    check(gate.canAccess && !gate.enabled && !saved && writes==2)
    gate.pause();gate.resume()
    check(gate.canAccess)
    val recreated=AppLockGate(true)
    recreated.resume()
    check(!recreated.canAccess && recreated.enabled)
    val locked=AppLockGate(true)
    locked.resume()
    val prompt=locked.begin(AppLockGate.Purpose.UNLOCK)!!
    check(locked.cancel(prompt) && !locked.canAccess && locked.enabled && locked.pending==null)
    check(locked.begin(AppLockGate.Purpose.UNLOCK)!=null)
    println("App lock gate: enable/disable, cancellation, failed writes, relock, stale callbacks, credential return and expiry passed")
}
