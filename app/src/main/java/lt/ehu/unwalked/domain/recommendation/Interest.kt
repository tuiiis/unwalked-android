package lt.ehu.unwalked.domain.recommendation

enum class Interest(val group: CategoryGroup, private val earlier: Set<String>) {
    Food(CategoryGroup.Food, setOf("Coffee", "Restaurants", "Bars")),
    Parks(CategoryGroup.Nature, setOf("Squares")),
    Culture(CategoryGroup.Culture, setOf("Museums", "History", "Worship", "Shows", "Books")),
    Shops(CategoryGroup.Shops, setOf("Markets")),
    ;

    val label: String get() = group.label

    fun matches(category: String): Boolean = CategoryGroup.of(category) == group

    companion object {
        fun stored(name: String): Interest? = entries.firstOrNull { it.name == name || name in it.earlier }
    }
}
