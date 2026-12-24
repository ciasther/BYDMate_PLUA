package com.bydmate.app.voice

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.ResolveInfo
import androidx.test.core.app.ApplicationProvider
import com.bydmate.app.data.automation.StoreSearchAction
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class VoiceAppActionsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun launcherInfo(label: String, pkg: String) = ResolveInfo().apply {
        nonLocalizedLabel = label
        activityInfo = ActivityInfo().apply {
            packageName = pkg
            name = "$pkg.Main"
            applicationInfo = ApplicationInfo().apply { packageName = pkg }
        }
    }

    private fun install(vararg apps: Pair<String, String>): VoiceAppActions {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val pm = shadowOf(context.packageManager)
        for ((label, pkg) in apps) pm.addResolveInfoForIntent(launcher, launcherInfo(label, pkg))
        return VoiceAppActions(context)
    }

    private fun VoiceOnlineActions.Plan.run(): VoiceOnlineActions.Plan.Run {
        assertTrue(this.toString(), this is VoiceOnlineActions.Plan.Run)
        return this as VoiceOnlineActions.Plan.Run
    }

    @Test fun `an installed app is launched by its package`() {
        val plan = install("Waze" to "com.waze", "Radio" to "pkg.radio").launch("waze").run()
        assertEquals("app_launch", plan.action.kind)
        assertEquals("com.waze", JSONObject(plan.action.payload!!).getString("packageName"))
    }

    @Test fun `an unknown app is not found and nothing is guessed`() {
        val plan = install("Waze" to "com.waze").launch("netflix")
        assertTrue(plan is VoiceOnlineActions.Plan.NotFound)
        assertEquals("netflix", (plan as VoiceOnlineActions.Plan.NotFound).name)
    }

    @Test fun `a name shorter than three letters is never matched`() {
        assertTrue(install("Waze" to "com.waze", "Ab" to "pkg.ab").launch("ab") is VoiceOnlineActions.Plan.NotFound)
        assertTrue(install("Waze" to "com.waze").launch("") is VoiceOnlineActions.Plan.NotFound)
        assertTrue(install("Waze" to "com.waze").launch("  ") is VoiceOnlineActions.Plan.NotFound)
    }

    @Test fun `two apps containing the name make it not found`() {
        val actions = install("Radio Plus" to "pkg.a", "Radio Max" to "pkg.b")
        assertTrue(actions.launch("radio") is VoiceOnlineActions.Plan.NotFound)
    }

    @Test fun `a spoken alias reaches the app whose label differs`() {
        val plan = install("Google Maps" to "com.google.android.apps.maps").launch("google mapy").run()
        assertEquals("com.google.android.apps.maps", JSONObject(plan.action.payload!!).getString("packageName"))
        val waze = install("Waze" to "com.waze").launch("łejz").run()
        assertEquals("com.waze", JSONObject(waze.action.payload!!).getString("packageName"))
    }

    @Test fun `a spoken alias whose app is missing is not found`() {
        assertTrue(install("Radio" to "pkg.radio").launch("jutub") is VoiceOnlineActions.Plan.NotFound)
    }

    @Test fun `install only opens a store search with the query and a language specific failure text`() {
        val pl = install().install("waze", VoiceLanguage.PL).run()
        assertEquals(StoreSearchAction.KIND, pl.action.kind)
        assertEquals("waze", JSONObject(pl.action.payload!!).getString("query"))
        assertEquals(VoiceRefusalText.noStore(VoiceLanguage.PL), pl.failureText)
        val uk = install().install("вейз", VoiceLanguage.UK).run()
        assertEquals(VoiceRefusalText.noStore(VoiceLanguage.UK), uk.failureText)
    }

    @Test fun `install keeps quotes and braces in the query as data`() {
        val q = "a\"b}{\\"
        val plan = install().install(q, VoiceLanguage.PL).run()
        assertEquals(q, JSONObject(plan.action.payload!!).getString("query"))
    }

    // --- the car's own apps ---

    /** Every spoken name by the package it opens. */
    private val stock = mapOf(
        "com.byd.avc" to listOf("kamera", "kamera cofania", "kamera 360", "kamery", "камера", "камера заднього виду", "камера 360", "камери"),
        "com.byd.cdr" to listOf("rejestrator", "wideorejestrator", "реєстратор", "відеореєстратор"),
        "com.byd.carsettings" to listOf(
            "ustawienia auta", "ustawienia samochodu", "налаштування авто", "налаштування машини", "налаштування автомобіля",
        ),
        "com.byd.filemanager" to listOf("pliki", "menedżer plików", "файли", "файловий менеджер"),
        "com.android.chrome" to listOf("przeglądarka", "браузер"),
        "com.byd.bluetoothcall" to listOf("telefon", "połączenia", "телефон", "дзвінки"),
        "com.byd.mediacenter" to listOf("odtwarzacz", "плеєр"),
        "com.byd.drivemode" to listOf("tryby jazdy", "режими їзди"),
    )

    @Test fun `every name of a car app opens its package, and only when the car has it`() {
        for (name in stock.values.flatten()) {
            val plan = install().launch(name)
            assertEquals(name, name, (plan as? VoiceOnlineActions.Plan.NotFound)?.name)
        }
        val actions = install(*stock.keys.map { "App of ${it.substringAfterLast('.')}" to it }.toTypedArray())
        for ((pkg, names) in stock) for (name in names) {
            val action = actions.launch(name).run().action
            assertEquals(name, "app_launch" to pkg, action.kind to JSONObject(action.payload!!).getString("packageName"))
        }
    }

    @Test fun `a part of the car is never closed, by its name or its label, another app is`() {
        val actions = install(*stock.keys.map { "App of ${it.substringAfterLast('.')}" to it }.toTypedArray(), "Climate" to "com.byd.airconditioning")
        for ((pkg, names) in stock) for (name in names + "App of ${pkg.substringAfterLast('.')}") {
            val plan = actions.close(name)
            if (pkg.startsWith("com.byd.")) assertTrue("$name $plan", plan is VoiceOnlineActions.Plan.CarPart)
            else assertEquals(name, "app_close", plan.run().action.kind)
        }
        assertTrue("found by its label alone", actions.close("climate") is VoiceOnlineActions.Plan.CarPart)
    }

    @Test fun `an app of the system is never closed, the browser, the store and other apps are`() {
        val system = mapOf("dialer" to "com.android.dialer", "settings" to "com.android.settings", "screen" to "com.android.systemui")
        val others = mapOf(
            "chrome" to "com.android.chrome", "play store" to "com.android.vending",
            "waze" to "com.waze", "android auto" to "com.androidauto.player", "fan club" to "com.bydfan.app",
        )
        val actions = install(*(system + others).toList().toTypedArray())
        for ((name, pkg) in system) {
            assertTrue(name, actions.close(name) is VoiceOnlineActions.Plan.CarPart)
            assertEquals("opening is allowed", "app_launch=$pkg", actions.launch(name).run().label)
        }
        for ((name, pkg) in others) assertEquals(name, "app_close=$pkg", (actions.close(name) as? VoiceOnlineActions.Plan.Run)?.label)
    }
}
