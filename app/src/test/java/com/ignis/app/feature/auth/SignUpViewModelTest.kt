package com.ignis.app.feature.auth

import androidx.lifecycle.SavedStateHandle
import com.ignis.app.FakeAuthRepository
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.usecase.SignUpUseCase
import com.ignis.app.domain.usecase.ValidateSignUpUseCase
import com.ignis.app.feature.auth.signup.SignUpViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SignUpViewModelTest {

    private val repo = FakeAuthRepository()

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(role: String = "COACH") = SignUpViewModel(
        SavedStateHandle(mapOf("role" to role)),
        SignUpUseCase(repo),
        ValidateSignUpUseCase(),
    )

    @Test
    fun preselectedRole_comesFromRoute() = runTest {
        assertEquals(UserRole.COACH, viewModel("COACH").uiState.value.role)
        assertEquals(UserRole.ATHLETE, viewModel("ATHLETE").uiState.value.role)
    }

    @Test
    fun invalidForm_doesNotCallRepository() = runTest {
        val vm = viewModel()
        vm.onEmailChange("not-an-email")
        vm.onPasswordChange("short")

        vm.onCreateAccountClick()

        assertEquals(0, repo.signUpCalls)
        assertNotNull(vm.uiState.value.nameError)
        assertNotNull(vm.uiState.value.emailError)
        assertNotNull(vm.uiState.value.passwordError)
    }

    @Test
    fun validForm_callsRepositoryWithTrimmedValues() = runTest {
        val vm = viewModel("ATHLETE")
        vm.onFullNameChange("  Sam Athlete ")
        vm.onEmailChange(" sam@ignis.app ")
        vm.onPasswordChange("Strong123")
        vm.onConfirmPasswordChange("Strong123")
        vm.onRoleSelected(UserRole.COACH)
        vm.onGenderSelected(Gender.FEMALE)

        vm.onCreateAccountClick()

        assertEquals(1, repo.signUpCalls)
        // the gender goes to the account (as sign-up metadata "gender")
        assertEquals(listOf<Any>("Sam Athlete", "sam@ignis.app", "Strong123", UserRole.COACH, Gender.FEMALE), repo.lastSignUp)
    }

    @Test
    fun genderIsRequired_andBlocksTheRepository() = runTest {
        val vm = viewModel()
        vm.onFullNameChange("Sam Athlete")
        vm.onEmailChange("sam@ignis.app")
        vm.onPasswordChange("Strong123")
        vm.onConfirmPasswordChange("Strong123")

        vm.onCreateAccountClick()

        assertEquals(0, repo.signUpCalls)
        assertEquals("Choose male or female", vm.uiState.value.genderError)
    }

    @Test
    fun tappingTheSelectedGenderAgain_unselectsIt() = runTest {
        val vm = viewModel()
        vm.onGenderSelected(Gender.MALE)
        assertEquals(Gender.MALE, vm.uiState.value.gender)
        vm.onGenderSelected(Gender.FEMALE)
        assertEquals(Gender.FEMALE, vm.uiState.value.gender)
        vm.onGenderSelected(Gender.FEMALE)
        assertEquals(null, vm.uiState.value.gender)
    }
}
