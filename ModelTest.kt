package dev.arkcon.llm
fun main() {
    check(LocalModel.restore(null).filename=="gemma.litertlm")
    check(LocalModel.restore("missing")==LocalModel.GEMMA)
    check(LocalModel.entries.map {it.filename}.distinct().size==3)
    check(LocalModel.entries.map {it.title}==listOf("Gemma 4 E2B","LFM2.5 1.2B Instruct","SmolLM3 3B Instruct"))
    check(LocalModel.restore("qwen3-06b")==LocalModel.GEMMA)
    check(LocalModel.LFM.gguf && LocalModel.SMOL.gguf && !LocalModel.GEMMA.gguf)
    check(LocalModel.restore("smollm3-3b-q4")==LocalModel.GEMMA)
    check(LocalModel.restore("phi4-mini-instruct")==LocalModel.GEMMA)
    check(LocalModel.restore("lfm25-12b-q4")==LocalModel.GEMMA)
    check(LocalModel.restore("llama32-3b-q4")==LocalModel.GEMMA)
    check(LocalModel.LFM.bytes==730895168L && LocalModel.LFM.digest=="b1b3de114215d9507409a662a501a631095a479a419584e8a2ded6304b19b4f5")
    check(LocalModel.SMOL.bytes==1915305312L && LocalModel.SMOL.digest=="8334b850b7bd46238c16b0c550df2138f0889bf433809008cc17a8b05761863e")
    check(LocalModel.LFM.templateMode==1 && LocalModel.SMOL.templateMode==2)
    val history=listOf(Turn("Earlier","Answer"))
    val smol=ggufMessages(LocalModel.SMOL,"You are ONE.",history,"Next","27 December 2026")
    check(smol[1].contains("Reasoning Mode: /no_think") && smol[1].contains("You are ONE."))
    check(smol[5]=="<think>\n\n</think>\nAnswer" && smol.takeLast(2)==listOf("user","Next"))
    check(ggufMessages(LocalModel.LFM,"You are ONE.",history,"Next","27 December 2026")==listOf("system","You are ONE.","user","Earlier","assistant","Answer","user","Next"))
    check(Persona().name=="ONE.")
    for(m in LocalModel.entries) {
        check(LocalModel.restore(m.key)==m)
        check(m.digest.matches(Regex("[0-9a-f]{64}")))
        check(m.url.matches(Regex("https://huggingface.co/[^/]+/[^/]+/resolve/[a-f0-9]{40}/[^/]+")))
        check(m.spaceNeeded(m.bytes/2)==m.bytes-m.bytes/2+800000000L)
    }
    for(state in listOf("Generating","Download","Checking","Closing","Loading","Switching"))
        check(!LocalModel.selectable(state))
    for(state in listOf("Ready","Install","Retry","Idle")) check(LocalModel.selectable(state))
    println("Model selection checks passed")
}

