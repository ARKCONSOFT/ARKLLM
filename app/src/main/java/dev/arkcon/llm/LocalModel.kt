package dev.arkcon.llm

enum class LocalModel(val key:String,val title:String,val storage:String,val bytes:Long,val digest:String,val url:String) {
    GEMMA("gemma","Gemma 4 E2B","2.48 GB",2481831936L,
        "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415",
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/ee5aff3ceb300961612fa38b314dd4ff8dfabea0/gemma-4-E2B-it.litertlm"),
    QWEN("qwen3-06b","Qwen3 0.6B","614 MB",613722264L,
        "c5f39b4191926786c3e6668b62af4d6eb15248dfc7a5348252a9b406f33f2108",
        "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/8d42ab5f1db14cad987fac57aeb17d070f9e180d/Qwen3-0.6B.litertlm");

    val filename get()="$key.litertlm"
    fun spaceNeeded(partial:Long)=bytes-partial.coerceIn(0L,bytes)+800_000_000L
    companion object {
        fun restore(key:String?)=entries.find { it.key==key } ?: GEMMA
        fun selectable(phase:String)=phase in listOf("Ready","Install","Retry","Idle")
    }
}
