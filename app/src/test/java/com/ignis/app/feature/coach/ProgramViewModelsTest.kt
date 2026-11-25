package com.ignis.app.feature.coach

import androidx.lifecycle.SavedStateHandle
import com.ignis.app.FakeAuthRepository
import com.ignis.app.FakeCoachingRepository
import com.ignis.app.FakeProgramRepository
import com.ignis.app.FakeProgramRepository.Companion.exercise
import com.ignis.app.data.exercise.CachedExercises
import com.ignis.app.data.exercise.ExerciseCache
import com.ignis.app.data.exercise.ExerciseDto
import com.ignis.app.data.exercise.ExerciseMediaRepository
import com.ignis.app.data.exercise.ExerciseRemoteSource
import com.ignis.app.data.exercise.ExerciseRepository
import com.ignis.app.domain.model.AuthState
import com.ignis.app.domain.model.ExerciseGroup
import com.ignis.app.domain.model.Gender
import com.ignis.app.domain.model.LinkedPerson
import com.ignis.app.domain.model.Program
import com.ignis.app.domain.model.ProgramDay
import com.ignis.app.domain.model.ProgramExercise
import com.ignis.app.domain.model.UserProfile
import com.ignis.app.domain.model.UserRole
import com.ignis.app.domain.usecase.ArchiveProgramUseCase
import com.ignis.app.domain.usecase.AssignProgramUseCase
import com.ignis.app.domain.usecase.DuplicateProgramUseCase
import com.ignis.app.domain.usecase.GetMyActiveAssignmentsUseCase
import com.ignis.app.domain.usecase.GetMyAthletesUseCase
import com.ignis.app.domain.usecase.GetMyProgramsUseCase
import com.ignis.app.domain.usecase.GetProgramUseCase
import com.ignis.app.domain.usecase.ObserveAuthStateUseCase
import com.ignis.app.domain.usecase.ProgramField
import com.ignis.app.domain.usecase.ProgramVolumePreviewUseCase
import com.ignis.app.domain.usecase.SaveProgramUseCase
import com.ignis.app.domain.usecase.ValidateProgramUseCase
import com.ignis.app.feature.coach.training.ProgramEditorViewModel
import com.ignis.app.feature.coach.training.ProgramsListViewModel
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProgramViewModelsTest {

    private val programs = FakeProgramRepository()
    private val auth = FakeAuthRepository()
    private val clock = Clock.fixed(Instant.parse("2026-11-25T10:00:00Z"), ZoneOffset.UTC)

    private val bench = exercise("barbell_bench_press")
    private val fly = exercise("cable_fly")
    private val curl = exercise("dumbbell_curl", ExerciseGroup.BICEPS, mapOf("biceps_short" to 3))

    private val noRemote = object : ExerciseRemoteSource {
        override suspend fun fetchAll(): List<ExerciseDto> = emptyList()
    }
    private val noCache = object : ExerciseCache {
        override suspend fun read(): CachedExercises? = null
        override suspend fun write(json: String, savedAtMillis: Long) = Unit
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        auth.state.value = AuthState.SignedIn(UserProfile("c1", UserRole.COACH, "Alex Coach", Gender.MALE))
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun editor(programId: String? = null) = ProgramEditorViewModel(
        SavedStateHandle(if (programId != null) mapOf("programId" to programId) else emptyMap()),
        GetProgramUseCase(programs),
        SaveProgramUseCase(programs, ValidateProgramUseCase()),
        ValidateProgramUseCase(),
        ProgramVolumePreviewUseCase(),
        ExerciseRepository(noRemote, noCache, clock),
        ExerciseMediaRepository { emptyMap() },
        ObserveAuthStateUseCase(auth),
    )

    private fun names(vm: ProgramEditorViewModel) = vm.uiState.value.day!!.exercises.map { it.exercise.slug }

    // ------------------------------------------------ editor

    @Test
    fun newProgram_startsWithOneEmptyDay_andNoUnsavedChanges() {
        val vm = editor()
        assertEquals(1, vm.uiState.value.program.days.size)
        assertFalse(vm.uiState.value.hasUnsavedChanges)
        assertEquals(Gender.MALE, vm.uiState.value.gender)
    }

    @Test
    fun addRemoveAndReorderExercises() {
        val vm = editor()
        vm.onExercisePicked(bench)
        vm.onExercisePicked(fly)
        vm.onExercisePicked(curl)
        assertEquals(listOf("barbell_bench_press", "cable_fly", "dumbbell_curl"), names(vm))

        vm.onMoveExercise(2, up = true)
        assertEquals(listOf("barbell_bench_press", "dumbbell_curl", "cable_fly"), names(vm))
        vm.onMoveExercise(0, up = false)
        assertEquals(listOf("dumbbell_curl", "barbell_bench_press", "cable_fly"), names(vm))
        vm.onMoveExercise(0, up = true) // already first: nothing happens
        assertEquals(listOf("dumbbell_curl", "barbell_bench_press", "cable_fly"), names(vm))

        vm.onRemoveExercise(1)
        assertEquals(listOf("dumbbell_curl", "cable_fly"), names(vm))
        assertTrue(vm.uiState.value.hasUnsavedChanges)
    }

    @Test
    fun addAndRemoveDays_renumbers_andStopsAt7() {
        val vm = editor()
        repeat(10) { vm.onAddDay() }
        assertEquals(7, vm.uiState.value.program.days.size)
        assertEquals(6, vm.uiState.value.selectedDay)
        assertFalse(vm.uiState.value.canAddDay)

        vm.onRemoveDayRequest(2)
        assertEquals(2, vm.uiState.value.confirmRemoveDay)
        vm.onRemoveDayConfirmed()
        assertEquals(6, vm.uiState.value.program.days.size)
        assertEquals((1..6).toList(), vm.uiState.value.program.days.map { it.dayIndex })
        assertNull(vm.uiState.value.confirmRemoveDay)
    }

    @Test
    fun editSheet_appliesValues_andRejectsBadOnes() {
        val vm = editor()
        vm.onExercisePicked(bench)
        vm.onEditExercise(0)
        val draft = vm.uiState.value.editDraft!!
        vm.onDraftChange(draft.copy(repsMin = "12", repsMax = "8"))
        vm.onDraftDone()
        assertNotNull(vm.uiState.value.editDraft!!.error) // min > max: sheet stays open

        vm.onDraftChange(draft.copy(sets = "4", repsMin = "6", repsMax = "8", rest = "120", rpe = "8.5"))
        vm.onDraftDone()
        assertNull(vm.uiState.value.editDraft)
        assertEquals("4 × 6–8 · 120 s · RPE 8.5", vm.uiState.value.day!!.exercises.single().summary)
    }

    @Test
    fun save_validatesFirst_thenSaves_andClearsTheUnsavedFlag() {
        val vm = editor()
        vm.onSave()
        assertEquals(0, programs.saveCalls)
        assertTrue(vm.uiState.value.errors.any { it.field == ProgramField.NAME })
        assertTrue(vm.uiState.value.errors.any { it.field == ProgramField.DAY_EXERCISES })

        vm.onNameChange("Push Pull Legs")
        vm.onExercisePicked(bench)
        assertTrue(vm.uiState.value.errors.isEmpty()) // live errors follow the edits after a failed save
        vm.onSave()
        assertEquals(1, programs.saveCalls)
        assertNotNull(vm.uiState.value.program.id)
        assertFalse(vm.uiState.value.hasUnsavedChanges)
    }

    @Test
    fun back_withUnsavedChanges_asks_andWithoutLeaves() {
        val vm = editor()
        vm.onBackRequest()
        assertTrue(vm.uiState.value.exit)

        val vm2 = editor()
        vm2.onNameChange("x")
        vm2.onBackRequest()
        assertTrue(vm2.uiState.value.showDiscard)
        assertFalse(vm2.uiState.value.exit)
        vm2.onDiscardConfirmed()
        assertTrue(vm2.uiState.value.exit)
    }

    @Test
    fun existingProgram_loadsInOrder() = runTest {
        programs.save(Program(name = "PPL", days = listOf(ProgramDay(dayIndex = 1, exercises = listOf(ProgramExercise(exercise = fly), ProgramExercise(exercise = bench))))))
        val vm = editor("p1")
        assertEquals("PPL", vm.uiState.value.program.name)
        assertEquals(listOf("cable_fly", "barbell_bench_press"), names(vm))
        assertFalse(vm.uiState.value.hasUnsavedChanges)
    }

    // ------------------------------------------------ list + assign

    private fun list(coaching: FakeCoachingRepository = FakeCoachingRepository()) = ProgramsListViewModel(
        GetMyProgramsUseCase(programs),
        GetMyActiveAssignmentsUseCase(programs),
        DuplicateProgramUseCase(programs),
        ArchiveProgramUseCase(programs),
        AssignProgramUseCase(programs),
        GetMyAthletesUseCase(coaching),
        clock,
    )

    @Test
    fun assign_warnsWhenItReplaces_andKeepsOneActive() = runTest {
        val a = programs.save(Program(name = "A")).getOrThrow()
        val b = programs.save(Program(name = "B")).getOrThrow()
        val coaching = FakeCoachingRepository().apply { athletes = Result.success(listOf(LinkedPerson("ath1", "Sam", ""))) }
        val vm = list(coaching)
        vm.onScreenShown()

        vm.onAssignClick(a)
        assertEquals(LocalDate.of(2026, 11, 25), vm.uiState.value.assignSheet!!.startDate)
        vm.onAthleteSelected("ath1")
        assertNull(vm.uiState.value.assignSheet!!.replacesProgramName)
        vm.onConfirmAssign()
        assertEquals("Assigned to Sam", vm.uiState.value.message)
        assertEquals(1, vm.uiState.value.assignedCount(a.id))

        vm.onAssignClick(b)
        vm.onAthleteSelected("ath1")
        assertEquals("A", vm.uiState.value.assignSheet!!.replacesProgramName)
        vm.onConfirmAssign()
        assertEquals(0, vm.uiState.value.assignedCount(a.id))
        assertEquals(1, vm.uiState.value.assignedCount(b.id))
        assertEquals(1, programs.assignments.count { it.status == com.ignis.app.domain.model.AssignmentStatus.ACTIVE })
    }

    @Test
    fun duplicate_andArchive() = runTest {
        val a = programs.save(Program(name = "PPL")).getOrThrow()
        val vm = list()
        vm.onScreenShown()
        vm.onDuplicate(a)
        assertEquals(listOf("PPL", "PPL (copy)"), vm.uiState.value.visible.map { it.name })
        vm.onArchive(a)
        assertEquals(listOf("PPL (copy)"), vm.uiState.value.visible.map { it.name })
        vm.onToggleArchived()
        assertEquals(listOf("PPL"), vm.uiState.value.visible.map { it.name })
    }
}
