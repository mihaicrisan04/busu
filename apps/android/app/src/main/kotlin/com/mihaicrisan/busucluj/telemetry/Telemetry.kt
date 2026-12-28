package com.mihaicrisan.busucluj.telemetry

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.ActivityManager.RunningAppProcessInfo
import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.edit
import com.mihaicrisan.busucluj.BuildConfig
import com.mihaicrisan.busucluj.data.hasUsableNetwork
import com.mihaicrisan.busucluj.plus.PlusAccess
import com.mihaicrisan.busucluj.widget.WidgetCensus
import com.posthog.PersonProfiles
import com.posthog.PostHog
import com.posthog.android.PostHogAndroid
import com.posthog.android.PostHogAndroidConfig
import io.sentry.ITransaction
import io.sentry.Sentry
import io.sentry.android.core.SentryAndroid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.coroutines.cancellation.CancellationException

/**
 * Whether this is one of the devices Play tries every uploaded build on. Some
 * have Test Lab's setting; the rest only give themselves away by a model name
 * no phone has (a real OnePlus 8 Pro says IN2020, IN2021, IN2023 or IN2025).
 */
internal fun isPlayRobot(testLabSetting: String?, model: String): Boolean =
    testLabSetting == "true" || model == "OnePlus8Pro"

/**
 * Anonymous product analytics (PostHog, EU cloud) and crash + error reporting
 * (Sentry), behind the single "Share anonymous data" switch. No identify
 * calls, person profiles, screenshots or session replay: events carry a random
 * install id and nothing that links them to a person. Play's test robots
 * ([isPlayRobot]) never send anything, whatever the switch says.
 */
// holds only the application context, which lives as long as the process
@SuppressLint("StaticFieldLeak")
object Telemetry {
    private const val ENABLED_KEY = "shareUsageData"

    private lateinit var app: Context
    private lateinit var prefs: SharedPreferences
    private var onPlayRobot = false
    private val errors = ErrorReporter(
        isEnabled = { sending && Sentry.isEnabled() },
        canReachNetwork = { isVisible() && app.getSystemService(ConnectivityManager::class.java).hasUsableNetwork() },
    ) { error, context, category ->
        Sentry.captureException(error) { scope ->
            scope.setTag("context", context)
            scope.setTag("category", category.name.lowercase())
            if (category == ErrorCategory.TRANSPORT) TransportWatch.annotate(scope)
        }
    }

    /** False until the user answers the toggle on the last onboarding page, so
     *  nothing is sent before they've chosen. */
    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    /** The user's answer, onboarding's or Settings'; null until they've given one. */
    val choice: Boolean?
        get() = if (prefs.contains(ENABLED_KEY)) _enabled.value else null

    fun start(context: Context) {
        app = context.applicationContext
        prefs = app.getSharedPreferences("telemetry", Context.MODE_PRIVATE)
        _enabled.value = prefs.getBoolean(ENABLED_KEY, false)
        onPlayRobot = isPlayRobot(Settings.System.getString(app.contentResolver, "firebase.test.lab"), Build.MODEL)

        val config = PostHogAndroidConfig(BuildConfig.POSTHOG_KEY, "https://eu.i.posthog.com").apply {
            personProfiles = PersonProfiles.NEVER
            captureApplicationLifecycleEvents = true
            captureScreenViews = false
            captureDeepLinks = false
            sessionReplay = false
            surveys = false
            optOut = !sending
        }
        PostHogAndroid.setup(app, config)
        PostHog.register("environment", BuildConfig.ENVIRONMENT)
        PostHog.register("\$geoip_disable", true)

        if (sending) startSentry()
    }

    /** The Settings switch: the change itself is sent while tracking is on —
     *  after opting in, before opting out. */
    fun changeFromSettings(on: Boolean) {
        if (on) setEnabled(true)
        track(AnalyticsEvent.SettingChanged("share_usage_data", on.toString()))
        if (!on) setEnabled(false)
    }

    fun setEnabled(on: Boolean) {
        prefs.edit { putBoolean(ENABLED_KEY, on) }
        _enabled.value = on
        if (sending) {
            PostHog.optIn()
            startSentry()
        } else {
            PostHog.optOut()
            Sentry.close()
        }
    }

    /** The user's choice, overruled on Play's robots. */
    val sending: Boolean
        get() = _enabled.value && !onPlayRobot

    private fun startSentry() {
        SentryAndroid.init(app) { options ->
            options.dsn = BuildConfig.SENTRY_DSN
            options.environment = BuildConfig.ENVIRONMENT
            options.isSendDefaultPii = false
            options.isAttachScreenshot = false
            options.isAttachViewHierarchy = false
            options.tracesSampleRate = BuildConfig.TRACES_SAMPLE_RATE
        }
    }

    /** The `plus_access` super property every event carries. */
    fun registerPlusAccess(access: PlusAccess) {
        PostHog.register("plus_access", access.analyticsValue)
    }

    /** The widget census super properties, read again every time the app comes to the front. */
    fun registerWidgetCensus(census: WidgetCensus) {
        census.properties.forEach { (key, value) -> PostHog.register(key, value) }
    }

    fun track(event: AnalyticsEvent) {
        PostHog.capture(event.name, properties = event.properties)
    }

    /** A failure the user would notice (missing buses, stops, timetable), after any retries ran out. */
    fun report(error: Throwable, context: String) {
        if (error is CancellationException) return
        Log.e("Telemetry", context, error)
        errors.report(error, context)
    }

    /** [block]'s result, or null once its failure is reported under [context]; cancellation still goes through. */
    inline fun <T> attempt(context: String, block: () -> T): T? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            report(e, context)
            null
        }

    /** A read left running in the background can stall on a frozen socket, so its timeout says nothing about the backend. */
    private fun isVisible(): Boolean =
        RunningAppProcessInfo().also(ActivityManager::getMyMemoryState).importance <=
            RunningAppProcessInfo.IMPORTANCE_VISIBLE

    /** A timed operation shown in Sentry's performance view. */
    fun startTiming(name: String, operation: String): ITransaction = Sentry.startTransaction(name, operation)
}
