#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
failed=0
report() {
    printf '%s\n' "$1"
    if [[ -n ${GITHUB_STEP_SUMMARY:-} ]]; then printf '%s\n' "$1" >> "$GITHUB_STEP_SUMMARY"; fi
}
run_check() {
    local label=$1
    shift
    if "$@"; then
        report "- PASS $label"
    else
        local rc=$?
        failed=1
        report "- FAIL $label (exit $rc). Inspect the first error above this result and rerun bash test.sh after correcting it."
        if [[ ${GITHUB_ACTIONS:-} == true ]]; then echo "::error title=$label::Regression check failed (exit $rc)"; fi
        return "$rc"
    fi
}
report '## ARK ONE regression checks'
for suite in history_test.py private_window_test.py startup_test.py; do
    run_check "$suite" python3 "$suite" || :
done
run_check native_symbols bash native_symbols_test.sh || :
cd build
if run_check compile_tests java -cp 'compiler.jar:deps/*' org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 17 -cp "code.jar:$(echo deps/*.jar|tr ' ' ':')" ../AppLockGateTest.kt ../VaultCoreTest.kt ../RegressionTest.kt ../MemoryTest.kt ../GuardTest.kt ../ModelTest.kt ../SecretaryTest.kt ../WindowTest.kt ../BusinessTest.kt ../LearningTest.kt ../SalesTest.kt ../MenuTest.kt -d check.jar; then
    for suite in Window Business Learning Sales Secretary Model Guard Memory Regression VaultCore AppLockGate Menu; do
        run_check "$suite" java -cp 'code.jar:check.jar:deps/*' "dev.arkcon.llm.${suite}TestKt" || :
    done
else
    report '- BLOCKED Kotlin tests could not compile. Resolve compiler errors first.'
fi
if run_check compile_pdf java -cp 'compiler.jar:deps/*' org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 17 -cp "$(echo deps/*.jar|tr ' ' ':')" ../app/src/main/java/dev/arkcon/llm/PdfCore.kt ../PdfCoreTest.kt -d pdfcheck.jar; then
    run_check PDF java -cp 'pdfcheck.jar:deps/*' dev.arkcon.llm.PdfCoreTestKt || :
else
    report '- BLOCKED PDF test compilation failed.'
fi
check_permissions() {
    local rc=0
    grep -REq 'BIND_NOTIFICATION_LISTENER_SERVICE|NotificationListenerService' ../app/src/main || rc=$?
    if [[ $rc == 0 ]]; then echo 'Unexpected notification reader'; return 1; fi
    [[ $rc == 1 ]]
}
run_check notification_permissions check_permissions || :
report 'Device checks pending unless separately verified. Test upgrade, cold launch, chat history, model installation and saved memory on a device.'
exit "$failed"
