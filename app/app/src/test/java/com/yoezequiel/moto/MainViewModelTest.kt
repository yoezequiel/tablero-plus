package com.yoezequiel.moto

import com.yoezequiel.moto.ui.BikeController
import com.yoezequiel.moto.ui.MainViewModel
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val prefs = FakePreferences()
    private val store = BikeStore()
    private val calls = ArrayList<String>()
    private val controller = object : BikeController {
        override fun connect() { calls.add("connect") }
        override fun disconnect() { calls.add("disconnect") }
    }

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = MainViewModel(prefs, store, controller, dispatcher, dispatcher)

    /** El estado solo se calcula mientras alguien lo observa. */
    private fun TestScope.observed(): MainViewModel =
        viewModel().also { vm -> backgroundScope.launch(dispatcher) { vm.state.collect {} } }

    @Test fun stateFollowsTheBikeAndWhatIsSaved() = runTest(dispatcher) {
        prefs.edit().putString("odometer", "11602.6").putString("mode2", "Sport").apply()
        val vm = observed()
        assertEquals(11602.6, vm.state.value.odometer!!, 0.001)

        store.update { copy(connected = true, telemetry = Telemetry(speed = 42, rideMode = 2)) }
        assertTrue(vm.state.value.connected)
        assertEquals(42, vm.state.value.telemetry.speed)
        assertEquals("Sport", vm.state.value.rideMode)
    }

    @Test fun fuelCorrectionLastsWhileTheBikeSendsTheSameValue() = runTest(dispatcher) {
        val vm = observed()
        store.update { copy(telemetry = Telemetry(fuelBars = 7)) }
        vm.edit { putInt("fixRaw", 7).putInt("fixBars", 6) }
        assertEquals(6, vm.state.value.fuelBars)

        store.update { copy(telemetry = Telemetry(fuelBars = 5)) }
        assertEquals(5, vm.state.value.fuelBars)
    }

    @Test fun refillsAreSavedAndRemoved() = runTest(dispatcher) {
        val vm = observed()
        vm.addRefill(Refill(System.currentTimeMillis(), 100.0, 8.0, 9000.0, true))
        assertEquals(1, vm.state.value.stored.refills.size)
        assertEquals(9000.0, vm.state.value.stored.spentThisMonth, 0.001)

        vm.removeLastRefill()
        assertTrue(vm.state.value.stored.refills.isEmpty())
    }

    @Test fun connectionRequestsGoToTheController() = runTest(dispatcher) {
        val vm = viewModel()
        vm.connect()
        vm.disconnect()
        vm.chooseBike("00:11:22:33:44:55")
        assertEquals(listOf("connect", "disconnect", "connect"), calls)
        assertEquals("00:11:22:33:44:55", prefs.getString("address", null))
    }

    @Test fun exportedDataCanBeImportedBack() = runTest(dispatcher) {
        val vm = observed()
        prefs.edit().putString("rider", "Piloto").apply()
        val file = ByteArrayOutputStream()
        vm.export { file }
        prefs.edit().putString("rider", "Otro").apply()

        vm.readBackup({ ByteArrayInputStream(file.toByteArray()) }) { vm.restore(it) }
        assertEquals("Piloto", prefs.getString("rider", null))
    }

    @Test fun aWrongFileChangesNothing() = runTest(dispatcher) {
        val vm = viewModel()
        prefs.edit().putString("rider", "Piloto").apply()
        var read: Map<String, Any>? = null
        vm.readBackup({ ByteArrayInputStream("hola".toByteArray()) }) { read = it }
        assertNull(read)
        assertEquals("Piloto", prefs.getString("rider", null))
        assertTrue(vm.messages.first().startsWith("No se pudo"))
    }
}
