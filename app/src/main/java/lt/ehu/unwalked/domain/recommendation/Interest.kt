package lt.ehu.unwalked.domain.recommendation

enum class Interest(val label: String, private val keywords: Set<String>) {
    Coffee("Coffee and cafés", setOf("cafe", "coffee", "tea", "bakery", "pastry", "dessert", "chocolatier", "ice")),
    Restaurants("Restaurants", setOf("restaurant", "bistro", "pizza", "sushi", "burger", "ramen", "noodles", "steakhouse", "kebab", "deli", "delicatessen", "food")),
    Bars("Bars and pubs", setOf("bar", "pub", "brewery", "wine", "cocktail", "gastropub")),
    Museums("Museums and galleries", setOf("museum", "gallery", "art", "cultural")),
    History("History and landmarks", setOf("monument", "memorial", "castle", "historic", "historical", "landmark", "sculpture", "statue", "fountain")),
    Worship("Churches and temples", setOf("church", "cathedral", "worship", "religious")),
    Parks("Parks and nature", setOf("park", "garden", "forest", "lake", "river", "beach", "nature", "botanical", "viewpoint", "trail", "zoo", "reserve")),
    Squares("Squares and playgrounds", setOf("square", "plaza", "playground")),
    Shows("Theatre, music and cinema", setOf("theatre", "theater", "cinema", "movie", "music", "venue")),
    Books("Books and libraries", setOf("book", "bookstore", "library")),
    Markets("Markets and small shops", setOf("market", "boutique", "antique", "second", "gift", "florist", "crafts", "roastery")),
    ;

    fun matches(category: String): Boolean = category.split('_').any(keywords::contains)
}
