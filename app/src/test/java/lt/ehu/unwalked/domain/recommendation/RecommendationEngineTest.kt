package lt.ehu.unwalked.domain.recommendation

import org.junit.Assert.assertEquals
import org.junit.Test

class RecommendationEngineTest {
    private val engine = RecommendationEngine()
    private val home = HabitualPoint(54.6872, 25.2797)

    private fun place(id: Long, name: String, category: String, northMetres: Double, cell: Long = id) =
        PlaceCandidate(id, name, category, home.lat + northMetres / 111_320.0, home.lon, cell)

    @Test
    fun placesFarFromUsualRoutesAreLeftOut() {
        val ranked = engine.rank(listOf(place(1, "Around the corner", "cafe", 200.0), place(2, "Across town", "cafe", 900.0)), emptySet(), listOf(home), emptySet())
        assertEquals(listOf("Around the corner"), ranked.map { it.place.name })
    }

    @Test
    fun dropsVisitedHiddenAndUnnamedPlaces() {
        val ranked = engine.rank(
            listOf(place(1, "Visited", "cafe", 200.0, cell = 99), place(2, "Hidden", "cafe", 200.0), place(3, "", "cafe", 200.0), place(4, "Fresh", "cafe", 200.0)),
            visitedCells = setOf(99),
            habitual = listOf(home),
            hiddenIds = setOf(2),
        )
        assertEquals(listOf("Fresh"), ranked.map { it.place.name })
    }

    @Test
    fun errandsAreNotRecommended() {
        val ranked = engine.rank(
            listOf(
                place(1, "UNIPARK", "parking_lot", 200.0),
                place(2, "Charger", "ev_charging_station", 200.0),
                place(3, "Parts", "auto_parts_store", 200.0),
                place(4, "Salon", "beauty_salon", 200.0),
                place(5, "Old Town gate", "historic_site", 200.0),
                place(6, "Dukes", "gastropub", 200.0),
            ),
            visitedCells = emptySet(),
            habitual = listOf(home),
            hiddenIds = emptySet(),
        )
        assertEquals(listOf("Old Town gate", "Dukes"), ranked.map { it.place.name })
        assertEquals(listOf(CategoryGroup.Culture, CategoryGroup.Food), ranked.map { it.categoryGroup })
    }

    @Test
    fun hookTellsWhyThePlaceIsWorthIt() {
        assertEquals(Hook.Overlooked, engine.hook(30.0, timesPassed = 12))
        assertEquals(Hook.OnYourWay, engine.hook(30.0, timesPassed = 2))
        assertEquals(Hook.AroundTheCorner, engine.hook(120.0, timesPassed = 40))
        assertEquals(Hook.JustBeyond, engine.hook(220.0, timesPassed = 40))
    }

    @Test
    fun overlookedPlacesComeFirstAndSayHowOftenYouPassed() {
        val street = listOf(HabitualPoint(home.lat, home.lon, walks = 15))
        val ranked = engine.rank(listOf(place(1, "Corner gallery", "art_gallery", 30.0), place(2, "Far park", "park", 200.0)), emptySet(), street, emptySet())
        val best = engine.filter(ranked, "", emptySet(), SortOrder.BestMatch)
        assertEquals(listOf("Corner gallery", "Far park"), best.map { it.place.name })
        assertEquals("You have walked past it 15 times", best.first().reason)
    }

    @Test
    fun famousPlaceIsExplainedWithoutCountingWikipediaPages() {
        val famous = Recommendation(place(1, "Castle", "castle", 100.0), CategoryGroup.Culture, 100.0, 2, Hook.Popular, popularity = Popularity(32, "https://en.wikipedia.org/wiki/Castle", "https://www.openstreetmap.org/"))
        assertEquals("A well known sight nearby", famous.reason)
    }

    @Test
    fun walkingMinutesRoundUpAtEightyMetresPerMinute() {
        val ranked = engine.rank(listOf(place(1, "Park", "park", 230.0)), emptySet(), listOf(home), emptySet())
        assertEquals(3, ranked.single().walkingMinutes)
        assertEquals(CategoryGroup.Nature, ranked.single().categoryGroup)
    }

    @Test
    fun withoutHistoryNothingIsRecommended() {
        assertEquals(emptyList<Recommendation>(), engine.rank(listOf(place(1, "A", "cafe", 100.0)), emptySet(), emptyList(), emptySet()))
    }

    @Test
    fun filterSearchesNameAndCategoryAndSorts() {
        val ranked = engine.rank(
            listOf(place(1, "Near cafe", "cafe", 24.0), place(2, "Far cafe", "coffee_shop", 240.0), place(3, "Old church", "church", 120.0)),
            emptySet(),
            listOf(home),
            emptySet(),
        )
        assertEquals(listOf("Near cafe", "Old church", "Far cafe"), engine.filter(ranked, "", emptySet(), SortOrder.BestMatch).map { it.place.name })
        assertEquals(listOf("Near cafe", "Old church", "Far cafe"), engine.filter(ranked, "", emptySet(), SortOrder.Closest).map { it.place.name })
        assertEquals(listOf("Near cafe", "Far cafe"), engine.filter(ranked, "", setOf(CategoryGroup.Food), SortOrder.Closest).map { it.place.name })
        assertEquals(listOf("Far cafe"), engine.filter(ranked, "coffee", emptySet(), SortOrder.Closest).map { it.place.name })
        assertEquals(listOf("Old church"), engine.filter(ranked, "CHURCH", emptySet(), SortOrder.Closest).map { it.place.name })
    }

