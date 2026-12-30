package com.riccardorestagno.lastdone.update

import android.app.Application
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.riccardorestagno.lastdone.app
import com.riccardorestagno.lastdone.context
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** Against a server that answers as GitHub does. Android's installer is a stand-in, so what it does with the file is not tested here. */
@RunWith(AndroidJUnit4::class)
class UpdatesTest {
    private val asked = mutableListOf<String>()
    private var latest: String? = "1.3.0"
    private var app = ByteArray(200_000) { it.toByte() }
    private var isCutShort = false
    private var repository = "releases"
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val installer = context.packageManager.packageInstaller
    private val folder = File(context.noBackupFilesDir, "updates")

    private val updates by lazy { Updates(context, "http://127.0.0.1:${server.address.port}/releases").also { context.app.updates = it } }

    @Before
    fun start() {
        installed("1.2.9")
        shadowOf(context.packageManager).setCanRequestPackageInstalls(true)
        file(context.packageName)
        server.createContext("/") { call ->
            asked += "${call.requestMethod} ${call.requestURI}"
            when (val path = call.requestURI.path) {
                "/$repository/latest" -> {
                    call.responseHeaders["Location"] = "/$repository" + latest?.let { "/tag/v$it" }.orEmpty()
                    call.sendResponseHeaders(302, -1)
                }
                "/releases/latest" -> {
                    call.responseHeaders["Location"] = "/$repository/latest"
                    call.sendResponseHeaders(301, -1)
                }
                "/releases" -> call.sendResponseHeaders(200, -1)
                "/releases/download/v$latest/last-done-$latest.apk" -> {
                    call.responseHeaders["Location"] = "/files/$latest"
                    call.sendResponseHeaders(302, -1)
                }
                "/files/$latest" -> {
                    val start = call.requestHeaders.getFirst("Range")!!.removeSurrounding("bytes=", "-").toInt()
                    asked += "from $start"
                    call.sendResponseHeaders(206, app.size.toLong() - start)
                    call.responseBody.write(app, start, if (isCutShort) app.size / 2 else app.size - start)
                }
                else -> call.sendResponseHeaders(404, -1).also { asked += "unknown: $path" }
            }
            call.close()
        }
        server.start()
    }

    @After
    fun stop() = server.stop(0)

    private fun installed(version: String) {
        shadowOf(context.packageManager).getInternalMutablePackageInfo(context.packageName).versionName = version
    }

    /** What Android reads in the file that comes. */
    private fun file(packageName: String, version: String = "1.3.0") =
        shadowOf(context.packageManager).setPackageArchiveInfo(File(folder, "$version.part").path, PackageInfo().also { it.packageName = packageName })

    private fun look() = runBlocking { updates.look() }

    private fun install(isAsked: Boolean) = runBlocking { updates.install(isAsked) }

    private fun answer(status: Int, question: Intent? = null, session: Int = sessions().last()) = updates.onAnswer(
        Intent().putExtra(PackageInstaller.EXTRA_STATUS, status).putExtra(Intent.EXTRA_INTENT, question)
            .putExtra(UpdateReceiver.VERSION, "1.3.0").putExtra(UpdateReceiver.SESSION, session),
    )

    private fun sessions() = installer.mySessions.map { it.sessionId }

    @Test
    fun `versions are read and compared as numbers`() {
        assertEquals(Version(1, 10, 0), Version.of("1.10.0"))
        assertTrue(Version(1, 10, 0) > Version(1, 9, 9))
        assertTrue(Version(2, 0, 0) > Version(1, 10, 9))
        for (wrong in listOf("", "1.2", "v1.2.3", "1.2.3-beta", "1.2.3/../x", "99999.0.0")) assertNull(wrong, Version.of(wrong))
    }

    @Test
    fun `a newer version is downloaded once`() {
        repeat(2) { look() }
        assertEquals(Update(Version(1, 3, 0)), updates.ready.value)
        assertTrue(File(folder, "1.3.0.apk").readBytes().contentEquals(app))
        assertEquals(1, asked.count { "/files/" in it })

        val afterRestart = Updates(context, "http://127.0.0.1:1")
        runBlocking { afterRestart.look() }
        assertEquals("it is still there without a connection", Update(Version(1, 3, 0)), afterRestart.ready.value)
    }

    @Test
    fun `nothing comes when this is the latest, there is no release, or it is a build from a computer`() {
        for ((mine, theirs) in listOf("1.3.0" to "1.3.0", "1.4.0" to "1.3.0", "1.2.9" to null, "0.0.0" to "1.3.0")) {
            installed(mine)
            latest = theirs
            runBlocking { Updates(context, "http://127.0.0.1:${server.address.port}/releases").run { look(); assertNull("$mine $theirs", ready.value) } }
        }
        assertFalse(asked.any { "download" in it })
    }

    @Test
    fun `turned off, it asks nothing`() {
        look()
        updates.isOn = false
        assertNull(updates.ready.value)
        asked.clear()
        look()
        assertEquals(emptyList<String>(), asked)
        assertFalse("nor keeps the file", folder.exists())
    }

