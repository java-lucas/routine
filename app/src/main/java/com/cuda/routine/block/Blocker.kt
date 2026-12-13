package com.cuda.routine.block

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import com.cuda.routine.R
import com.cuda.routine.data.Prefs
import com.cuda.routine.ui.MainActivity
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * Blocks adult sites in every browser and app. It is a local VPN that only catches DNS lookups and
 * sends them to Cloudflare's family resolver (1.1.1.3), which answers "no such site" for adult and
 * malware domains. Normal traffic never goes through it. You switch it on yourself; nothing hides.
 */
class BlockerService : VpnService() {
    companion object {
        private const val DNS_FAKE = "10.88.0.1"
        private val UPSTREAM = listOf("1.1.1.3", "1.0.0.3")
        const val ACTION_STOP = "stop"
        @Volatile var running = false

        fun start(ctx: Context) { ctx.startService(Intent(ctx, BlockerService::class.java)) }
        fun stop(ctx: Context) { ctx.startService(Intent(ctx, BlockerService::class.java).setAction(ACTION_STOP)) }
        /** Null when allowed, else the system dialog to ask first. */
        fun prepare(ctx: Context): Intent? = VpnService.prepare(ctx)
        /** Brings the blocker back after a reboot or an app update, if it was on. */
        fun resume(ctx: Context) {
            Prefs.init(ctx)
            if (Prefs.blocker && !running && prepare(ctx) == null) runCatching { start(ctx) }
        }
    }

    private var tun: ParcelFileDescriptor? = null
    private var worker: Thread? = null
    private val pool = Executors.newFixedThreadPool(4)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { shutdown(); stopSelf(); return START_NOT_STICKY }
        if (tun == null) open()
        return START_STICKY
    }

    private fun open() {
        val cfg = PendingIntent.getActivity(this, 5_000_000, Intent(this, MainActivity::class.java).putExtra("tab", "blocker"), PendingIntent.FLAG_IMMUTABLE)
        tun = Builder()
            .setSession(getString(R.string.blocker_title))
            .addAddress("10.88.0.2", 32)
            .addDnsServer(DNS_FAKE)
            .addRoute(DNS_FAKE, 32)
            .setBlocking(true)
            .setConfigureIntent(cfg)
            .establish() ?: return
        running = true
        worker = thread(name = "dns") { loop() }
    }

    private fun loop() {
        val fd = tun ?: return
        val input = FileInputStream(fd.fileDescriptor)
        val output = FileOutputStream(fd.fileDescriptor)
        val buf = ByteArray(32767)
        while (running) {
            val n = try { input.read(buf) } catch (_: Exception) { break }
            if (n <= 0) continue
            val pkt = buf.copyOf(n)
            pool.execute { runCatching { answer(pkt)?.let { synchronized(output) { output.write(it) } } } }
        }
    }

    /** Takes one IPv4/UDP/53 packet, asks the family resolver, builds the reply packet. */
    private fun answer(p: ByteArray): ByteArray? {
        if ((p[0].toInt() shr 4) != 4) return null
        val ihl = (p[0].toInt() and 0x0F) * 4
        if (p[9].toInt() != 17) return null
        val srcPort = ((p[ihl].toInt() and 0xFF) shl 8) or (p[ihl + 1].toInt() and 0xFF)
        val dstPort = ((p[ihl + 2].toInt() and 0xFF) shl 8) or (p[ihl + 3].toInt() and 0xFF)
        if (dstPort != 53) return null
        val query = p.copyOfRange(ihl + 8, p.size)
        var reply: ByteArray? = null
        for (up in UPSTREAM) {
            reply = runCatching {
                DatagramSocket().use { s ->
                    protect(s)
                    s.soTimeout = 4000
                    s.send(DatagramPacket(query, query.size, InetAddress.getByName(up), 53))
                    val r = ByteArray(4096)
                    val dp = DatagramPacket(r, r.size)
                    s.receive(dp)
                    r.copyOf(dp.length)
                }
            }.getOrNull()
            if (reply != null) break
        }
        reply ?: return null
        val out = ByteArray(20 + 8 + reply.size)
        // IPv4 header
        out[0] = 0x45; out[8] = 64; out[9] = 17
        val total = out.size
        out[2] = (total shr 8).toByte(); out[3] = total.toByte()
        System.arraycopy(p, 16, out, 12, 4) // src = old dst
        System.arraycopy(p, 12, out, 16, 4) // dst = old src
        var sum = 0
        for (i in 0 until 20 step 2) sum += ((out[i].toInt() and 0xFF) shl 8) or (out[i + 1].toInt() and 0xFF)
        while (sum shr 16 != 0) sum = (sum and 0xFFFF) + (sum shr 16)
        val ck = sum.inv() and 0xFFFF
        out[10] = (ck shr 8).toByte(); out[11] = ck.toByte()
        // UDP header, checksum 0 is allowed on IPv4
        out[20] = (dstPort shr 8).toByte(); out[21] = dstPort.toByte()
        out[22] = (srcPort shr 8).toByte(); out[23] = srcPort.toByte()
        val ul = 8 + reply.size
        out[24] = (ul shr 8).toByte(); out[25] = ul.toByte()
        System.arraycopy(reply, 0, out, 28, reply.size)
        return out
    }

    private fun shutdown() {
        running = false
        runCatching { tun?.close() }
        tun = null
        worker?.interrupt()
    }

    override fun onRevoke() { shutdown(); Prefs.blocker = false; super.onRevoke() }
    override fun onDestroy() { shutdown(); pool.shutdownNow(); super.onDestroy() }
}
