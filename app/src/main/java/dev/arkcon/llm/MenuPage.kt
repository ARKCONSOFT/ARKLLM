package dev.arkcon.llm

/** Stable menu destinations; only this non-sensitive identifier is saved across recreation. */
enum class MenuPage(val title:String) {
    MAIN("ARK ONE."), HISTORY("Chat history"), TOOLS("Work tools"),
    MODELS("Models"), SETTINGS("Settings"), ABOUT("About");
    companion object {
        fun restore(value:String?)=entries.firstOrNull {it.name==value}
    }
}

/** A model may be replaced before it is loaded; entering a chat requires a ready model. */
fun menuBusyReason(phase:String,voice:Boolean,pdf:Boolean,requireReady:Boolean):String? = when {
    voice -> "Finish voice chat first"
    pdf -> "Finish PDF export first"
    if(requireReady) phase!="Ready" else !LocalModel.selectable(phase) -> when(phase) {
        "Generating" -> "Wait for the reply or stop generation"
        "Loading","Checking","Download","Closing","Switching" -> "Wait for the model"
        else -> "Load a model first"
    }
    else -> null
}
