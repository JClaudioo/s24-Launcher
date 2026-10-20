package br.joao.launcher.data

import android.content.Context
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.math.BigInteger
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.Executors
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager

/**
 * TV box (Mi Box S) pelo mesmo caminho do app "Google TV" no celular (Android TV Remote, versão 2).
 *
 * Pareamento (uma vez): porta 6467. A TV mostra um código de 6 letras/números na tela,
 * a pessoa digita no celular e as duas pontas trocam a prova; depois disso o certificado
 * deste celular fica autorizado na TV box.
 * Controle: porta 6466, teclas (setas, OK, voltar, início, mídia, volume), abrir apps e escrever texto.
 */
class AndroidTvRemote(
    context: Context,
    val ip: String = "192.168.31.94",
    private val onChange: () -> Unit = {},
) {
    enum class Status { OFF, CONNECTING, NEEDS_PAIRING, WAITING_CODE, READY }

    private val prefs = context.getSharedPreferences("tv", Context.MODE_PRIVATE)
    private val io = Executors.newSingleThreadExecutor()

    @Volatile var status = Status.OFF; private set
    @Volatile var error: String? = null; private set
    @Volatile var powered = true; private set
    @Volatile var volume = -1; private set
    @Volatile var volumeMax = 100; private set
    @Volatile var muted = false; private set
    @Volatile var currentApp = ""; private set

    val paired: Boolean get() = prefs.getBoolean("atv_paired", false)

    private var socket: SSLSocket? = null
    private var out: OutputStream? = null
    private var imeCounter = 0
    private var fieldCounter = 0

    // ------------------------------------------------------------------ certificado deste celular

    private class Identity(val key: PrivateKey, val cert: X509Certificate)

    private val identity: Identity by lazy { loadOrCreateIdentity() }

    private fun loadOrCreateIdentity(): Identity {
        val keyB64 = prefs.getString("atv_key", null)
        val certB64 = prefs.getString("atv_cert", null)
        if (keyB64 != null && certB64 != null) {
            runCatching {
                val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(Base64.decode(keyB64, Base64.NO_WRAP)))
                val cert = CertificateFactory.getInstance("X.509")
                    .generateCertificate(Base64.decode(certB64, Base64.NO_WRAP).inputStream()) as X509Certificate
                return Identity(key, cert)
            }
        }
        val kpg = KeyPairGenerator.getInstance("RSA")
        kpg.initialize(2048, SecureRandom())
        val kp = kpg.generateKeyPair()
        val der = Der.selfSigned(kp.public.encoded, kp.private, "atvremote-s24")
        val cert = CertificateFactory.getInstance("X.509").generateCertificate(der.inputStream()) as X509Certificate
        prefs.edit()
            .putString("atv_key", Base64.encodeToString(kp.private.encoded, Base64.NO_WRAP))
            .putString("atv_cert", Base64.encodeToString(der, Base64.NO_WRAP))
            .putBoolean("atv_paired", false)
            .apply()
        return Identity(kp.private, cert)
    }

    private fun open(port: Int): SSLSocket {
        val id = identity
        val ks = KeyStore.getInstance(KeyStore.getDefaultType())
        ks.load(null, null)
        ks.setKeyEntry("me", id.key, CharArray(0), arrayOf(id.cert))
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        kmf.init(ks, CharArray(0))
        // A TV box usa um certificado próprio: aceitamos (é só na rede de casa)
        val trust = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
        }
        val ctx = SSLContext.getInstance("TLS")
        ctx.init(kmf.keyManagers, arrayOf(trust), SecureRandom())
        val plain = Socket()
        plain.connect(InetSocketAddress(ip, port), 3000)
        val s = ctx.socketFactory.createSocket(plain, ip, port, true) as SSLSocket
        s.soTimeout = 0
        s.startHandshake()
        return s
    }

    // ------------------------------------------------------------------ pareamento (6467)

    private var pairSocket: SSLSocket? = null

    /** Pede o código: a TV box mostra 6 caracteres na tela. Depois chame [submitCode]. */
    fun startPairing() {
        io.execute {
            error = null
            runCatching { pairSocket?.close() }
            try {
                val s = open(6467)
                s.soTimeout = 15000
                pairSocket = s
                val o = s.outputStream
                val i = DataInputStream(s.inputStream)
                writeFrame(o, pairing { msg(10) { str(1, "atvremote"); str(2, "Launcher S24") } })
                expectOk(readFrame(i))
                writeFrame(
                    o,
                    pairing {
                        msg(20) {
                            msg(1) { int(1, 3); int(2, 6) }
                            int(3, 1)
                        }
                    },
                )
                expectOk(readFrame(i))
                writeFrame(o, pairing { msg(30) { msg(1) { int(1, 3); int(2, 6) }; int(2, 1) } })
                expectOk(readFrame(i))
                status = Status.WAITING_CODE
            } catch (e: Exception) {
                error = "Não consegui falar com a TV box (${e.javaClass.simpleName})"
                status = Status.NEEDS_PAIRING
                runCatching { pairSocket?.close() }
                pairSocket = null
            }
            onChange()
        }
    }

    /** Código que apareceu na TV (6 caracteres, 0-9 e A-F). Resultado: true = pareado. */
    fun submitCode(code: String, result: (Boolean) -> Unit) {
        io.execute {
            val pin = code.trim().uppercase(Locale.ROOT)
            var ok = false
            try {
                val s = pairSocket ?: throw IllegalStateException("sem pareamento aberto")
                require(Regex("[0-9A-F]{6}").matches(pin)) { "código inválido" }
                val server = s.session.peerCertificates[0] as X509Certificate
                val c = identity.cert.publicKey as RSAPublicKey
                val sv = server.publicKey as RSAPublicKey
                val md = MessageDigest.getInstance("SHA-256")
                md.update(unsigned(c.modulus))
                md.update(unsigned(c.publicExponent))
                md.update(unsigned(sv.modulus))
                md.update(unsigned(sv.publicExponent))
                md.update(hex(pin.substring(2)))
                val hash = md.digest()
                if ((hash[0].toInt() and 0xFF) != pin.substring(0, 2).toInt(16)) {
                    throw IllegalArgumentException("código errado")
                }
                writeFrame(s.outputStream, pairing { msg(40) { bytes(1, hash) } })
                expectOk(readFrame(DataInputStream(s.inputStream)))
                prefs.edit().putBoolean("atv_paired", true).apply()
                ok = true
                error = null
            } catch (e: Exception) {
                error = if (e.message == "código errado") "Código errado. Peça um novo." else "Pareamento falhou (${e.message ?: e.javaClass.simpleName})"
            }
            runCatching { pairSocket?.close() }
            pairSocket = null
            status = if (ok) Status.CONNECTING else Status.NEEDS_PAIRING
            onChange()
            result(ok)
            if (ok) connectNow()
        }
    }

    fun cancelPairing() {
        io.execute {
            runCatching { pairSocket?.close() }
            pairSocket = null
            if (status == Status.WAITING_CODE) status = Status.NEEDS_PAIRING
            onChange()
        }
    }

    private fun pairing(body: Pb.() -> Unit): ByteArray = Pb().apply {
        int(1, 2)
        int(2, 200)
        body()
    }.toBytes()

    private fun expectOk(frame: ByteArray) {
        val st = Pb.parse(frame)[2]?.firstOrNull() as? Long ?: 0L
        if (st != 200L) throw IllegalStateException("TV box respondeu $st")
    }

    // ------------------------------------------------------------------ controle (6466)

    fun connect() {
        if (!paired) {
            if (status != Status.WAITING_CODE) status = Status.NEEDS_PAIRING
            onChange()
            return
        }
        if (status == Status.READY || status == Status.CONNECTING) return
        status = Status.CONNECTING
        onChange()
        io.execute { connectNow() }
    }

    private fun connectNow() {
        if (socket != null) return
        try {
            val s = open(6466)
            socket = s
            out = s.outputStream
            Thread({ readLoop(s) }, "atv-remote").start()
        } catch (e: javax.net.ssl.SSLException) {
            // Certificado recusado: a TV box esqueceu este celular
            prefs.edit().putBoolean("atv_paired", false).apply()
            status = Status.NEEDS_PAIRING
            onChange()
        } catch (e: Exception) {
            status = Status.OFF
            onChange()
        }
    }

    fun disconnect() {
        io.execute {
            runCatching { socket?.close() }
            socket = null
            out = null
            if (status == Status.READY || status == Status.CONNECTING) status = Status.OFF
        }
    }

    private fun readLoop(s: SSLSocket) {
        val input = DataInputStream(s.inputStream)
        try {
            while (true) {
                val m = Pb.parse(readFrame(input))
                when {
                    m.containsKey(1) -> send {
                        msg(1) {
                            int(1, 622)
                            msg(2) {
                                str(1, "Galaxy S24+"); str(2, "Samsung"); int(3, 1); str(4, "1")
                                str(5, "atvremote"); str(6, "1.0.0")
                            }
                        }
                    }
                    m.containsKey(2) -> {
                        send { msg(2) { int(1, 622) } }
                        status = Status.READY
                        onChange()
                    }
                    m.containsKey(8) -> {
                        val ping = Pb.parse(m[8]?.firstOrNull() as? ByteArray ?: ByteArray(0))
                        val v = ping[1]?.firstOrNull() as? Long ?: 0L
                        send { msg(9) { int(1, v) } }
                    }
                    m.containsKey(40) -> {
                        val st = Pb.parse(m[40]?.firstOrNull() as? ByteArray ?: ByteArray(0))
                        powered = (st[1]?.firstOrNull() as? Long ?: 0L) != 0L
                        onChange()
                    }
                    m.containsKey(50) -> {
                        val v = Pb.parse(m[50]?.firstOrNull() as? ByteArray ?: ByteArray(0))
                        (v[6]?.firstOrNull() as? Long)?.let { if (it > 0) volumeMax = it.toInt() }
                        volume = (v[7]?.firstOrNull() as? Long)?.toInt() ?: volume
                        muted = (v[8]?.firstOrNull() as? Long ?: 0L) != 0L
                        onChange()
                    }
                    m.containsKey(20) -> {
                        val ime = Pb.parse(m[20]?.firstOrNull() as? ByteArray ?: ByteArray(0))
                        val app = Pb.parse(ime[1]?.firstOrNull() as? ByteArray ?: ByteArray(0))
                        (app[12]?.firstOrNull() as? ByteArray)?.let { currentApp = String(it) }
                        onChange()
                    }
                    m.containsKey(21) -> {
                        val b = Pb.parse(m[21]?.firstOrNull() as? ByteArray ?: ByteArray(0))
                        imeCounter = (b[1]?.firstOrNull() as? Long)?.toInt() ?: imeCounter
                        fieldCounter = (b[2]?.firstOrNull() as? Long)?.toInt() ?: fieldCounter
                    }
                }
            }
        } catch (_: Exception) {
        }
        runCatching { s.close() }
        if (socket == s) {
            socket = null
            out = null
            if (status == Status.READY || status == Status.CONNECTING) status = Status.OFF
            onChange()
        }
    }

    private fun send(body: Pb.() -> Unit) {
        val bytes = Pb().apply(body).toBytes()
        io.execute {
            val o = out ?: return@execute
            runCatching { writeFrame(o, bytes) }.onFailure { runCatching { socket?.close() } }
        }
    }

    /** Aperta uma tecla (códigos do Android: [KEY_UP], [KEY_OK]...). */
    fun key(code: Int) {
        if (status != Status.READY) connect()
        send { msg(10) { int(1, code.toLong()); int(2, 3) } }
    }

    /** Abre um link na TV box (o launcher dela atende tvlauncher://abrir?app=PACOTE e tvlauncher://apps). */
    fun openLink(url: String) {
        if (status != Status.READY) connect()
        send { msg(90) { str(1, url) } }
    }

    /** Abre um app pelo nome do pacote (quem abre é o launcher da TV box, 1.2 ou mais novo). */
    fun launch(pkg: String) = openLink("tvlauncher://abrir?app=$pkg")

    /** Lista de todos os apps do launcher da TV box. */
    fun allApps() = openLink("tvlauncher://apps")

    /** Escreve no campo de texto aberto na TV box (troca o que estiver escrito). */
    fun typeText(text: String) {
        send {
            msg(21) {
                int(1, imeCounter.toLong())
                int(2, fieldCounter.toLong())
                msg(3) {
                    int(1, 1)
                    msg(2) { int(1, (text.length - 1).toLong().coerceAtLeast(0)); int(2, (text.length - 1).toLong().coerceAtLeast(0)); str(3, text) }
                }
            }
        }
    }

    companion object {
        const val KEY_UP = 19
        const val KEY_DOWN = 20
        const val KEY_LEFT = 21
        const val KEY_RIGHT = 22
        const val KEY_OK = 23
        const val KEY_BACK = 4
        const val KEY_HOME = 3
        const val KEY_MENU = 82
        const val KEY_PLAY_PAUSE = 85
        const val KEY_REWIND = 89
        const val KEY_FORWARD = 90
        const val KEY_VOL_UP = 24
        const val KEY_VOL_DOWN = 25
        const val KEY_MUTE = 164
        const val KEY_POWER = 26
        const val KEY_ENTER = 66
        const val KEY_ALL_APPS = 284

        private fun unsigned(b: BigInteger): ByteArray {
            val raw = b.toByteArray()
            return if (raw.size > 1 && raw[0] == 0.toByte()) raw.copyOfRange(1, raw.size) else raw
        }

        private fun hex(s: String): ByteArray = ByteArray(s.length / 2) { i -> s.substring(i * 2, i * 2 + 2).toInt(16).toByte() }

        private fun writeFrame(o: OutputStream, bytes: ByteArray) {
            val b = ByteArrayOutputStream()
            Pb.varint(b, bytes.size.toLong())
            b.write(bytes)
            synchronized(o) {
                o.write(b.toByteArray())
                o.flush()
            }
        }

        private fun readFrame(i: InputStream): ByteArray {
            var len = 0L
            var shift = 0
            while (true) {
                val c = i.read()
                if (c < 0) throw java.io.EOFException()
                len = len or ((c and 0x7F).toLong() shl shift)
                if (c and 0x80 == 0) break
                shift += 7
            }
            if (len > 1_000_000) throw java.io.IOException("mensagem grande demais")
            val buf = ByteArray(len.toInt())
            DataInputStream(i).readFully(buf)
            return buf
        }
    }
}