    @Test
    fun categoryGroupsFromOvertureCodes() {
        assertEquals(CategoryGroup.Food, CategoryGroup.of("coffee_shop"))
        assertEquals(CategoryGroup.Culture, CategoryGroup.of("art_gallery"))
        assertEquals(CategoryGroup.Shops, CategoryGroup.of("lingerie_store"))
        assertEquals(CategoryGroup.Other, CategoryGroup.of("car_rental_service"))
        assertEquals("Car rental service", CategoryNames.pretty("car_rental_service"))
    }

    @Test
    fun closestSortsByWhereTheUserIsNow() {
        val ranked = engine.rank(listOf(place(1, "North cafe", "cafe", 300.0), place(2, "South cafe", "cafe", -400.0)), emptySet(), listOf(home), emptySet())
        val south = HabitualPoint(home.lat - 600.0 / 111_320.0, home.lon)
        assertEquals(listOf("North cafe", "South cafe"), engine.filter(ranked, "", emptySet(), SortOrder.Closest).map { it.place.name })
        assertEquals(listOf("South cafe", "North cafe"), engine.filter(ranked, "", emptySet(), SortOrder.Closest, here = south).map { it.place.name })
    }

    @Test
    fun interestsComeFirstInBestMatch() {
        val ranked = engine.rank(listOf(place(1, "Corner cafe", "cafe", 30.0), place(2, "City museum", "history_museum", 400.0)), emptySet(), listOf(home), emptySet())
        assertEquals("Corner cafe", engine.filter(ranked, "", emptySet(), SortOrder.BestMatch).first().place.name)
        assertEquals("City museum", engine.filter(ranked, "", emptySet(), SortOrder.BestMatch, interests = setOf(Interest.Culture)).first().place.name)
    }

    @Test
    fun interestTopicsMatchCatalogueCategories() {
        fun matching(category: String) = Interest.entries.filter { it.group == CategoryGroup.of(category) }
        assertEquals(listOf(Interest.Food), matching("coffee_shop"))
        assertEquals(listOf(Interest.Parks), matching("botanical_garden"))
        assertEquals(emptyList<Interest>(), matching("parking_lot"))
    }

    @Test
    fun interestsMatchTheFilterGroupsAndKeepEarlierChoices() {
        assertEquals(listOf("Food and drink", "Parks", "Culture", "Shops"), Interest.entries.map { it.label })
        assertEquals(listOf(Interest.Food, Interest.Culture, Interest.Parks, Interest.Shops), listOf("Coffee", "Museums", "Squares", "Markets").map { Interest.stored(it) })
        assertEquals(Interest.Food, Interest.stored("Food"))
    }

    @Test
    fun severalGroupsCanBeShownAtOnce() {
        val ranked = engine.rank(listOf(place(1, "Corner cafe", "cafe", 30.0), place(2, "City museum", "history_museum", 400.0), place(3, "Green park", "park", 200.0)), emptySet(), listOf(home), emptySet())
        assertEquals(setOf("Corner cafe", "Green park"), engine.filter(ranked, "", setOf(CategoryGroup.Food, CategoryGroup.Nature), SortOrder.BestMatch).map { it.place.name }.toSet())
    }

    private fun known(id: Long, name: String, northMetres: Double, articles: Int) =
        Recommendation(place(id, name, "museum", northMetres), CategoryGroup.Culture, northMetres, 1, Hook.Popular, popularity = Popularity(articles, null, "https://www.openstreetmap.org/"))

    @Test
    fun theMixPutsUsualRoutesFirstAndSpreadsThreeKnownPlaces() {
        val routes = engine.rank((1L..4L).map { place(it, "Route $it", "cafe", 20.0 + it) }, emptySet(), listOf(home), emptySet())
        val close = engine.near(listOf(place(1, "Route 1", "cafe", 21.0), place(9, "Close", "cafe", 900.0)), home, emptySet())
        val famous = (1..4).map { known(-it.toLong(), "Known $it", 300.0, 100 - it) }
        val mixed = engine.mix(routes + close + famous, "", emptySet(), SortOrder.BestMatch, home)
        assertEquals(listOf("Route 1", "Known 1", "Route 2", "Route 3", "Known 2", "Route 4", "Close", "Known 3"), mixed.map { it.place.name })
        assertEquals(Hook.OnYourWay, mixed.first().hook)
    }

    @Test
    fun theMixLeavesOutPlacesFartherThanOneAndAHalfKilometres() {
        val mixed = engine.mix(listOf(known(-1, "Far castle", 1_600.0, 99), known(-2, "Tower", 1_400.0, 5)), "", emptySet(), SortOrder.BestMatch, home)
        assertEquals(listOf("Tower"), mixed.map { it.place.name })
    }

    @Test
    fun searchingTheMixFindsEveryKnownPlaceOnce() {
        val famous = (1..5).map { known(-it.toLong(), "Museum $it", 300.0, 100 - it) }
        val same = engine.near(listOf(place(7, "museum 1", "museum", 300.0)), home, emptySet())
        val found = engine.mix(same + famous, "museum", emptySet(), SortOrder.BestMatch, home)
        assertEquals(listOf("Museum 1", "Museum 2", "Museum 3", "Museum 4", "Museum 5"), found.map { it.place.name })
    }
}
