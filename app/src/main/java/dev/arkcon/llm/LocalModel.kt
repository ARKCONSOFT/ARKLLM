package dev.arkcon.llm

enum class LocalModel(val key:String,val title:String,val storage:String,val bytes:Long,val digest:String,val url:String,val gguf:Boolean=false) {
    GEMMA("gemma","Gemma 4 E2B","2.48 GB",2481831936L,
        "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415",
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/ee5aff3ceb300961612fa38b314dd4ff8dfabea0/gemma-4-E2B-it.litertlm"),
    LFM("lfm25-12b-q4","LFM2.5 1.2B Uncensored","731 MB",730895520L,
        "68acd89a0b21a5b6659535663961923fe7e7efc7e9ffa09ac745408af05eaeeb",
        "https://huggingface.co/zaakirio/LFM2.5-1.2B-Instruct-Uncensored-GGUF/resolve/d85c657/LFM2.5-1.2B-Instruct-Uncensored-Q4_K_M.gguf",true),
    LLAMA("llama32-3b-q4","Llama 3.2 3B Uncensored","2.02 GB",2019377920L,
        "363d44a33ed84754d2b6628243c5ed22c0aaaca3fa261ee98fa5ecda846ce82d",
        "https://huggingface.co/tostideluxekaas/Llama-3.2-3B-Instruct-uncensored-GGUF/resolve/5a815e8/Llama-3.2-3B-Instruct-uncensored-Q4_K_M.gguf",true);
    val filename get()="$key."+if(gguf) "gguf" else "litertlm"
    fun spaceNeeded(partial:Long)=bytes-partial.coerceIn(0L,bytes)+800_000_000L
    companion object {
        fun restore(key:String?)=entries.find { it.key==key } ?: GEMMA
        fun selectable(phase:String)=phase in listOf("Ready","Install","Retry","Idle")
    }
}

enum class PerformanceMode(val title:String,val tokens:Int) {
    FAST("Fast • concise replies",2048), BALANCED("Balanced • recommended",2048), ADVANCED("Advanced • longer context",4096);
    companion object { fun restore(value:String?)=entries.find {it.name==value} ?: BALANCED }
}