/** Protobuf mínimo: só o que o controle precisa (números, textos, bytes e mensagens dentro de mensagens). */
internal class Pb {
    private val out = ByteArrayOutputStream()

    private fun tag(field: Int, type: Int) = varint(out, ((field shl 3) or type).toLong())

    fun int(field: Int, v: Long) {
        tag(field, 0)
        varint(out, v)
    }

    fun int(field: Int, v: Int) = int(field, v.toLong())

    fun bytes(field: Int, b: ByteArray) {
        tag(field, 2)
        varint(out, b.size.toLong())
        out.write(b)
    }

    fun str(field: Int, s: String) = bytes(field, s.toByteArray(Charsets.UTF_8))

    fun msg(field: Int, body: Pb.() -> Unit) = bytes(field, Pb().apply(body).toBytes())

    fun toBytes(): ByteArray = out.toByteArray()

    companion object {
        fun varint(o: ByteArrayOutputStream, value: Long) {
            var v = value
            while (true) {
                if (v and 0x7FL.inv() == 0L) {
                    o.write(v.toInt())
                    return
                }
                o.write(((v and 0x7F) or 0x80).toInt())
                v = v ushr 7
            }
        }

        /** Campo -> valores (Long para números, ByteArray para textos/mensagens). */
        fun parse(b: ByteArray): Map<Int, List<Any>> {
            val res = HashMap<Int, MutableList<Any>>()
            var p = 0
            fun readVar(): Long {
                var r = 0L
                var shift = 0
                while (p < b.size) {
                    val c = b[p++].toInt() and 0xFF
                    r = r or ((c and 0x7F).toLong() shl shift)
                    if (c and 0x80 == 0) return r
                    shift += 7
                }
                return r
            }
            try {
                while (p < b.size) {
                    val key = readVar()
                    val field = (key ushr 3).toInt()
                    when ((key and 7).toInt()) {
                        0 -> res.getOrPut(field) { mutableListOf() }.add(readVar())
                        2 -> {
                            val len = readVar().toInt()
                            if (len < 0 || p + len > b.size) return res
                            res.getOrPut(field) { mutableListOf() }.add(b.copyOfRange(p, p + len))
                            p += len
                        }
                        1 -> p += 8
                        5 -> p += 4
                        else -> return res
                    }
                }
            } catch (_: Exception) {
            }
            return res
        }
    }
}

