package org.projetfocus.app

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.util.concurrent.Executors

/**
 * Filtre web local.
 *
 * Android croit parler à un « VPN », mais tout reste sur le téléphone :
 * seules les demandes d'adresse (DNS : « où se trouve roblox.com ? ») passent par ici.
 * - Site de jeux de la liste → on répond « ce site n'existe pas ».
 * - Autre site → la demande part vers le serveur de filtrage choisi :
 *   Cloudflare for Families (par défaut, refuse les sites adultes)
 *   ou le profil NextDNS de l'utilisateur (ses propres listes et catégories).
 * Le reste du trafic (pages, vidéos, messages) ne passe pas par ce service.
 */
class FilterVpnService : VpnService() {

    private var tunnel: ParcelFileDescriptor? = null
    private var reader: Thread? = null
    private val workers = Executors.newFixedThreadPool(4)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopTunnel()
            stopSelf()
            return START_NOT_STICKY
        }
        // Relancé par Android après un arrêt : on ne redémarre que si le filtre est activé.
        if (!Filters.webFilter(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        startTunnel()
        return START_STICKY
    }

    private fun startTunnel() {
        if (tunnel != null) return
        tunnel = Builder()
            .setSession("Projet Focus · filtre web")
            .addAddress(TUNNEL_ADDRESS, 32)
            .addDnsServer(FAKE_DNS)
            .addRoute(FAKE_DNS, 32)          // seules les demandes DNS entrent dans le tunnel
            .addDisallowedApplication(packageName)   // nos propres connexions (vers NextDNS) restent hors du tunnel
            .setBlocking(true)
            .establish() ?: return

        val fd = tunnel!!.fileDescriptor
        val input = FileInputStream(fd)
        val output = FileOutputStream(fd)

        reader = Thread {
            val buffer = ByteArray(32767)
            try {
                while (!Thread.currentThread().isInterrupted) {
                    val length = input.read(buffer)
                    if (length <= 0) continue
                    val packet = buffer.copyOf(length)
                    workers.execute { handle(packet, output) }
                }
            } catch (e: Exception) {
                // Tunnel fermé : fin de la boucle.
            }
        }.apply { start() }
    }

    private fun stopTunnel() {
        reader?.interrupt()
        reader = null
        runCatching { tunnel?.close() }
        tunnel = null
    }

    override fun onRevoke() {
        // L'utilisateur a coupé le VPN depuis les paramètres d'Android.
        // Si le filtre est verrouillé, il reste « activé » et sera relancé (ouverture de l'appli,
        // redémarrage du téléphone).
        if (!Locks.isLocked(this, Locks.WEB_FILTER)) Filters.setWebFilter(this, false)
        stopTunnel()
        super.onRevoke()
    }

    override fun onDestroy() {
        stopTunnel()
        workers.shutdownNow()
        super.onDestroy()
    }

    /** Traite un paquet IPv4/UDP contenant une demande DNS. */
    private fun handle(packet: ByteArray, output: FileOutputStream) {
        try {
            if (packet.size < 28 || (packet[0].toInt() shr 4) != 4) return   // IPv4 seulement
            val ipHeader = (packet[0].toInt() and 0x0f) * 4
            if (packet[9].toInt() != 17) return                              // UDP seulement
            val dstPort = u16(packet, ipHeader + 2)
            if (dstPort != 53) return
            val srcPort = u16(packet, ipHeader)
            val dnsStart = ipHeader + 8
            val query = packet.copyOfRange(dnsStart, packet.size)
            if (query.size < 12) return

            val domain = Dns.questionName(query) ?: return
            // Priorité, comme sur NextDNS : liste blanche > liste noire > sites de jeux > serveur.
            val answer = when {
                Filters.matches(domain, Filters.allowList(this)) -> forwardAllowed(query) ?: return
                Filters.matches(domain, Filters.denyList(this)) -> Dns.blockedResponse(query)
                BlockedSites.isBlocked(domain) -> Dns.blockedResponse(query)
                else -> forward(query) ?: return
            }

            val response = Ip.udpResponse(
                srcIp = packet.copyOfRange(16, 20),   // on répond « depuis » le faux DNS
                dstIp = packet.copyOfRange(12, 16),
                srcPort = 53,
                dstPort = srcPort,
                payload = answer,
            )
            synchronized(output) { output.write(response) }
        } catch (e: Exception) {
            // Paquet illisible ou serveur injoignable : on ignore, l'appli réessaiera.
        }
    }

    /** Envoie la demande au serveur de filtrage choisi et renvoie sa réponse. */
    private fun forward(query: ByteArray): ByteArray? {
        val nextDnsId = Filters.nextDnsProfile(this)
        return if (nextDnsId != null) forwardNextDns(query, nextDnsId) else forwardCloudflare(query)
    }

    /**
     * Domaine de la liste blanche : avec NextDNS, on passe par le profil (sa propre liste
     * blanche s'applique) ; avec Cloudflare, on passe par un serveur sans filtre adulte,
     * pour que la liste blanche l'emporte vraiment.
     */
    private fun forwardAllowed(query: ByteArray): ByteArray? {
        val nextDnsId = Filters.nextDnsProfile(this)
        return if (nextDnsId != null) forwardNextDns(query, nextDnsId)
        else forwardUdp(query, UNFILTERED_DNS)
    }

    /** Cloudflare for Families, en DNS classique. */
    private fun forwardCloudflare(query: ByteArray): ByteArray? = forwardUdp(query, UPSTREAM_DNS)

    private fun forwardUdp(query: ByteArray, server: String): ByteArray? {
        DatagramSocket().use { socket ->
            protect(socket)   // ce socket ne doit pas repasser par notre propre tunnel
            socket.soTimeout = 5_000
            socket.send(DatagramPacket(query, query.size, InetAddress.getByName(server), 53))
            val buffer = ByteArray(4096)
            val reply = DatagramPacket(buffer, buffer.size)
            socket.receive(reply)
            return buffer.copyOf(reply.length)
        }
    }

    /** Profil NextDNS de l'utilisateur, en DNS chiffré (DNS-over-HTTPS). */
    private fun forwardNextDns(query: ByteArray, profileId: String): ByteArray? {
        val connection = URL("https://dns.nextdns.io/$profileId").openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 5_000
            connection.readTimeout = 5_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/dns-message")
            connection.setRequestProperty("Accept", "application/dns-message")
            connection.outputStream.use { it.write(query) }
            if (connection.responseCode != 200) null
            else connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    private fun u16(b: ByteArray, i: Int) =
        ((b[i].toInt() and 0xff) shl 8) or (b[i + 1].toInt() and 0xff)

    companion object {
        const val ACTION_STOP = "org.projetfocus.app.STOP_FILTER"
        private const val TUNNEL_ADDRESS = "10.111.222.1"
        private const val FAKE_DNS = "10.111.222.2"

        /** Cloudflare for Families : bloque les logiciels malveillants et les contenus adultes. */
        private const val UPSTREAM_DNS = "1.1.1.3"

        /** Cloudflare sans filtre : seulement pour les domaines de la liste blanche. */
        private const val UNFILTERED_DNS = "1.1.1.1"

        fun start(context: Context) {
            context.startService(Intent(context, FilterVpnService::class.java))
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, FilterVpnService::class.java).setAction(ACTION_STOP)
            )
        }
    }
}

