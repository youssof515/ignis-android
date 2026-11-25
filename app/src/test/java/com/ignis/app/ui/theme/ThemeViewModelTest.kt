package com.ignis.app.ui.theme

import com.ignis.app.FakeAuthRepository
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.UserProfile
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.repository.ThemeCache
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ThemeViewModelTest {

    private class FakeThemeCache(var stored: String? = null) : ThemeCache {
        override fun readBlocking(): String? = stored
        override suspend fun write(variantName: String, userId: String?) {
            stored = variantName
            storedUser = userId
        }

        override suspend fun clear() {
            stored = null
            storedUser = null
        }

        var storedUser: String? = null
    }

    private val auth = FakeAuthRepository()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun signedIn(gender: Gender?) =
        AuthState.SignedIn(UserProfile("1", UserRole.ATHLETE, "Sam", gender))

    @Test
    fun signedOut_isBlend() = runTest {
        val vm = ThemeViewModel(ObserveAuthStateUseCase(auth), FakeThemeCache())
        auth.state.value = AuthState.SignedOut
        runCurrent()
        assertEquals(IgnisVariant.BLEND, vm.variant.value)
    }

    @Test
    fun genderNull_isBlend() = runTest {
        val vm = ThemeViewModel(ObserveAuthStateUseCase(auth), FakeThemeCache())
        auth.state.value = signedIn(null)
        runCurrent()
        assertEquals(IgnisVariant.BLEND, vm.variant.value)
    }

    @Test
    fun female_isViolet_andMale_isEmber() = runTest {
        val vm = ThemeViewModel(ObserveAuthStateUseCase(auth), FakeThemeCache())
        auth.state.value = signedIn(Gender.FEMALE)
        runCurrent()
        assertEquals(IgnisVariant.VIOLET, vm.variant.value)

        auth.state.value = signedIn(Gender.MALE)
        runCurrent()
        assertEquals(IgnisVariant.EMBER, vm.variant.value)
    }

    @Test
    fun signOut_resetsToBlend() = runTest {
        val cache = FakeThemeCache()
        val vm = ThemeViewModel(ObserveAuthStateUseCase(auth), cache)
        auth.state.value = signedIn(Gender.FEMALE)
        runCurrent()
        assertEquals(IgnisVariant.VIOLET, vm.variant.value)

        auth.signOut()
        runCurrent()

        assertEquals(IgnisVariant.BLEND, vm.variant.value)
        assertEquals("cache cleared on sign-out", null, cache.stored)
        assertEquals(null, cache.storedUser)
    }

    @Test
    fun coldStart_usesTheCachedVariant_untilTheSessionIsKnown() = runTest {
        val cache = FakeThemeCache("VIOLET")
        val vm = ThemeViewModel(ObserveAuthStateUseCase(auth), cache) // auth is still Loading
        runCurrent()
        assertEquals(IgnisVariant.VIOLET, vm.variant.value) // no red/blend flash

        auth.state.value = signedIn(Gender.FEMALE)
        runCurrent()
        assertEquals(IgnisVariant.VIOLET, vm.variant.value)
    }

    @Test
    fun everyChange_isCached() = runTest {
        val cache = FakeThemeCache()
        ThemeViewModel(ObserveAuthStateUseCase(auth), cache)
        auth.state.value = signedIn(Gender.MALE)
        runCurrent()
        assertEquals("EMBER", cache.stored)
        assertEquals("cache is keyed by the account", "1", cache.storedUser)
    }

    @Test
    fun unknownCachedValue_fallsBackToBlend() = runTest {
        val vm = ThemeViewModel(ObserveAuthStateUseCase(auth), FakeThemeCache("PURPLE"))
        assertEquals(IgnisVariant.BLEND, vm.variant.value)
    }
}