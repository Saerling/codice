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
    @Volatile var alIr: (String) -> Unit = {}

    @Volatile private var cerrarBuzon: () -> Unit = {}

    /** Deja de atender: el próximo Códice esperará a que este termine en vez de darse por abierto. */
    fun cerrando() = cerrarBuzon()

    fun tomar(archivos: List<File>, ir: String? = null): Boolean {
        val dir = System.getenv("XDG_RUNTIME_DIR")?.let { File(it) }?.takeIf { it.canWrite() } ?: Rutas.cache
        val buzon = File(dir, "codice-${Rutas.datos.path.hashCode()}.sock")
        val canal = RandomAccessFile(File(Rutas.datos, "abierto.lock"), "rw").channel
        // Si el otro Códice está cerrándose (terminando de sincronizar), ya no atiende: se espera a que suelte el candado.
        for (i in 0 until 60) {
            candado = canal.tryLock()
            if (candado != null) break
            val entregado = runCatching {
                SocketChannel.open(UnixDomainSocketAddress.of(buzon.path)).use { s -> s.write(ByteBuffer.wrap((listOfNotNull(ir?.let { "--ir=$it" }) + archivos.map { it.path }).joinToString("\n", postfix = "\n").toByteArray())) }
            }.isSuccess
            if (entregado) return false
            Thread.sleep(500)
        }
        if (candado == null) {
            javax.swing.JOptionPane.showMessageDialog(null, "Códice ya está abierto y no responde. Ciérralo y vuelve a intentarlo.", "Códice", javax.swing.JOptionPane.WARNING_MESSAGE)
            return false
        }
        thread(isDaemon = true, name = "buzon") {
            runCatching {
                buzon.delete()
                val srv = ServerSocketChannel.open(StandardProtocolFamily.UNIX).bind(UnixDomainSocketAddress.of(buzon.path))
                cerrarBuzon = { runCatching { srv.close() }; buzon.delete() }
                buzon.deleteOnExit()
                while (true) srv.accept().use { s ->
                    val lineas = Channels.newInputStream(s).bufferedReader().readLines().filter { it.isNotBlank() }
                    val ir = lineas.firstOrNull { it.startsWith("--ir=") }?.substringAfter('=')
                    val rutas = lineas.filterNot { it.startsWith("--") }.map { File(it) }.filter { it.isFile }
                    java.awt.EventQueue.invokeLater { alFrente(); ir?.let(alIr); alPedir(rutas) }
                }
            }
        }
        return true
    }
}
