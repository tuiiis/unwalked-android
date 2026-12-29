package lt.unwalked.data.photos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BestPhotoTest {
    private fun best(vararg photos: Photo) = PlacePhotos.best(photos.toList())?.url

    @Test
    fun aSummerPhotoReplacesAWinterOne() {
        assertEquals("summer", best(Photo("winter", Season.Bare, Shows.Place), Photo("summer", Season.Summer, Shows.Place)))
    }

    @Test
    fun theMainPhotoStaysUnlessItIsAWinterOne() {
        assertEquals("main", best(Photo("main", Season.Unclear, Shows.Place), Photo("summer", Season.Summer, Shows.Place)))
    }

    @Test
    fun aWinterPhotoOfThePlaceBeatsASummerOneOfTheStreet() {
        assertEquals("place", best(Photo("place", Season.Bare, Shows.Place), Photo("street", Season.Summer, Shows.Building)))
    }

    @Test
    fun aShotOfTheBuildingBeatsAPhotoTakenNearby() {
        assertEquals("building", best(Photo("nearby", Season.Summer, Shows.Surroundings), Photo("building", Season.Bare, Shows.Building)))
    }

    @Test
    fun buildsTheAddressOfASmallCommonsPhoto() {
        assertEquals(
            "https://upload.wikimedia.org/wikipedia/commons/thumb/a/a9/Example.jpg/330px-Example.jpg",
            PlacePhotos.commonsThumbnail("Example.jpg"),
        )
    }

    @Test
    fun noPhotosGiveNothing() {
        assertNull(best())
    }
}
