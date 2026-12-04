package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.GameDao
import com.example.data.model.GameItem
import com.example.data.model.GameType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Uninstalling an app launches the system confirmation dialog. The library row must stay
 * until the system reports that the package was actually removed, otherwise cancelling
 * the dialog would make the app disappear from the launcher.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LauncherViewModelUninstallTest {

    private lateinit var app: Application
    private lateinit var dao: GameDao
    private var createdViewModel: LauncherViewModel? = null

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.getSharedPreferences("nexus_launcher_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()

        val db = AppDatabase.getDatabase(app)
        dao = db.gameDao()
        runBlocking(Dispatchers.IO) { db.clearAllTables() }
    }

    @After
    fun tearDown() {
        createdViewModel?.viewModelScope?.cancel()
        createdViewModel = null
    }

    private fun awaitCondition(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(25L)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun installedApp(packageName: String = "com.example.uninstall") = GameItem(
        id = "app_$packageName",
        title = "Uninstall Test",
        type = GameType.INSTALLED_APP,
        isGame = false,
        packageName = packageName
    )

    @Test
    fun `uninstall keeps the app until the system reports package removal`() = runBlocking {
        val item = installedApp()
        withContext(Dispatchers.IO) { dao.insertGames(listOf(item)) }

        val viewModel = LauncherViewModel(app).also { createdViewModel = it }

        viewModel.deleteItem(item)
        awaitCondition { shadowOf(app).nextStartedActivity != null }

        // The system dialog is showing, so the app must still be in the library.
        val beforeConfirmation = withContext(Dispatchers.IO) { dao.getGameById(item.id) }
        assertNotNull(beforeConfirmation)
        assertFalse(beforeConfirmation!!.isDeleted)

        // The system confirms the uninstall by sending the package-removal callback.
        viewModel.handlePackageRemoved(item.packageName!!)
        awaitCondition { runBlocking(Dispatchers.IO) { dao.getGameById(item.id) } == null }

        assertNull(withContext(Dispatchers.IO) { dao.getGameById(item.id) })
    }
}
