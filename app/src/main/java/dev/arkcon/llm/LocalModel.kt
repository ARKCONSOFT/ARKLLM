package dev.arkcon.llm

enum class LocalModel(val key:String,val title:String,val storage:String,val bytes:Long,val digest:String,val url:String) {
    GEMMA("gemma","Gemma 4 E2B","2.48 GB",2481831936L,
        "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415",
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/ee5aff3ceb300961612fa38b314dd4ff8dfabea0/gemma-4-E2B-it.litertlm"),
    SMOL("smollm3-3b-q4","SmolLM3 3B","2.01 GB",2008924160L,
        "10a6262fd4eb5e30573c9e1002131135c93fdf38305f869dd9637c7b0d5fbc47",
        "https://huggingface.co/litert-community/SmolLM3-3B/resolve/845d0cbd276ec32960c1390785ba52a821a25378/SmolLM3-3B_q4_block32_ekv4096_long_prompt_fix.litertlm"),
    PHI("phi4-mini-instruct","Phi-4 Mini Instruct","3.91 GB",3910090752L,
        "7764d4deb53800578307be33039476b38a6c370fff71bedb3c0552563e23ab02",
        "https://huggingface.co/litert-community/Phi-4-mini-instruct/resolve/56afc01737f19f1b3fc9713be1f9cc859e4684b6/Phi-4-mini-instruct_multi-prefill-seq_q8_ekv4096.litertlm");

    val filename get()="$key.litertlm"
    fun spaceNeeded(partial:Long)=bytes-partial.coerceIn(0L,bytes)+800_000_000L
    companion object {
        fun restore(key:String?)=entries.find { it.key==key } ?: GEMMA
        fun selectable(phase:String)=phase in listOf("Ready","Install","Retry","Idle")
    }
}
