set -e
cd "$(dirname "$0")"
python3 history_test.py
python3 private_window_test.py
python3 startup_test.py
bash native_symbols_test.sh
cd build
java -cp 'compiler.jar:deps/*' org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 17 -cp "code.jar:$(echo deps/*.jar|tr ' ' ':')" ../AppLockGateTest.kt ../VaultCoreTest.kt ../RegressionTest.kt ../MemoryTest.kt ../GuardTest.kt ../ModelTest.kt ../SecretaryTest.kt ../WindowTest.kt ../BusinessTest.kt ../LearningTest.kt ../SalesTest.kt -d check.jar
java -cp 'code.jar:check.jar:deps/*' dev.arkcon.llm.WindowTestKt
java -cp 'code.jar:check.jar:deps/*' dev.arkcon.llm.BusinessTestKt
java -cp "code.jar:check.jar:deps/*" dev.arkcon.llm.LearningTestKt
java -cp "code.jar:check.jar:deps/*" dev.arkcon.llm.SalesTestKt
java -cp 'compiler.jar:deps/*' org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 17 -cp "$(echo deps/*.jar|tr ' ' ':')" ../app/src/main/java/dev/arkcon/llm/PdfCore.kt ../PdfCoreTest.kt -d pdfcheck.jar
java -cp 'pdfcheck.jar:deps/*' dev.arkcon.llm.PdfCoreTestKt

java -cp 'code.jar:check.jar:deps/*' dev.arkcon.llm.SecretaryTestKt

if grep -RE 'BIND_NOTIFICATION_LISTENER_SERVICE|NotificationListenerService' ../app/src/main; then
    echo "Unexpected notification reader"
    exit 1
fi

java -cp 'code.jar:check.jar:deps/*' dev.arkcon.llm.ModelTestKt

java -cp 'code.jar:check.jar:deps/*' dev.arkcon.llm.GuardTestKt
java -cp 'code.jar:check.jar:deps/*' dev.arkcon.llm.MemoryTestKt

java -cp 'code.jar:check.jar:deps/*' dev.arkcon.llm.RegressionTestKt

java -cp 'code.jar:check.jar:deps/*' dev.arkcon.llm.VaultCoreTestKt
java -cp 'code.jar:check.jar:deps/*' dev.arkcon.llm.AppLockGateTestKt
