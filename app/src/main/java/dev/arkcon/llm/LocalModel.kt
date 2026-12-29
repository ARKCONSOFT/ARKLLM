package dev.arkcon.llm

enum class LocalModel(val key:String,val title:String,val storage:String,val bytes:Long,val digest:String,val url:String,val gguf:Boolean=false) {
    GEMMA("gemma","Gemma 4 E2B","2.48 GB",2481831936L,
        "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415",
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/ee5aff3ceb300961612fa38b314dd4ff8dfabea0/gemma-4-E2B-it.litertlm"),
    LFM("lfm25-12b-instruct-official-q4","LFM2.5 1.2B Instruct","731 MB",730895168L,
        "b1b3de114215d9507409a662a501a631095a479a419584e8a2ded6304b19b4f5",
        "https://huggingface.co/LiquidAI/LFM2.5-1.2B-Instruct-GGUF/resolve/4e7112f1437070cf9f49aeb93ad965b946029f75/LFM2.5-1.2B-Instruct-Q4_K_M.gguf",true),
    SMOL("smollm3-3b-instruct-official-q4","SmolLM3 3B Instruct","1.92 GB",1915305312L,
        "8334b850b7bd46238c16b0c550df2138f0889bf433809008cc17a8b05761863e",
        "https://huggingface.co/ggml-org/SmolLM3-3B-GGUF/resolve/4965cb60b150737b68a0408c36aeefb65078f894/SmolLM3-Q4_K_M.gguf",true);
    // Native prompt mode; model metadata remains authoritative for LFM.
    val developer get()=when(this) {GEMMA->"Google DeepMind";LFM->"Liquid AI";SMOL->"Hugging Face"}
    val templateMode get()=when(this) {GEMMA->0;LFM->1;SMOL->2}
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
