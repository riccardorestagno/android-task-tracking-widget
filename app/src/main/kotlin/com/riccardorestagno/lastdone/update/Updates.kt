package com.riccardorestagno.lastdone.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageInstaller.SessionParams
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import com.riccardorestagno.lastdone.app
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

data class Version(val major: Int, val minor: Int, val patch: Int) : Comparable<Version> {
    override fun compareTo(other: Version) = compareValuesBy(this, other, Version::major, Version::minor, Version::patch)

    override fun toString() = "$major.$minor.$patch"

    companion object {
        /** Null when the text is anything but three numbers: "1.4.2". */
        fun of(text: String): Version? =
            Regex("""(\d{1,4})\.(\d{1,4})\.(\d{1,4})""").matchEntire(text)?.destructured?.let { (major, minor, patch) -> Version(major.toInt(), minor.toInt(), patch.toInt()) }
    }
}

/** A newer version that is on the phone and can be installed. [problem] is what went wrong the last time. */
data class Update(val version: Version, val problem: String? = null, val isInstalling: Boolean = false)

/**
 * Keeps the app up to date from the releases on GitHub. It asks only which version is the latest, and sends nothing.
 * Android itself refuses a file that isn't signed with the key of the app that is installed.
 */
class Updates(private val context: Context, private val site: String = RELEASES) {
    private class Installation(val session: Int, val isAsked: Boolean)

    private val saved = context.getSharedPreferences("updates", Context.MODE_PRIVATE)

    /** Not the cache: Android empties that to make room for an installation. */
    private val folder = File(context.noBackupFilesDir, "updates")
    private val looking = Mutex()
    private val installing = Mutex()
    private val found = MutableStateFlow<Update?>(null)

    /** These two change together, so that no installation starts just when someone opens the app. */
    private var openPages = 0
    private var running: Installation? = null

    val ready: StateFlow<Update?> = found.asStateFlow()
    val installed: Version? = context.packageManager.getPackageInfo(context.packageName, 0).versionName?.let(Version::of)

    /** A version that Android turned down for good, for the settings to tell. */
    val refused: Version? get() = saved.getString(REFUSED, null)?.let(Version::of)?.takeIf { installed != null && it > installed }

    var isOn: Boolean
        get() = saved.getBoolean("on", true)
        set(value) {
            saved.edit { putBoolean("on", value) }
            if (!value) found.value = null
        }

    /** For each page that comes on the screen. An update that goes on by itself would close it, so that one stops. */
    @Synchronized
    fun onOpen() {
        openPages++
        running?.takeIf { !it.isAsked }?.let { stop(it.session) }
    }

    @Synchronized
    fun onLeave() {
        openPages--
    }

