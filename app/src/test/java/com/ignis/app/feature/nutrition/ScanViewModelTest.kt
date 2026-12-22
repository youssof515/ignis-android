package com.ignis.app.feature.nutrition

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.ignis.app.FakeAuthRepository
import com.ignis.app.FakeFoodLogScheduler
import com.ignis.app.FakeFoodLogStore
import com.ignis.app.FakeNetworkMonitor
import com.ignis.app.FakeNutritionRepository
import com.ignis.app.FakePhotoCompressor
import com.ignis.app.FakeScanRepository
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.UserProfile
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.nutrition.LogSource
import com.ignis.app.domain.nutrition.MealType
import com.ignis.app.domain.nutrition.TODAY
import com.ignis.app.domain.nutrition.food
import com.ignis.app.domain.nutrition.testClock
import com.ignis.app.domain.scan.AiConfidence
import com.ignis.app.domain.scan.ReviewChip
import com.ignis.app.domain.scan.SCAN_CONSENT_VERSION
import com.ignis.app.domain.scan.ScanError
import com.ignis.app.domain.scan.ScanException
import com.ignis.app.domain.scan.ScanResult
import com.ignis.app.domain.scan.ScannedItem
import com.ignis.app.domain.usecase.AcceptScanConsentUseCase
import com.ignis.app.domain.usecase.FoodLogUploader
import com.ignis.app.domain.usecase.GetScanConsentUseCase
import com.ignis.app.domain.usecase.GetScansLeftUseCase
import com.ignis.app.domain.usecase.LogFoodUseCase
import com.ignis.app.domain.usecase.MatchFoodUseCase
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.domain.usecase.RevokeScanConsentUseCase
import com.ignis.app.domain.usecase.ScanFoodUseCase
import com.ignis.app.domain.usecase.SearchFoodsUseCase
import com.ignis.app.feature.athlete.nutrition.scan.ScanMessages
import com.ignis.app.feature.athlete.nutrition.scan.ScanStep
import com.ignis.app.feature.athlete.nutrition.scan.ScanUiState
import com.ignis.app.feature.athlete.nutrition.scan.ScanViewModel
import com.ignis.app.feature.settings.ScanSettingsViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ScanViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val nutrition = FakeNutritionRepository()
    private val scans = FakeScanRepository()
    private val compressor = FakePhotoCompressor()
    private val network = FakeNetworkMonitor()
    private val auth = FakeAuthRepository()
    private val store = FakeFoodLogStore()
    private val hummus = food("h", "Hummus", kcal = 166.0, p = 8.0, c = 14.0, f = 10.0)
    private val pita = food("p", "Bread, pita, white", kcal = 275.0, p = 9.1, c = 55.7, f = 1.2)

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun handle() = SavedStateHandle(mapOf("date" to TODAY.toString(), "meal" to "lunch"))

    private fun vm(handle: SavedStateHandle = handle()): ScanViewModel {
        auth.state.value = AuthState.SignedIn(UserProfile("u1", UserRole.ATHLETE, "Sam", Gender.MALE))
        val uploader = FoodLogUploader(auth, nutrition, store, testClock)
        return ScanViewModel(
            handle,
            ObserveAuthStateUseCase(auth),
            GetScanConsentUseCase(scans),
            AcceptScanConsentUseCase(scans),
            GetScansLeftUseCase(scans),
            ScanFoodUseCase(compressor, scans, MatchFoodUseCase(nutrition)),
            SearchFoodsUseCase(nutrition, store, testClock),
            LogFoodUseCase(store, uploader, FakeFoodLogScheduler(), testClock),
            network,
        )
    }

    private fun twoItems() = Result.success(
        ScanResult(listOf(ScannedItem("hummus", 150.0, AiConfidence.HIGH), ScannedItem("labneh", 40.0, AiConfidence.MEDIUM)), 8),
    )

    // ------------------------------------------------------------------ consent

    @Test fun firstUseShowsTheConsentAndNotNowSendsNothing() {
        val vm = vm()
        assertEquals(ScanStep.CONSENT, vm.uiState.value.step)
        assertEquals(MealType.LUNCH, vm.uiState.value.meal)
        vm.onNotNow()
        assertTrue(vm.uiState.value.declined)
        assertTrue(scans.accepted.isEmpty())
        assertTrue(scans.scans.isEmpty())
        assertTrue(compressor.uris.isEmpty())
    }

    @Test fun acceptStoresTheConsentVersionAndShowsTheScansLeft() {
        scans.left = Result.success(4)
        val vm = vm()
        vm.onAcceptConsent()
        assertEquals(listOf(SCAN_CONSENT_VERSION), scans.accepted)
        assertEquals(ScanStep.PICK, vm.uiState.value.step)
        assertEquals(4, vm.uiState.value.scansLeft)
    }

    @Test fun consentAlreadyGivenGoesStraightToThePhoto() {
        scans.consent = Result.success(1)
        val vm = vm()
        assertEquals(ScanStep.PICK, vm.uiState.value.step)
        assertTrue(scans.accepted.isEmpty())
    }

    @Test fun consentCheckOfflineShowsAFriendlyErrorWithRetry() {
        scans.consent = Result.failure(ScanException(ScanError.NETWORK))
        val vm = vm()
        assertEquals(ScanStep.CHECKING, vm.uiState.value.step)
        assertEquals(ScanMessages.OFFLINE, vm.uiState.value.error)
        scans.consent = Result.success(1)
        vm.checkConsent()
        assertEquals(ScanStep.PICK, vm.uiState.value.step)
        assertNull(vm.uiState.value.error)
    }

    // ------------------------------------------------------------------ scan

    @Test fun scanShowsTheReviewWithMatchedFoodsAndChips() {
        scans.consent = Result.success(1)
        scans.scanResult = twoItems()
        nutrition.searchResult = Result.success(listOf(hummus))
        val vm = vm()
        vm.onPhoto("content://p/1")
        val s = vm.uiState.value
        assertEquals(ScanStep.REVIEW, s.step)
        assertEquals(8, s.scansLeft)
        assertEquals(listOf(hummus, null), s.items.map { it.food })
        assertEquals(listOf(ReviewChip.HIGH, ReviewChip.CHECK), s.items.map { it.chip })
        // labneh has no food yet: can't log until it is picked or removed
        assertFalse(s.canLog)
        assertEquals(249.0, s.totals.kcal, 0.0)
    }

    @Test fun cancelGoesBackToThePhotoStep() = runTest(dispatcher) {
        scans.consent = Result.success(1)
        scans.scanGate = CompletableDeferred()
        val vm = vm()
        vm.onPhoto("content://p/1")
        assertEquals(ScanStep.LOADING, vm.uiState.value.step)
        vm.onCancelScan()
        assertEquals(ScanStep.PICK, vm.uiState.value.step)
        scans.scanGate!!.complete(Unit)
        // the cancelled scan never turns into a review
        assertEquals(ScanStep.PICK, vm.uiState.value.step)
        assertTrue(vm.uiState.value.items.isEmpty())
    }

    @Test fun dailyLimitDisablesScanningWithItsMessage() {
        scans.consent = Result.success(1)
        scans.scanResult = Result.failure(ScanException(ScanError.DAILY_LIMIT))
        val vm = vm()
        vm.onPhoto("content://p/1")
        val s = vm.uiState.value
        assertEquals(ScanStep.PICK, s.step)
        assertEquals(0, s.scansLeft)
        assertFalse(s.canScan)
        assertEquals(ScanMessages.of(ScanError.DAILY_LIMIT), s.error)
    }

    @Test fun consentRevokedElsewhereShowsTheConsentAgain() {
        scans.consent = Result.success(1)
        scans.scanResult = Result.failure(ScanException(ScanError.CONSENT_REQUIRED))
        val vm = vm()
        vm.onPhoto("content://p/1")
        assertEquals(ScanStep.CONSENT, vm.uiState.value.step)
    }

    @Test fun eachErrorHasItsOwnFriendlyMessage() {
        for (error in listOf(ScanError.AI_BUSY, ScanError.AI_UNAVAILABLE, ScanError.TIMEOUT, ScanError.NOT_CONFIGURED, ScanError.ATHLETES_ONLY, ScanError.MALFORMED)) {
            scans.consent = Result.success(1)
            scans.scanResult = Result.failure(ScanException(error))
            val vm = vm()
            vm.onPhoto("content://p/1")
            assertEquals(ScanStep.PICK, vm.uiState.value.step)
            assertEquals(ScanMessages.of(error), vm.uiState.value.error)
            assertEquals(error, vm.uiState.value.errorKind)
        }
        assertEquals("The scanner is busy, try again in a minute", ScanMessages.of(ScanError.AI_BUSY))
        assertEquals(ScanError.entries.size, ScanError.entries.map { ScanMessages.of(it) }.toSet().size)
    }

    @Test fun offlineDisablesScanAndSendsNothing() {
        scans.consent = Result.success(1)
        network.isOnline.value = false
        val vm = vm()
        assertFalse(vm.uiState.value.canScan)
        vm.onPhoto("content://p/1")
        assertEquals(ScanStep.PICK, vm.uiState.value.step)
        assertTrue(compressor.uris.isEmpty())
        network.isOnline.value = true
        assertTrue(vm.uiState.value.canScan)
    }

    @Test fun aBackedOutCameraDoesNothing() {
        scans.consent = Result.success(1)
        val vm = vm()
        vm.onPhoto(null)
        assertEquals(ScanStep.PICK, vm.uiState.value.step)
        assertTrue(scans.scans.isEmpty())
    }

    // ------------------------------------------------------------------ review + log

    @Test fun editSwapRemoveAddThenLogAllWithSourceScan() = runTest(dispatcher) {
        scans.consent = Result.success(1)
        scans.scanResult = twoItems()
        nutrition.searchResult = Result.success(listOf(hummus))
        val vm = vm()
        vm.onPhoto("content://p/1")

        // grams
        vm.onGramsChange("scan-0", "200")
        assertEquals(200.0, vm.uiState.value.items[0].grams!!, 0.0)
        vm.onGramsChange("scan-0", "")
        assertFalse(vm.uiState.value.canLog)
        vm.onGramsChange("scan-0", "180")

        // swap the unmatched row's food by search: the chip goes away (the athlete picked it)
        nutrition.searchResult = Result.success(listOf(pita))
        vm.onOpenSwap("scan-1")
        assertEquals("scan-1", vm.uiState.value.picking)
        vm.onQueryChange("pita")
        advanceTimeBy(ScanViewModel.SEARCH_DEBOUNCE_MS + 1)
        assertEquals(listOf(pita), vm.uiState.value.results)
        vm.onPickFood(pita)
        assertNull(vm.uiState.value.picking)
        assertEquals(pita, vm.uiState.value.items[1].food)
        assertEquals(40.0, vm.uiState.value.items[1].grams!!, 0.0)
        assertNull(vm.uiState.value.items[1].chip)

        // add a row, then remove it again
        vm.onOpenAdd()
        assertEquals(ScanUiState.NEW_ROW, vm.uiState.value.picking)
        vm.onPickFood(hummus)
        assertEquals(3, vm.uiState.value.items.size)
        assertEquals(100.0, vm.uiState.value.items[2].grams!!, 0.0)
        vm.onRemove(vm.uiState.value.items[2].key)
        assertEquals(2, vm.uiState.value.items.size)

        assertTrue(vm.uiState.value.canLog)
        vm.onLog()
        assertTrue(vm.uiState.value.done)
        val logged = store.load("u1").visible()
        assertEquals(listOf("Hummus" to 180.0, "Bread, pita, white" to 40.0), logged.map { it.foodName to it.grams })
        assertTrue(logged.all { it.source == LogSource.SCAN && it.meal == MealType.LUNCH && it.eatenOn == TODAY })
        assertEquals(LogSource.SCAN, nutrition.upserts.first().source)
    }

    @Test fun nothingIsLoggedWhileARowHasNoFood() = runTest(dispatcher) {
        scans.consent = Result.success(1)
        scans.scanResult = twoItems()
        nutrition.searchResult = Result.success(listOf(hummus))
        val vm = vm()
        vm.onPhoto("content://p/1")
        vm.onLog()
        assertFalse(vm.uiState.value.done)
        assertTrue(store.load("u1").visible().isEmpty())
    }

    // ------------------------------------------------------------------ Settings toggle

    @Test fun settingsToggleRevokesAndTurningOnAsksForConsent() {
        scans.consent = Result.success(1)
        val settings = ScanSettingsViewModel(GetScanConsentUseCase(scans), AcceptScanConsentUseCase(scans), RevokeScanConsentUseCase(scans))
        settings.load()
        assertEquals(true, settings.uiState.value.enabled)
        settings.onToggle(false)
        assertEquals(1, scans.revokes)
        assertEquals(false, settings.uiState.value.enabled)
        settings.onToggle(true)
        assertTrue(settings.uiState.value.showConsent)
        assertTrue(scans.accepted.isEmpty())
        settings.onAcceptConsent()
        assertEquals(listOf(SCAN_CONSENT_VERSION), scans.accepted)
        assertEquals(true, settings.uiState.value.enabled)
        assertFalse(settings.uiState.value.showConsent)
    }

    // ------------------------------------------------------------------ camera: activity / process death

    /** What Android hands to the next ViewModel after the activity or the process was killed. */
    private fun restored(from: SavedStateHandle) = SavedStateHandle(from.keys().associateWith { from.get<Any?>(it) })

    @Test fun cameraPhotoSurvivesTheScreenBeingKilledWhileTheCameraIsOpen() {
        scans.consent = Result.success(1)
        scans.scanResult = twoItems()
        val saved = handle()
        val before = vm(saved)
        before.onCameraStarted("content://com.ignis.app.scanphotos/scan/meal_1.jpg")
        assertEquals("content://com.ignis.app.scanphotos/scan/meal_1.jpg", saved.get<String>(ScanViewModel.KEY_CAMERA_URI))

        val restoredHandle = restored(saved)
        val after = vm(restoredHandle) // a new ViewModel, as after "Don't keep activities" or process death
        after.onCameraResult(saved = true)

        assertEquals(listOf("content://com.ignis.app.scanphotos/scan/meal_1.jpg"), compressor.uris)
        assertEquals(ScanStep.REVIEW, after.uiState.value.step)
        assertEquals(2, after.uiState.value.items.size)
        assertNull(restoredHandle.get<String>(ScanViewModel.KEY_CAMERA_URI))
    }

    @Test fun cameraCancelledSendsNothingAndForgetsTheUri() {
        scans.consent = Result.success(1)
        val saved = handle()
        val vm = vm(saved)
        vm.onCameraStarted("content://x/meal_2.jpg")
        vm.onCameraResult(saved = false)
        assertTrue(compressor.uris.isEmpty())
        assertTrue(scans.scans.isEmpty())
        assertNull(saved.get<String>(ScanViewModel.KEY_CAMERA_URI))
        assertEquals(ScanStep.PICK, vm.uiState.value.step)
    }

    @Test fun theStartUpConsentCheckDoesntSendARunningScanBackToPick() = runTest(dispatcher) {
        scans.consent = Result.success(1)
        scans.scanGate = CompletableDeferred()
        val vm = vm()
        vm.onCameraStarted("content://x/meal_3.jpg")
        vm.onCameraResult(saved = true)
        assertEquals(ScanStep.LOADING, vm.uiState.value.step)
        vm.checkConsent() // what a recreated screen does at start
        assertEquals(ScanStep.LOADING, vm.uiState.value.step)
        scans.scanGate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(ScanStep.REVIEW, vm.uiState.value.step)
        vm.checkConsent()
        assertEquals(ScanStep.REVIEW, vm.uiState.value.step)
    }

    @Test fun leavingTheScreenDeletesCameraLeftoversButNotAPendingCameraPhoto() {
        scans.consent = Result.success(1)
        val gone = ViewModelStore()
        ViewModelProvider(gone, factory { vm() })[ScanViewModel::class.java]
        gone.clear()
        assertEquals(1, compressor.discarded)

        val killedWithCameraOpen = ViewModelStore()
        ViewModelProvider(killedWithCameraOpen, factory { vm() })[ScanViewModel::class.java].onCameraStarted("content://x/meal_4.jpg")
        killedWithCameraOpen.clear()
        assertEquals(1, compressor.discarded) // unchanged: the photo goes to the next ViewModel
    }

    private fun factory(make: () -> ViewModel) = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = make() as T
    }
}
