import com.metrolist.music.platform.AppDirs
import kotlinx.coroutines.flow.MutableStateFlow
import timber.log.Timber
import java.io.File
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileLock
import kotlin.concurrent.thread

/**
 * DESKTOP: one Lindale at a time. A second start (double click, slow first start) used to open a second
 * player on the same database, settings and log file. Now it asks the running one to show its window
 * and leaves. The first one holds a file lock and listens on a loopback port written next to it.
 */
object SingleInstance {
    /** Counts "show yourself" requests from later starts. */
    val showRequests = MutableStateFlow(0)

    private var lock: FileLock? = null
    private var server: ServerSocket? = null

    /** True when this process is the only one and should start. */
    fun acquire(dir: File = AppDirs.local): Boolean {
        dir.mkdirs()
        val portFile = File(dir, "instance.port")
        // A closing Lindale keeps the lock for a moment and no longer answers; wait for it, then go on.
        repeat(ATTEMPTS) {
            if (tryLock(File(dir, "instance.lock"))) {
                com.metrolist.music.platform.AppRestarter.beforeRestart = ::closing
                listen(portFile)
                return true
            }
            if (askRunningOne(portFile)) return false
            Thread.sleep(RETRY_MS)
        }
        return true // Never refuse to start because of a stuck process or a broken lock file.
    }

    private fun tryLock(file: File): Boolean = runCatching {
        val channel = RandomAccessFile(file, "rw").channel
        lock = channel.tryLock()
        if (lock == null) channel.close()
        lock != null
    }.getOrDefault(true)

    private fun listen(portFile: File) {
        runCatching {
            val socket = ServerSocket(0, 5, InetAddress.getLoopbackAddress())
            server = socket
            portFile.writeText(socket.localPort.toString())
            thread(name = "single-instance", isDaemon = true) {
                while (!socket.isClosed) {
                    runCatching {
                        socket.accept().use { client ->
                            client.getOutputStream().write(OK)
                            showRequests.value++
                        }
                    }
                }
            }
        }.onFailure { Timber.w("SingleInstance: not listening (%s)", it.javaClass.simpleName) }
    }

    private fun askRunningOne(portFile: File): Boolean = runCatching {
        val port = portFile.readText().trim().toInt()
        Socket().use { socket ->
            socket.connect(InetSocketAddress(InetAddress.getLoopbackAddress(), port), 1_000)
            socket.soTimeout = 1_000
            socket.getInputStream().read() == OK
        }
    }.getOrDefault(false)

    /** Stop answering; the lock itself goes with the process. */
    fun closing() {
        runCatching { server?.close() }
    }

    private const val OK = 'K'.code
    private const val ATTEMPTS = 20
    private const val RETRY_MS = 500L
}
