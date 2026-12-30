package dev.arkcon.llm

/** Stable menu destinations; only this non-sensitive identifier is saved across recreation. */
enum class MenuPage(val title:String) {
    MAIN("ARK ONE."), HISTORY("Chat history"), TOOLS("Work tools"),
    MODELS("Models"), SETTINGS("Settings"), ABOUT("About");
    companion object {
        fun restore(value:String?)=entries.firstOrNull {it.name==value}
    }
}

/** In-drawer routes. Plugins sits under App Settings so Back can restore the parent page. */
enum class MenuRoute(val key:String,val page:MenuPage) {
    MENU("menu",MenuPage.MAIN),
    MODEL("model",MenuPage.MODELS),
    APP("app",MenuPage.SETTINGS),
    PLUGINS("plugins",MenuPage.TOOLS),
    ABOUT("about",MenuPage.ABOUT);
    companion object {
        fun fromKey(key:String)=entries.firstOrNull {it.key==key} ?: MENU
        fun fromPage(page:MenuPage?)=when(page) {
            MenuPage.MODELS->MODEL
            MenuPage.SETTINGS->APP
            MenuPage.TOOLS->PLUGINS
            MenuPage.ABOUT->ABOUT
            else->MENU
        }
        fun path(route:MenuRoute)=when(route) {
            MENU->listOf(MENU)
            PLUGINS->listOf(MENU,APP,PLUGINS)
            else->listOf(MENU,route)
        }
    }
}

/** Nested drawer stack. Back pops one route; a null result means the menu should close. */
class MenuNav(initial:MenuPage=MenuPage.MAIN) {
    private val stack=mutableListOf<MenuRoute>()
    init { restore(initial) }
    val current get()=stack.last()
    val page get()=current.page
    val depth get()=stack.size
    fun snapshot()=stack.map {it.key}
    fun restore(page:MenuPage?) {
        stack.clear()
        stack.addAll(MenuRoute.path(MenuRoute.fromPage(page)))
    }
    fun open(route:MenuRoute) {
        if(route==current) return
        stack.clear()
        stack.addAll(MenuRoute.path(route))
    }
    fun openKey(key:String)=open(MenuRoute.fromKey(key))
    fun back():MenuRoute? {
        if(stack.size<=1) return null
        stack.removeAt(stack.lastIndex)
        return stack.last()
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