    @Test
    fun `half a file is no update, and the rest comes the next time`() {
        isCutShort = true
        look()
        assertNull(updates.ready.value)
        val half = File(folder, "1.3.0.part").length()
        isCutShort = false
        look()
        assertEquals(Version(1, 3, 0), updates.ready.value?.version)
        assertEquals(listOf("from 0", "from $half"), asked.filter { it.startsWith("from") })
        assertTrue(File(folder, "1.3.0.apk").readBytes().contentEquals(app))
    }

    @Test
    fun `another app is never installed, and not downloaded again`() {
        file("com.example.other")
        repeat(2) { look() }
        assertNull(updates.ready.value)
        assertEquals(1, asked.count { "/files/" in it })
        assertEquals(Version(1, 3, 0), updates.refused)
    }

    @Test
    fun `a file of an older update goes`() {
        look()
        latest = "1.4.0"
        file(context.packageName, "1.4.0")
        isCutShort = true
        look()
        assertEquals("the older one stays until then", Update(Version(1, 3, 0)), updates.ready.value)
        assertTrue(File(folder, "1.3.0.apk").exists())
        isCutShort = false
        look()
        assertEquals(Update(Version(1, 4, 0)), updates.ready.value)
        assertEquals(listOf("1.4.0.apk"), folder.list()!!.toList())
        installed("1.4.0")
        runBlocking { Updates(context, "http://127.0.0.1:${server.address.port}/releases").look() }
        assertFalse(folder.exists())
    }

    @Test
    fun `the repository can get another name`() {
        repository = "new-name/releases"
        look()
        assertEquals(Version(1, 3, 0), updates.ready.value?.version)
    }

    /** Such phones and firewalls answer with a SecurityException. A wrong address stands in for it here: neither is an IOException. */
    @Test
    fun `an error that isn't about the connection doesn't close the app`() {
        val blocked = Updates(context, "file:/releases")
        runBlocking { blocked.look() }
        assertNull(blocked.ready.value)
    }

    @Test
    fun `someone who comes back stops an update that goes on by itself`() {
        look()
        install(isAsked = false)
        val first = sessions().single()
        updates.onOpen()
        assertEquals("nothing closes the app", emptyList<Int>(), sessions())
        answer(PackageInstaller.STATUS_FAILURE_ABORTED, session = first)
        install(isAsked = false)
        assertEquals("nor while they look", emptyList<Int>(), sessions())
        updates.onLeave()
        install(isAsked = false)
        assertEquals("but it is not taken for a no", 1, sessions().size)
    }

    @Test
    fun `by itself it installs only what Android lets it, while nobody looks`() {
        install(isAsked = false)
        assertEquals("nothing is ready", emptyList<Int>(), sessions())

        look()
        shadowOf(context.packageManager).setCanRequestPackageInstalls(false)
        install(isAsked = false)
        assertEquals("not allowed yet", emptyList<Int>(), sessions())

        shadowOf(context.packageManager).setCanRequestPackageInstalls(true)
        install(isAsked = false)
        assertEquals(1, sessions().size)
    }

    @Test
    fun `a question of Android waits for a tap`() {
        look()
        install(isAsked = false)
        answer(PackageInstaller.STATUS_PENDING_USER_ACTION, question = Intent("question"))
        assertNull(shadowOf(context as Application).nextStartedActivity)
        assertEquals("the try is gone", emptyList<Int>(), sessions())
        assertEquals("the update is still offered", Update(Version(1, 3, 0)), updates.ready.value)

        install(isAsked = false)
        assertEquals("not tried again by itself", emptyList<Int>(), sessions())

        updates.onOpen()
        install(isAsked = true)
        assertTrue(updates.ready.value!!.isInstalling)
        answer(PackageInstaller.STATUS_PENDING_USER_ACTION, question = Intent("question"))
        assertEquals("question", shadowOf(context as Application).nextStartedActivity.action)
        assertEquals("behind the question is the list", Update(Version(1, 3, 0)), updates.ready.value)

        updates.onLeave()
        install(isAsked = false)
        assertEquals("the question stays", 1, sessions().size)
        updates.onOpen()
        assertEquals(1, sessions().size)
    }

    @Test
    fun `what went wrong is told, and what never fits is not offered again`() {
        look()
        install(isAsked = true)
        answer(PackageInstaller.STATUS_FAILURE_ABORTED)
        assertEquals("they said no", Update(Version(1, 3, 0)), updates.ready.value)
        install(isAsked = true)
        answer(PackageInstaller.STATUS_FAILURE_STORAGE)
        assertEquals("There is no room for the update.", updates.ready.value?.problem)

        install(isAsked = true)
        answer(PackageInstaller.STATUS_FAILURE_CONFLICT)
        assertNull(updates.ready.value)
        look()
        assertNull(updates.ready.value)
        assertEquals(1, asked.count { "/files/" in it })
        latest = "1.3.1"
        file(context.packageName, "1.3.1")
        look()
        assertEquals("but the next one is", Update(Version(1, 3, 1)), updates.ready.value)
    }

    @Test
    fun `without the file it says so, and the next look brings it back`() {
        look()
        folder.deleteRecursively()
        install(isAsked = true)
        assertEquals("The update could not be installed. Try again later.", updates.ready.value?.problem)
        look()
        assertTrue(File(folder, "1.3.0.apk").exists())
    }

    @Test
    fun `Android's answer finds its way back`() {
        look()
        install(isAsked = true)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("the stand-in gives no reason", "The update could not be installed.", updates.ready.value?.problem)
    }
}
