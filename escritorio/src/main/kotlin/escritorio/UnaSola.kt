package com.saerling.codice.escritorio

import java.io.File
import java.io.RandomAccessFile
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.channels.FileLock
import java.nio.channels.ServerSocketChannel
import java.nio.channels.SocketChannel
import kotlin.concurrent.thread

/** Un solo Códice a la vez (dos escribirían los mismos archivos). El segundo le pasa al primero lo que iba a abrir. */
object UnaSola {
    private var candado: FileLock? = null
    @Volatile var alPedir: (List<File>) -> Unit = {}
    @Volatile var alFrente: () -> Unit = {}

    fun tomar(archivos: List<File>): Boolean {
        val dir = System.getenv("XDG_RUNTIME_DIR")?.let { File(it) }?.takeIf { it.canWrite() } ?: Rutas.cache
        val buzon = File(dir, "codice-${Rutas.datos.path.hashCode()}.sock")
        candado = RandomAccessFile(File(Rutas.datos, "abierto.lock"), "rw").channel.tryLock()
        if (candado == null) {
            runCatching {
                SocketChannel.open(UnixDomainSocketAddress.of(buzon.path)).use { s -> s.write(ByteBuffer.wrap((archivos.joinToString("\n") { it.path } + "\n").toByteArray())) }
            }
            return false
        }
        thread(isDaemon = true, name = "buzon") {
            runCatching {
                buzon.delete()
                val srv = ServerSocketChannel.open(StandardProtocolFamily.UNIX).bind(UnixDomainSocketAddress.of(buzon.path))
                buzon.deleteOnExit()
                while (true) srv.accept().use { s ->
                    val rutas = Channels.newInputStream(s).bufferedReader().readLines().filter { it.isNotBlank() }.map { File(it) }.filter { it.isFile }
                    java.awt.EventQueue.invokeLater { alFrente(); alPedir(rutas) }
                }
            }
        }
        return true
    }
}
