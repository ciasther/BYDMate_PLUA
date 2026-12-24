package com.bydmate.app.data.automation

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.bydmate.app.cluster.ClusterMode
import com.bydmate.app.cluster.ClusterProcessState
import com.bydmate.app.cluster.ClusterProjectionManager
import com.bydmate.app.cluster.ClusterVoiceControl
import com.bydmate.app.data.local.LocalePreferences
import com.bydmate.app.data.local.entity.ActionDef
import com.bydmate.app.data.vehicle.HelperClient
import com.bydmate.app.data.vehicle.SplitTaskState
import com.bydmate.app.data.vehicle.VehicleApi
import com.bydmate.app.helper.WINDOWING_MODE_FREEFORM
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** «Закрыть приложение» (#280): a force-stop through the daemon, and every case it refuses. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class ActionDispatcherAppCloseTest {
    private val helper = mockk<HelperClient>(relaxed = true)
    private val context = mockk<Context>(relaxed = true)
    private val packageManager = mockk<PackageManager>(relaxed = true)
    private val dispatcher: ActionDispatcher

    init {
        LocalePreferences(ApplicationProvider.getApplicationContext()).setLanguage("ru")
        every { context.packageManager } returns packageManager
        every { context.packageName } returns SELF
        every { context.getSystemService(Context.NOTIFICATION_SERVICE) } returns mockk<NotificationManager>(relaxed = true)
        every { packageManager.getLaunchIntentForPackage(any()) } returns mockk<Intent>(relaxed = true)
        coEvery { helper.isAlive() } returns true
        coEvery { helper.forceStop(any()) } returns true
        dispatcher = testDispatcher(helper = helper, context = context, appStrings = com.bydmate.app.util.AppStrings(ApplicationProvider.getApplicationContext()))
    }

    private fun close(pkg: String) = ActionDef(
        command = "", displayName = "Закрыть приложение", kind = "app_close",
        payload = """{"packageName":"$pkg","appLabel":"Радио"}""",
    )

    @Test fun `a launchable app is force-stopped through the daemon`() = runBlocking {
        val r = dispatcher.dispatch(close("com.example.radio"), null)
        assertTrue(r.success)
        coVerify(exactly = 1) { helper.forceStop("com.example.radio") }
    }

    @Test fun `BYDMate itself is never closed`() = runBlocking {
        val r = dispatcher.dispatch(close(SELF), null)
        assertFalse(r.success)
        assertEquals("BYDMate не закрывает сам себя", r.reason)
        coVerify(exactly = 0) { helper.forceStop(any()) }
    }

    @Test fun `a package without a launcher entry is refused`() = runBlocking {
        every { packageManager.getLaunchIntentForPackage("com.android.systemui") } returns null
        val r = dispatcher.dispatch(close("com.android.systemui"), null)
        assertFalse(r.success)
        assertEquals("Приложение не установлено: com.android.systemui", r.reason)
        coVerify(exactly = 0) { helper.forceStop(any()) }
    }

    @Test fun `a daemon that is down refuses with the daemon wording`() = runBlocking {
        coEvery { helper.isAlive() } returns false
        val r = dispatcher.dispatch(close("com.example.radio"), null)
        assertFalse(r.success)
        assertEquals("служебный процесс перезапускается", r.reason)
        coVerify(exactly = 0) { helper.forceStop(any()) }
    }

    @Test fun `a force-stop the daemon refused is a failure`() = runBlocking {
        coEvery { helper.forceStop(any()) } returns false
        val r = dispatcher.dispatch(close("com.example.radio"), null)
        assertFalse(r.success)
        assertEquals("Не удалось закрыть приложение: com.example.radio", r.reason)
    }

    @Test fun `no app picked is refused`() = runBlocking {
        val r = dispatcher.dispatch(ActionDef("", "Закрыть приложение", "app_close", """{"packageName":""}"""), null)
        assertFalse(r.success)
        coVerify(exactly = 0) { helper.forceStop(any()) }
    }

    // --- an app that is on the cluster: the real projection manager, only the daemon is a stand-in ---

    @After fun projectionOff() {
        project(null)
        clusterPrefs().edit().clear().commit()
        ClusterProcessState.forgetJournal()
    }

    private fun clusterPrefs() = ApplicationProvider.getApplicationContext<Context>()
        .getSharedPreferences(ClusterProjectionManager.PREFS_NAME, Context.MODE_PRIVATE)

    /** Puts the manager in the state it has while [pkg] is on the cluster; null for no projection. */
    private fun project(pkg: String?) {
        fun set(name: String, value: Any?) = ClusterProjectionManager::class.java.getDeclaredField(name)
            .apply { isAccessible = true }.set(ClusterProjectionManager, value)
        set("currentMode", if (pkg == null) ClusterMode.OFF else ClusterMode.FULLSCREEN)
        set("projectedPackage", pkg)
        set("placementAttempted", pkg != null)
        set("directDisplayId", -1)
    }

    /** Closes [pkg] while [onCluster] is projected; the main thread stays free for the manager. */
    private fun closeWhileProjecting(pkg: String, onCluster: String): DispatchResult {
        clusterPrefs().edit().putBoolean(ClusterProjectionManager.KEY_AUTO_CONTAINER, false).commit()
        coEvery { helper.getTaskId(any()) } returns TASK
        coEvery { helper.getTaskState(any()) } returns SplitTaskState(TASK, WINDOWING_MODE_FREEFORM, 0, 0, 1280, 480, displayId = 2)
        coEvery { helper.setTaskWindowingMode(any(), any(), any()) } returns true
        coEvery { helper.moveTaskToDisplay(any(), any()) } returns true
        coEvery { helper.forceStop(any()) } answers { modeAtStop = ClusterProjectionManager.currentMode; true }
        val app = ApplicationProvider.getApplicationContext<Context>()
        val closing = testDispatcher(
            helper = helper, context = context, appStrings = com.bydmate.app.util.AppStrings(app),
            clusterVoiceControl = ClusterVoiceControl(app, helper, mockk(relaxed = true)),
        )
        project(onCluster)
        val result = CoroutineScope(Dispatchers.Default).async { closing.dispatch(close(pkg), null) }
        val deadline = System.currentTimeMillis() + 10_000
        while (!result.isCompleted && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        assertTrue("the close did not finish", result.isCompleted)
        return runBlocking { result.await() }
    }

    private var modeAtStop: ClusterMode? = null

    @Test fun `an app on the cluster is taken off it first and only then stopped`() {
        assertTrue(closeWhileProjecting(RADIO, onCluster = RADIO).success)
        assertEquals("the projection had ended before the stop", ClusterMode.OFF, modeAtStop)
        coVerifyOrder {
            helper.moveTaskToDisplay(TASK, 0)
            helper.forceStop(RADIO)
        }
        coVerify(exactly = 1) { helper.forceStop(any()) }
    }

    @Test fun `an app that is not on the cluster is only stopped, the projection of another goes on`() {
        assertTrue(closeWhileProjecting(RADIO, onCluster = "com.example.navi").success)
        assertEquals(ClusterMode.FULLSCREEN, modeAtStop)
        assertEquals(ClusterMode.FULLSCREEN, ClusterProjectionManager.currentMode)
        coVerify(exactly = 1) { helper.forceStop(RADIO) }
        coVerify(exactly = 0) { helper.moveTaskToDisplay(any(), any()) }
    }

    @Test fun `a refused close leaves the projection as it was`() {
        every { packageManager.getLaunchIntentForPackage("com.example.gone") } returns null
        for (pkg in listOf(SELF, "com.example.gone", "", RADIO)) {
            coEvery { helper.isAlive() } returns (pkg != RADIO)
            assertFalse(pkg, closeWhileProjecting(pkg, onCluster = pkg).success)
            assertEquals(pkg, ClusterMode.FULLSCREEN, ClusterProjectionManager.currentMode)
        }
        coVerify(exactly = 0) { helper.forceStop(any()) }
        coVerify(exactly = 0) { helper.moveTaskToDisplay(any(), any()) }
        coVerify(exactly = 0) { helper.setTaskWindowingMode(any(), any(), any()) }
    }

    private companion object {
        const val SELF = "com.bydmate.app"
        const val RADIO = "com.example.radio"
        const val TASK = 42
    }
}
