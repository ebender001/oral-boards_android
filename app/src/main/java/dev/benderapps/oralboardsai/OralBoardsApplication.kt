package dev.benderapps.oralboardsai

import android.app.Application
import dev.benderapps.oralboardsai.billing.PaywallGateManager
import dev.benderapps.oralboardsai.billing.SubscriptionManager
import dev.benderapps.oralboardsai.speech.EarconMuter
import dev.benderapps.oralboardsai.data.AppPreferences
import dev.benderapps.oralboardsai.data.ExaminerTTSService
import dev.benderapps.oralboardsai.data.OralExamService
import dev.benderapps.oralboardsai.data.ParseBackend
import dev.benderapps.oralboardsai.data.PerformanceStore
import dev.benderapps.oralboardsai.data.ProgramExamService
import dev.benderapps.oralboardsai.data.ProgramSession
import dev.benderapps.oralboardsai.data.ProgramTokenStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Hand-rolled dependency container; the app is small enough not to need a DI framework. */
class AppContainer(application: Application) {
    /** For work that must outlive the screen that started it. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val preferences = AppPreferences(application)
    val examService = OralExamService(preferences)
    val programSession = ProgramSession(ProgramTokenStore(application))
    val programExamService = ProgramExamService(programSession, preferences)
    val ttsService = ExaminerTTSService()
    val performanceStore = PerformanceStore(application)
    val subscriptionManager = SubscriptionManager(application)
    val paywallGateManager = PaywallGateManager(preferences, subscriptionManager)
}

class OralBoardsApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()

        // Parse configuration is injected from local.properties at build time, so
        // fail fast if that wiring is missing.
        check(ParseBackend.Consumer.isConfigured && ParseBackend.Program.isConfigured) {
            "Missing Parse configuration. Fill in every key from local.properties.template " +
                "in local.properties."
        }

        // Undo any dictation mute left behind if the app was killed mid-dictation.
        EarconMuter(this).restore()

        container = AppContainer(this)
        container.subscriptionManager.start()

        container.scope.launch {
            container.performanceStore.load()
        }
        // Does nothing for individual users, who have no program token.
        container.scope.launch {
            container.programSession.refresh()
        }
        // Pre-warm Render for the slow start of the first case.
        container.scope.launch(Dispatchers.IO) {
            container.ttsService.warmUp()
        }
    }
}

val android.content.Context.appContainer: AppContainer
    get() = (applicationContext as OralBoardsApplication).container