/** Certificado autoassinado (X.509 v1) feito à mão, sem bibliotecas extras. */
private object Der {
    private fun len(n: Int): ByteArray = when {
        n < 0x80 -> byteArrayOf(n.toByte())
        n < 0x100 -> byteArrayOf(0x81.toByte(), n.toByte())
        else -> byteArrayOf(0x82.toByte(), (n shr 8).toByte(), n.toByte())
    }

    private fun tlv(tag: Int, content: ByteArray) = byteArrayOf(tag.toByte()) + len(content.size) + content
    private fun seq(vararg parts: ByteArray) = tlv(0x30, parts.fold(ByteArray(0)) { a, b -> a + b })
    private fun set(vararg parts: ByteArray) = tlv(0x31, parts.fold(ByteArray(0)) { a, b -> a + b })
    private fun integer(v: BigInteger) = tlv(0x02, v.toByteArray())

    // 1.2.840.113549.1.1.11 sha256WithRSAEncryption + NULL
    private val sha256Rsa = seq(
        byteArrayOf(0x06, 0x09, 0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B),
        byteArrayOf(0x05, 0x00),
    )

    private fun name(cn: String) = seq(set(seq(byteArrayOf(0x06, 0x03, 0x55, 0x04, 0x03), tlv(0x0C, cn.toByteArray()))))

    private fun utc(d: Date): ByteArray {
        val f = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }
        return tlv(0x17, f.format(d).toByteArray())
    }

    fun selfSigned(spki: ByteArray, key: PrivateKey, cn: String): ByteArray {
        val now = System.currentTimeMillis()
        val tbs = seq(
            integer(BigInteger.valueOf(now)),
            sha256Rsa,
            name(cn),
            seq(utc(Date(now - 86_400_000L)), utc(Date(now + 20L * 365 * 86_400_000L))),
            name(cn),
            spki,
        )
        val sig = Signature.getInstance("SHA256withRSA").run {
            initSign(key)
            update(tbs)
            sign()
        }
        return seq(tbs, sha256Rsa, tlv(0x03, byteArrayOf(0) + sig))
    }
}