/** Lecture et fabrication de messages DNS (le strict nécessaire). */
private object Dns {

    /** Nom demandé dans la question (ex. « www.roblox.com »), ou null si illisible. */
    fun questionName(msg: ByteArray): String? {
        var i = 12
        val labels = mutableListOf<String>()
        while (i < msg.size) {
            val len = msg[i].toInt() and 0xff
            if (len == 0) return labels.joinToString(".")
            if (len and 0xc0 != 0) return null       // compression : inattendue dans une question
            if (i + 1 + len > msg.size) return null
            labels += String(msg, i + 1, len, Charsets.US_ASCII)
            i += 1 + len
        }
        return null
    }

    /** Réponse « ce site n'existe pas » (NXDOMAIN) à la demande [query]. */
    fun blockedResponse(query: ByteArray): ByteArray {
        // Fin de la question : nom + type (2 octets) + classe (2 octets).
        var i = 12
        while ((query[i].toInt() and 0xff) != 0) i += 1 + (query[i].toInt() and 0xff)
        val questionEnd = i + 1 + 4

        val r = query.copyOf(questionEnd)
        r[2] = (0x80 or (query[2].toInt() and 0x01)).toByte()  // réponse, garde « récursion voulue »
        r[3] = 0x83.toByte()                                    // récursion dispo + NXDOMAIN
        r[4] = 0; r[5] = 1                                      // 1 question
        for (k in 6..11) r[k] = 0                               // 0 réponse, 0 autorité, 0 additionnel
        return r
    }
}

/** Fabrication d'un paquet IPv4 + UDP. */
private object Ip {

    fun udpResponse(srcIp: ByteArray, dstIp: ByteArray, srcPort: Int, dstPort: Int, payload: ByteArray): ByteArray {
        val total = 20 + 8 + payload.size
        val p = ByteArray(total)

        // En-tête IPv4
        p[0] = 0x45
        p[2] = (total shr 8).toByte(); p[3] = total.toByte()
        p[6] = 0x40                                   // ne pas fragmenter
        p[8] = 64                                     // durée de vie
        p[9] = 17                                     // UDP
        System.arraycopy(srcIp, 0, p, 12, 4)
        System.arraycopy(dstIp, 0, p, 16, 4)
        val sum = checksum(p, 0, 20)
        p[10] = (sum shr 8).toByte(); p[11] = sum.toByte()

        // En-tête UDP (somme de contrôle à 0 : autorisé en IPv4)
        val udpLength = 8 + payload.size
        p[20] = (srcPort shr 8).toByte(); p[21] = srcPort.toByte()
        p[22] = (dstPort shr 8).toByte(); p[23] = dstPort.toByte()
        p[24] = (udpLength shr 8).toByte(); p[25] = udpLength.toByte()

        System.arraycopy(payload, 0, p, 28, payload.size)
        return p
    }

    private fun checksum(b: ByteArray, offset: Int, length: Int): Int {
        var sum = 0L
        var i = offset
        while (i < offset + length - 1) {
            sum += ((b[i].toInt() and 0xff) shl 8) or (b[i + 1].toInt() and 0xff)
            i += 2
        }
        while (sum shr 16 != 0L) sum = (sum and 0xffff) + (sum shr 16)
        return sum.inv().toInt() and 0xffff
    }
}
