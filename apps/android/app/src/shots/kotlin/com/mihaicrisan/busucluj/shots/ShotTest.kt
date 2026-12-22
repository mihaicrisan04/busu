package com.mihaicrisan.busucluj.shots

import android.Manifest
import android.app.Activity
import android.app.Application
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import com.mihaicrisan.busucluj.data.City
import com.mihaicrisan.busucluj.data.FakeBackend
import com.mihaicrisan.busucluj.data.LiveStatusState
import com.mihaicrisan.busucluj.data.LocalLiveStatus
import com.mihaicrisan.busucluj.data.LiveStatus
import com.mihaicrisan.busucluj.data.local.FavoriteRoute
import com.mihaicrisan.busucluj.data.local.FavoriteRouteDao
import com.mihaicrisan.busucluj.data.prefs.FavoriteStationsStore
import com.mihaicrisan.busucluj.design.BusuTheme
import com.mihaicrisan.busucluj.devtools.DebugOverrides
import com.mihaicrisan.busucluj.feature.map.sheet.LocalClock
import com.mihaicrisan.busucluj.feature.whatsnew.WhatsNewStore
import com.mihaicrisan.busucluj.live.LiveNotification
import com.mihaicrisan.busucluj.plus.PlusPlan
import com.mihaicrisan.busucluj.plus.PlusPurchases
import java.io.File
import java.time.Clock
import java.time.Duration
import java.util.TimeZone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Draws the app's own screens over [ShotData] on the JVM, with the clock pinned
 * and no backend, into the folder `mise run android:shots` names. Only that task
 * compiles `src/shots`. A plain [Application] stands in for ours, which would
 * start the SDKs and the sync.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class)
class ShotTest(private val shot: Shot, private val theme: String, private val language: String, name: String) {
    private val app get() = RuntimeEnvironment.getApplication()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Before fun setUp() {
        TimeZone.setDefault(TimeZone.getTimeZone(City.zone))
        val night = if (theme == "dark") "night" else "notnight"
        RuntimeEnvironment.setQualifiers("$language-rRO-w411dp-h${shot.heightDp}dp-$night-xhdpi")
        // as on a phone where notifications are allowed, so Settings shows no warning
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        LiveNotification.createChannel(app)
        WhatsNewStore.install(app)
        DebugOverrides.update { shot.override }
    }

    /**
     * Compose's main dispatcher outlives a test while Robolectric empties the looper after each:
     * a dispatch still waiting then never runs, and no later picture would recompose or animate.
     */
    @After fun tearDown() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        DebugOverrides.reset()
        scope.cancel()
    }

    @Test fun draw() {
        val stage = ShotStage(app, scope)
        Robolectric.buildActivity(ComponentActivity::class.java).use { controller ->
            val activity = controller.setup().get()
            activity.setContent {
                CompositionLocalProvider(
                    LocalClock provides Clock.fixed(ShotData.now, City.zone),
                    LocalLiveStatus provides LiveStatusState(shot.override.forcedStatus ?: LiveStatus.RUNNING),
                ) {
                    BusuTheme { shot.content(stage) }
                }
            }
            val picture = activity.settledPicture()
            val file = File(System.getProperty("busu.shots.dir"), "${shot.name}-$theme-$language.png")
            file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** The window's picture once entrances are over and nothing moves any more. */
    private fun Activity.settledPicture(): Bitmap {
        var last: Bitmap? = null
        var stillFor = 0
        repeat(60) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100))
            Thread.sleep(10) // what loads off the main thread (DataStore, Room) runs on real time
            val picture = draw()
            stillFor = if (last?.sameAs(picture) == true) stillFor + 1 else 0
            last = picture
            if (stillFor == 5) return picture
        }
        error("${shot.name} never stopped moving")
    }

    private fun Activity.draw(): Bitmap {
        val view = window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        PixelCopy.request(window, bitmap, {}, Handler(Looper.getMainLooper()))
        shadowOf(Looper.getMainLooper()).idle()
        return bitmap
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{3}")
        fun pictures(): List<Array<Any>> {
            val screen = System.getProperty("busu.shots.screen").orEmpty()
            return shots.filter { screen.isEmpty() || it.screen == screen }.flatMap { shot ->
                listOf("light", "dark").flatMap { theme ->
                    listOf("ro", "en").map { language -> arrayOf<Any>(shot, theme, language, "${shot.name}-$theme-$language") }
                }
            }
        }
    }
}

/** What a screen needs besides its data: a repository that never reaches the network, and the favourites. */
class ShotStage(app: Application, val scope: CoroutineScope) {
    val repository = FakeBackend(scope).run {
        routeDao.rows = ShotData.lines
        runBlocking { repository.recover() }
        repository
    }
    val favorites: FavoriteRouteDao = FixedFavorites
    val favoriteStations = FavoriteStationsStore(app)
}

private object FixedFavorites : FavoriteRouteDao {
    private val rows = ShotData.favoriteLines.reversed().map {
        FavoriteRoute(routeId = it.routeId, shortName = it.shortName, routeType = it.routeType, addedAt = 0)
    }

    override fun observeAll() = flowOf(rows)
    override suspend fun all() = rows
    override suspend fun add(route: FavoriteRoute) = Unit
    override suspend fun remove(routeId: Int) = Unit
}

object NoPurchases : PlusPurchases {
    override suspend fun loadMissingProducts() = Unit
    override suspend fun purchase(activity: Activity, plan: PlusPlan) = PlusPurchases.PurchaseOutcome.CANCELLED
    override suspend fun restore() = PlusPurchases.RestoreOutcome.NOTHING_TO_RESTORE
}
