package dev.arkcon.llm
fun main() {
    check(LocalModel.restore(null).filename=="gemma.litertlm")
    check(LocalModel.restore("missing")==LocalModel.GEMMA)
    check(LocalModel.entries.map {it.filename}.distinct().size==3)
    check(LocalModel.entries.map {it.title}==listOf("Gemma 4 E2B","LFM2.5 1.2B Uncensored","Llama 3.2 3B Uncensored"))
    check(LocalModel.restore("qwen3-06b")==LocalModel.GEMMA)
    check(LocalModel.LFM.gguf && LocalModel.LLAMA.gguf && !LocalModel.GEMMA.gguf)
    check(LocalModel.restore("smollm3-3b-q4")==LocalModel.GEMMA)
    check(LocalModel.restore("phi4-mini-instruct")==LocalModel.GEMMA)
    check(Persona().name=="ONE.")
    for(m in LocalModel.entries) {
        check(LocalModel.restore(m.key)==m)
        check(m.digest.matches(Regex("[0-9a-f]{64}")))
        check(m.spaceNeeded(m.bytes/2)==m.bytes-m.bytes/2+800000000L)
    }
    for(state in listOf("Generating","Download","Checking","Closing","Loading","Switching"))
        check(!LocalModel.selectable(state))
    for(state in listOf("Ready","Install","Retry","Idle")) check(LocalModel.selectable(state))
    println("Model selection checks passed")
}

