package lt.ehu.unwalked.domain.geo

import lt.ehu.unwalked.domain.route.LatLon

object CountryCentres {
    private val capitals = mapOf(
        "LT" to LatLon(54.6872, 25.2797),
        "LV" to LatLon(56.9496, 24.1052),
        "EE" to LatLon(59.4370, 24.7536),
        "PL" to LatLon(52.2297, 21.0122),
        "BY" to LatLon(53.9006, 27.5590),
        "UA" to LatLon(50.4501, 30.5234),
        "DE" to LatLon(52.5200, 13.4050),
        "FI" to LatLon(60.1699, 24.9384),
        "SE" to LatLon(59.3293, 18.0686),
        "NO" to LatLon(59.9139, 10.7522),
        "DK" to LatLon(55.6761, 12.5683),
        "GB" to LatLon(51.5072, -0.1276),
        "IE" to LatLon(53.3498, -6.2603),
        "FR" to LatLon(48.8566, 2.3522),
        "ES" to LatLon(40.4168, -3.7038),
        "PT" to LatLon(38.7223, -9.1393),
        "IT" to LatLon(41.9028, 12.4964),
        "NL" to LatLon(52.3676, 4.9041),
        "BE" to LatLon(50.8503, 4.3517),
        "LU" to LatLon(49.6116, 6.1319),
        "CH" to LatLon(46.9480, 7.4474),
        "AT" to LatLon(48.2082, 16.3738),
        "CZ" to LatLon(50.0755, 14.4378),
        "SK" to LatLon(48.1486, 17.1077),
        "HU" to LatLon(47.4979, 19.0402),
        "SI" to LatLon(46.0569, 14.5058),
        "HR" to LatLon(45.8150, 15.9819),
        "RS" to LatLon(44.7866, 20.4489),
        "RO" to LatLon(44.4268, 26.1025),
        "BG" to LatLon(42.6977, 23.3219),
        "GR" to LatLon(37.9838, 23.7275),
        "MD" to LatLon(47.0105, 28.8638),
        "GE" to LatLon(41.7151, 44.8271),
        "AM" to LatLon(40.1792, 44.4991),
        "TR" to LatLon(41.0082, 28.9784),
        "IS" to LatLon(64.1466, -21.9426),
        "US" to LatLon(40.7128, -74.0060),
        "CA" to LatLon(43.6532, -79.3832),
        "IL" to LatLon(32.0853, 34.7818),
        "KZ" to LatLon(43.2389, 76.8897),
    )

    fun of(code: String?): LatLon? = code?.trim()?.uppercase()?.takeIf { it.length == 2 }?.let(capitals::get)

    fun first(codes: List<String?>): LatLon? = codes.firstNotNullOfOrNull(::of)
}
