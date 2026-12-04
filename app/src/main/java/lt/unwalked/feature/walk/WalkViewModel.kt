package lt.unwalked.feature.walk

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import lt.unwalked.domain.route.LatLon
import lt.unwalked.domain.route.RoutePreference
import lt.unwalked.domain.route.RouteShape
import lt.unwalked.domain.validation.WalkLength

data class WalkFormState(
    val kilometres: Double = WalkLength.DEFAULT_KM,
    val shape: RouteShape = RouteShape.Loop,
    val preference: RoutePreference = RoutePreference.NewCells,
) {
    val minutes: Int get() = WalkLength.minutes(kilometres)
}

data class RouteRequest(val kilometres: Double, val shape: RouteShape, val preference: RoutePreference, val destination: LatLon? = null)

class WalkViewModel(kilometres: Double = WalkLength.DEFAULT_KM) : ViewModel() {
    private val mutableState = MutableStateFlow(WalkFormState(kilometres))
    val state: StateFlow<WalkFormState> = mutableState.asStateFlow()

    fun onLength(kilometres: Double) = mutableState.update { it.copy(kilometres = WalkLength.snap(kilometres)) }

    fun onShape(shape: RouteShape) = mutableState.update { it.copy(shape = shape) }

    fun onPreference(preference: RoutePreference) = mutableState.update { it.copy(preference = preference) }

    fun request(): RouteRequest = mutableState.value.let { RouteRequest(it.kilometres, it.shape, it.preference) }
}