    /** Looks for a newer version and downloads it. What fails, such as without a connection, goes on the next time. */
    suspend fun look() {
        // A build from a computer has another key, so no release can be installed over it.
        if (installed == null || installed == TEST_BUILD || !looking.tryLock()) return
        try {
            withContext(Dispatchers.IO) {
                if (!isOn) return@withContext forget()
                if (found.value == null) found.value = downloaded()?.let(::Update)
                val latest = latest() ?: return@withContext
                if (latest <= installed || latest == refused) return@withContext forget()
                download(latest)
                if (isOn && latest != refused && found.value?.version != latest) found.value = Update(latest)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // Mostly no connection. Some phones answer with other errors than that when they keep an app off the internet.
        } finally {
            looking.unlock()
        }
    }

    private fun forget() {
        folder.deleteRecursively()
        found.value = null
    }

    /** Whether Android lets this app install one. Someone has to allow it once, in the phone's settings. */
    fun mayInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    /**
     * Installs the update that is ready, which closes the app. When nobody asked for it, it goes on only while no page
     * is open and Android has no question about it. Otherwise it waits for someone to ask.
     */
    suspend fun install(isAsked: Boolean) {
        val update = found.value ?: return
        val version = update.version
        if (isAsked) {
            if (update.isInstalling) return
            found.value = Update(version, isInstalling = true)
            installing.lock()
        } else if (!mayInstall() || "$version" == saved.getString(BY_HAND, null) || isBusy() || !installing.tryLock()) {
            return
        }
        try {
            withContext(Dispatchers.IO) { hand(version, isAsked) }
        } catch (error: CancellationException) {
            throw error
        } catch (_: SecurityException) {
            waitForSomeone(version, "This phone doesn't allow it.")
        } catch (_: Exception) {
            found.value = Update(version, "The update could not be installed. Try again later.")
        } finally {
            installing.unlock()
        }
    }

    @Synchronized
    private fun isBusy() = running != null || openPages > 0

    /** Gives the file to Android, which answers in [onAnswer]. */
    private fun hand(version: Version, isAsked: Boolean) {
        val installer = context.packageManager.packageInstaller
        // What an earlier try left behind takes as much room as the app
        for (old in installer.mySessions) stop(old.sessionId)
        val params = SessionParams(SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setRequireUserAction(SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            val app = file(version)
            session.openWrite("app", 0, app.length()).use { out ->
                app.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            synchronized(this) {
                if (isAsked || openPages == 0) {
                    running = Installation(id, isAsked)
                    session.commit(UpdateReceiver.answer(context, id, version))
                } else {
                    session.abandon()
                }
            }
        }
    }

    @Synchronized
    private fun stop(session: Int) {
        if (running?.session == session) running = null
        try {
            context.packageManager.packageInstaller.abandonSession(session)
        } catch (_: SecurityException) {
            // It is gone already.
        }
    }

    /** What Android says about an installation. After one that worked, this version of the app is gone already. */
    @Synchronized
    fun onAnswer(answer: Intent) {
        val version = answer.getStringExtra(UpdateReceiver.VERSION)?.let(Version::of) ?: return
        // One that was stopped here is answered too, as if someone had said no
        val installation = running?.takeIf { it.session == answer.getIntExtra(UpdateReceiver.SESSION, 0) } ?: return
        val status = answer.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            val question = IntentCompat.getParcelableExtra(answer, Intent.EXTRA_INTENT, Intent::class.java)
            if (installation.isAsked && openPages > 0 && question != null) {
                found.value = Update(version)
                context.startActivity(question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } else {
                stop(installation.session)
                waitForSomeone(version)
            }
            return
        }
        running = null
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> Unit
            PackageInstaller.STATUS_FAILURE_ABORTED -> waitForSomeone(version)
            PackageInstaller.STATUS_FAILURE_BLOCKED -> waitForSomeone(version, "The phone blocked the update.")
            PackageInstaller.STATUS_FAILURE_STORAGE -> waitForSomeone(version, "There is no room for the update.")
            // It never fits this app or this phone, so it isn't downloaded again.
            PackageInstaller.STATUS_FAILURE_CONFLICT, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE, PackageInstaller.STATUS_FAILURE_INVALID -> refuse(version)
            else -> waitForSomeone(version, "The update could not be installed.")
        }
    }

    private fun waitForSomeone(version: Version, problem: String? = null) {
        saved.edit { putString(BY_HAND, "$version") }
        found.value = Update(version, problem).takeIf { file(version).exists() }
    }

    private fun refuse(version: Version) {
        saved.edit { putString(REFUSED, "$version") }
        forget()
    }

    private fun file(version: Version) = File(folder, "$version.apk")

    private fun downloaded(): Version? =
        folder.listFiles().orEmpty().filter { it.extension == "apk" }.mapNotNull { Version.of(it.nameWithoutExtension) }.filter { it > installed!! }.maxOrNull()

    /** The page of the latest release sends on to the one with its version in the address, over a new name if the repository has one. */
    private fun latest(): Version? {
        var address = URL("$site/latest")
        repeat(MOST_REDIRECTS) {
            val next = open(address) { link ->
                link.requestMethod = "HEAD"
                link.instanceFollowRedirects = false
                link.responseCode
                link.getHeaderField("Location")
            } ?: return null
            if ("/tag/v" in next) return Version.of(next.substringAfterLast("/tag/v"))
            address = URL(address, next)
        }
        return null
    }

    /** Goes on where the last time stopped, so that short visits get there too. */
    private fun download(version: Version) {
        val whole = file(version)
        if (whole.exists()) return
        folder.mkdirs()
        val part = File(folder, "$version.part")
        open(URL("$site/download/v$version/last-done-$version.apk")) { link ->
            link.setRequestProperty("Range", "bytes=${part.length()}-")
            val isRest = link.responseCode == HttpURLConnection.HTTP_PARTIAL
            if (!isRest) part.delete()
            if (!isRest && link.responseCode != HttpURLConnection.HTTP_OK) throw IOException("No file: ${link.responseCode}")
            val size = part.length() + link.contentLengthLong
            link.inputStream.use { from -> FileOutputStream(part, true).use { from.copyTo(it) } }
            if (link.contentLengthLong >= 0 && part.length() != size) throw IOException("Only a part of the file came")
        }
        if (context.packageManager.getPackageArchiveInfo(part.path, 0)?.packageName != context.packageName) return refuse(version)
        if (!part.renameTo(whole)) throw IOException("The file can't be renamed")
        folder.listFiles().orEmpty().filter { it != whole }.forEach(File::delete)
    }

    private fun <T> open(address: URL, use: (HttpURLConnection) -> T): T {
        val link = address.openConnection() as HttpURLConnection
        link.connectTimeout = 15_000
        link.readTimeout = 15_000
        // The usual one names the phone's model.
        link.setRequestProperty("User-Agent", "last-done")
        // Compressed on the way, a part would have no known size.
        link.setRequestProperty("Accept-Encoding", "identity")
        return try {
            use(link)
        } finally {
            link.disconnect()
        }
    }

    private companion object {
        /** release.yml puts each version here as v1.4.2, with the file last-done-1.4.2.apk. That name stays: installed versions look for it. */
        const val RELEASES = "https://github.com/riccardorestagno/android-task-tracking-widget/releases"
        val TEST_BUILD = Version(0, 0, 0)
        const val MOST_REDIRECTS = 5

        /** The version that Android has a question about, or that someone said no to. */
        const val BY_HAND = "by-hand"
        const val REFUSED = "refused"
    }
}

class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = context.app.updates.onAnswer(intent)

    companion object {
        const val VERSION = "version"
        const val SESSION = "session"

        /** Android writes its answer into it, so it can't be immutable. */
        fun answer(context: Context, session: Int, version: Version) = PendingIntent.getBroadcast(
            context,
            session,
            Intent(context, UpdateReceiver::class.java).putExtra(VERSION, "$version").putExtra(SESSION, session),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        ).intentSender
    }
}
