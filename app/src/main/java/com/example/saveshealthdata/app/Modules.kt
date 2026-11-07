package com.example.saveshealthdata.app

import androidx.room.Room
import com.example.saveshealthdata.features.exercises.data.RoomExerciseRepository
import com.example.saveshealthdata.features.exercises.domain.repository.ExerciseRepository
import com.example.saveshealthdata.features.exercises.domain.usecase.BuildExerciseAnalytics
import com.example.saveshealthdata.features.exercises.domain.usecase.ObserveExercise
import com.example.saveshealthdata.features.exercises.domain.usecase.ObserveExerciseSummaries
import com.example.saveshealthdata.features.exercises.presentation.ExerciseDetailsViewModel
import com.example.saveshealthdata.features.exercises.presentation.ExercisesViewModel
import com.example.saveshealthdata.features.history.data.RoomHistoryRepository
import com.example.saveshealthdata.features.history.domain.HistoryRepository
import com.example.saveshealthdata.features.history.domain.ObserveHistory
import com.example.saveshealthdata.features.history.presentation.HistoryViewModel
import com.example.saveshealthdata.features.sync.data.RoomHevySyncRepository
import com.example.saveshealthdata.features.sync.domain.HevySyncRepository
import com.example.saveshealthdata.features.sync.domain.SyncHevyWorkout
import com.example.saveshealthdata.features.sync.domain.GetLastHealthConnectSync
import com.example.saveshealthdata.features.sync.domain.DeleteLocalHevySession
import com.example.saveshealthdata.features.sync.domain.RefreshHevySession
import com.example.saveshealthdata.features.sync.domain.SyncNewHevyWorkouts
import com.example.saveshealthdata.features.sync.presentation.SyncViewModel
import com.example.saveshealthdata.core.database.AppDatabase
import com.example.saveshealthdata.features.legacyimport.data.CsvHistoricalFileRepository
import com.example.saveshealthdata.features.legacyimport.data.HistoricalCsvParser
import com.example.saveshealthdata.features.legacyimport.data.RoomHistoricalImportRepository
import com.example.saveshealthdata.features.legacyimport.domain.HistoricalFileRepository
import com.example.saveshealthdata.features.legacyimport.domain.HistoricalImportRepository
import com.example.saveshealthdata.features.legacyimport.domain.PreviewHistoricalImport
import com.example.saveshealthdata.features.legacyimport.domain.ImportHistoricalData
import com.example.saveshealthdata.features.legacyimport.domain.CheckHistoricalImport
import com.example.saveshealthdata.features.legacyimport.presentation.HistoricalImportViewModel
import com.example.saveshealthdata.core.files.DocumentWriter
import com.example.saveshealthdata.core.health.HealthConnection
import com.example.saveshealthdata.core.health.HealthConnectProvider
import com.example.saveshealthdata.core.network.HttpDocumentClient
import com.example.saveshealthdata.core.network.OkHttpDocumentClient
import com.example.saveshealthdata.features.workouts.data.HealthConnectWorkoutRepository
import com.example.saveshealthdata.features.workouts.data.HevyWorkoutDetailsRepository
import com.example.saveshealthdata.features.workouts.data.WorkoutJsonEncoder
import com.example.saveshealthdata.features.workouts.data.api.HealthConnectWorkoutApi
import com.example.saveshealthdata.features.workouts.data.api.HevyWorkoutPageApi
import com.example.saveshealthdata.features.workouts.data.api.WorkoutApi
import com.example.saveshealthdata.features.workouts.data.hevy.HevyPageInspector
import com.example.saveshealthdata.features.workouts.data.hevy.HevyWorkoutPageParser
import com.example.saveshealthdata.features.workouts.domain.repository.WorkoutDetailsRepository
import com.example.saveshealthdata.features.workouts.domain.repository.WorkoutRepository
import com.example.saveshealthdata.features.workouts.domain.usecase.ExportWorkouts
import com.example.saveshealthdata.features.workouts.domain.usecase.ExtractWorkoutUrl
import com.example.saveshealthdata.features.workouts.domain.usecase.GetWorkout
import com.example.saveshealthdata.features.workouts.domain.usecase.ListHevyWorkouts
import com.example.saveshealthdata.features.workouts.domain.usecase.LoadWorkoutDetails
import com.example.saveshealthdata.features.workouts.presentation.WorkoutsViewModel
import java.time.Clock
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.bind
import org.koin.dsl.module

val dataModule = module {
    single { Clock.systemDefaultZone() }
    single {
        Room.databaseBuilder(androidContext(), AppDatabase::class.java, "training.db")
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3)
            .build()
    }
    single { get<AppDatabase>().trainingDao() }
    singleOf(::RoomExerciseRepository) bind ExerciseRepository::class
    singleOf(::RoomHistoryRepository) bind HistoryRepository::class
    singleOf(::HistoricalCsvParser)
    singleOf(::CsvHistoricalFileRepository) bind HistoricalFileRepository::class
    singleOf(::RoomHistoricalImportRepository) bind HistoricalImportRepository::class
    singleOf(::RoomHevySyncRepository) bind HevySyncRepository::class
    singleOf(::HealthConnectProvider) bind HealthConnection::class
    singleOf(::HealthConnectWorkoutApi) bind WorkoutApi::class
    single { WorkoutJsonEncoder() }
    singleOf(::HealthConnectWorkoutRepository) bind WorkoutRepository::class
    single<HttpDocumentClient> { OkHttpDocumentClient() }
    singleOf(::HevyWorkoutPageApi)
    singleOf(::HevyPageInspector)
    singleOf(::HevyWorkoutPageParser)
    singleOf(::HevyWorkoutDetailsRepository) bind WorkoutDetailsRepository::class
    single { DocumentWriter(androidContext().contentResolver) }
}

val domainModule = module {
    factoryOf(::PreviewHistoricalImport)
    factoryOf(::ImportHistoricalData)
    factoryOf(::CheckHistoricalImport)
    factoryOf(::SyncHevyWorkout)
    factoryOf(::SyncNewHevyWorkouts)
    factoryOf(::GetLastHealthConnectSync)
    factoryOf(::RefreshHevySession)
    factoryOf(::DeleteLocalHevySession)
    factoryOf(::ObserveExerciseSummaries)
    factoryOf(::ObserveExercise)
    factoryOf(::BuildExerciseAnalytics)
    factoryOf(::ObserveHistory)
    factoryOf(::ExtractWorkoutUrl)
    factoryOf(::ListHevyWorkouts)
    factoryOf(::GetWorkout)
    factoryOf(::ExportWorkouts)
    factoryOf(::LoadWorkoutDetails)
}

val presentationModule = module {
    viewModelOf(::HistoricalImportViewModel)
    viewModelOf(::SyncViewModel)
    viewModelOf(::WorkoutsViewModel)
    viewModelOf(::ExercisesViewModel)
    viewModelOf(::ExerciseDetailsViewModel)
    viewModelOf(::HistoryViewModel)
}
