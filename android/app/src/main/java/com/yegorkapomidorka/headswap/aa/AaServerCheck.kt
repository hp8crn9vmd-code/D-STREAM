package com.yegorkapomidorka.headswap.aa

import android.content.Context
import android.hardware.usb.UsbManager
import com.yegorkapomidorka.headswap.AppLog
import com.yegorkapomidorka.headswap.CarLifeState
import java.io.IOException
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/** Итог одной пробы сервера ГУ (127.0.0.1:5277). */
enum class ProbeResult {
    /** Полное рукопожатие прошло, сессия закрыта штатно. */
    ALIVE,

    /** ECONNREFUSED: порт никто не слушает. */
    REFUSED,

    /** TCP принят, но VERSION_RESPONSE или TLS не пришли (или порт не принимает подключения). */
    HUNG,

    /** Прочее: нет сертификатов, сервер сразу закрыл соединение, TLS отвергнут, сбой сокета. */
    ERROR,
}

/** Одна попытка пробы. Настоящая - AaSessionProbe, в тестах подменяется. */
fun interface ServerProbe {
    fun probeOnce(): ProbeResult
}

/**
 * Проба живости сервера ГУ: настоящая AA-сессия (AapSession, как в мосте и AaProbe), а не голый connect.
 * Голое connect/close без рукопожатия вешает сервер 5277, поэтому после TCP попытка идёт до конца:
 * VERSION, TLS, AuthComplete, SDR, открытие каналов (видеофокус NATIVE, видео не идёт), через [HOLD_MS] штатное
 * закрытие (ByeBye, EOF, close). Закрытие ровно на SDR сервер вешает: 85+ с без VERSION_RESPONSE и ручной перезапуск
 * (стенд aa_gap 30.10; поездка 24.10 на noa11y5). Секунду после AuthComplete сервер переживает: следующая сессия через 1-5 с.
 * Возвращается только когда сессия закрылась полностью (onEnd): иначе мост подключился бы поверх неё.
 */
class AaSessionProbe(
    private val loadCreds: () -> AapCredentials,
    private val sd: () -> AapSdOptions,
    private val log: (String, Boolean) -> Unit,
    private val host: String = "127.0.0.1",
    private val port: Int = 5277,
    private val connectTimeoutMs: Int = CONNECT_TIMEOUT_MS,
    private val holdMs: Long = HOLD_MS,
) : ServerProbe {
    private object NoSink : AaVideoSink {
        override fun onCodecConfig(annexB: ByteArray) {}
        override fun onFrame(annexB: ByteArray, ptsUs: Long) {}
    }

    /** Чем кончилась последняя попытка (ошибка подключения или причина конца сессии): для тоста при ERROR. */
    @Volatile var lastDetail: String = ""
        private set

    override fun probeOnce(): ProbeResult {
        lastDetail = ""
        val creds = try {
            loadCreds()
        } catch (e: Throwable) {
            lastDetail = "${e.javaClass.simpleName}: ${e.message}"
            log("SRVCHECK сертификаты не загрузились: $lastDetail", true)
            return ProbeResult.ERROR
        }
        val ended = CountDownLatch(1)
        val endReason = AtomicReference("-")
        val connectError = AtomicReference<IOException?>(null)
        val session = AapSession(
            creds, NoSink, AapOptions(host = host, port = port, sdProvider = sd, videoFocus = false),
            log = { line, _ ->
                // "AA " -> "aa ": LogDiag/logdiag.py ищут маркеры моста ("AA TCP подключено", "AA сервер ... недоступен") подстрокой по всей строке
                log("SRVCHECK | " + (if (line.startsWith("AA ")) "aa " + line.substring(3) else line), false)
            },
            socketFactory = {
                Socket().also { s ->
                    try {
                        s.connect(InetSocketAddress(host, port), connectTimeoutMs)
                    } catch (e: IOException) {
                        connectError.set(e)
                        try {
                            s.close()
                        } catch (_: IOException) {
                        }
                        throw e
                    }
                }
            },
            onEnd = { reason, _ ->
                endReason.set(reason)
                ended.countDown()
            },
        )
        session.start()
        // Пока TCP принят, прерывать нельзя: stop до TLS закрыл бы сокет без ByeBye. Сессия сама ограничена
        // таймаутами (version 10 с, TLS 15 с, bye и EOF ещё несколько секунд), поэтому ждём её конца.
        var establishedAtMs = 0L
        var stopAsked = false
        var interrupted = false
        var polls = 0
        while (true) {
            try {
                if (ended.await(50, TimeUnit.MILLISECONDS)) break
            } catch (_: InterruptedException) {
                interrupted = true      // нить не бросаем: сессия ещё держит сокет
            }
            if (session.established && !stopAsked) {
                val nowMs = System.nanoTime() / 1_000_000
                if (establishedAtMs == 0L) establishedAtMs = nowMs
                if (nowMs - establishedAtMs >= holdMs) {
                    stopAsked = true
                    session.requestStop("проба: сессия отработала")
                }
            }
            if (++polls > MAX_POLLS) {
                log("SRVCHECK сессия не закрылась за ${MAX_POLLS * 50 / 1000} с, выхожу не дожидаясь", true)
                break
            }
        }
        if (interrupted) Thread.currentThread().interrupt()
        val result = classify(connectError.get(), session.connected, session.established, endReason.get())
        lastDetail = connectError.get()?.let { "${it.javaClass.simpleName}: ${it.message}" } ?: endReason.get()
        log(
            "SRVCHECK сессия: connected=${session.connected} established=${session.established} закрытие чистое=${session.exitOk} " +
                "rx=${session.stats.rxFrames} tx=${session.stats.txFrames}, причина: ${endReason.get()}",
            true,
        )
        return result
    }

    companion object {
        const val CONNECT_TIMEOUT_MS = 3000
        /** Сколько держать сессию после AuthComplete: телефон успевает спросить SDR и открыть каналы. */
        const val HOLD_MS = 1000L
        private const val MAX_POLLS = 120 * 20      // 120 с при опросе раз в 50 мс

        /** Итог по тому, докуда дошла сессия. Таймауты рукопожатия = HUNG, всё остальное необычное = ERROR. */
        fun classify(connectError: Throwable?, connected: Boolean, established: Boolean, endReason: String): ProbeResult = when {
            !connected -> when {
                connectError is ConnectException && connectError.message?.contains("refused", ignoreCase = true) == true -> ProbeResult.REFUSED
                connectError is SocketTimeoutException -> ProbeResult.HUNG       // backlog полон: порт не принимает
                else -> ProbeResult.ERROR
            }
            established -> ProbeResult.ALIVE
            endReason.startsWith(AapSession.NO_VERSION_RESPONSE_REASON) || endReason.startsWith("TLS handshake: таймаут") -> ProbeResult.HUNG
            else -> ProbeResult.ERROR
        }
    }
}

/**
 * Проба по запросу (кнопка или открытие экрана): одна попытка в фоновой нити, без серий и повторов.
 * Не стартует при живом мосте и подключённом USB (одноразовый сервер 5277 тогда нужен им) и не параллельно с другой.
 * Попытку, дошедшую до TCP, прервать нельзя, поэтому мост перед подключением ждёт её конца (awaitIdle).
 */
class ManualServerCheck(
    private val probe: ServerProbe,
    private val busy: () -> Refusal?,
    private val log: (String) -> Unit,
) {
    /** Почему пробу не запустили. */
    enum class Refusal { BRIDGE, USB, RUNNING }

    private val lock = ReentrantLock()
    private val idle = lock.newCondition()
    private var running = false

    /** null = проба запущена, onDone позовётся из рабочей нити (detail - текст сбоя, если проба упала исключением); иначе причина отказа. */
    fun start(onDone: (ProbeResult, String?) -> Unit): Refusal? {
        lock.withLock {
            if (running) return Refusal.RUNNING
            busy()?.let { return it }
            running = true
        }
        val t = Thread({
            var result = ProbeResult.ERROR
            var detail: String? = null
            try {
                log("SRVCHECK ручная проба: старт")
                result = probe.probeOnce()
            } catch (e: Throwable) {
                detail = "${e.javaClass.simpleName}: ${e.message}"
                log("SRVCHECK сбой: $detail")
            } finally {
                lock.withLock {
                    running = false
                    idle.signalAll()
                }
            }
            log("SRVCHECK ИТОГ: $result")
            onDone(result, detail)
        }, "aa-srvcheck")
        t.isDaemon = true
        t.start()
        return null
    }

    /** Дождаться конца идущей пробы; false = не закончилась за timeoutMs. */
    fun awaitIdle(timeoutMs: Long): Boolean = lock.withLock {
        var left = TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        var interrupted = false
        while (running && left > 0) {
            try {
                left = idle.awaitNanos(left)
            } catch (_: InterruptedException) {
                interrupted = true
            }
        }
        if (interrupted) Thread.currentThread().interrupt()
        !running
    }
}

/**
 * Пассивная диагностика сервера ГУ по настоящим подключениям моста (AaConnector), сама к серверу не ходит:
 * как долго он подряд отказывает (ECONNREFUSED) и сколько раз подряд принял TCP, но не прислал VERSION_RESPONSE.
 * Короткие отказы (~6 с после ByeBye, пока AA снова слушает порт) норма: решает главный экран (HomeLogic) по порогам.
 * Серия принадлежит одному циклу коннектора: reset() в начале и в конце, старые отказы в новую поездку не попадают.
 */
class ServerFailures(private val now: () -> Long = { System.nanoTime() / 1_000_000 }) {
    @Volatile private var refusedSince = NONE

    /** Когда закончилась последняя установленная сессия (наш ByeBye или обрыв); NONE - в этом цикле такой не было. */
    @Volatile private var lastEndAt = NONE

    /** Подряд принятых по TCP подключений без VERSION_RESPONSE. */
    @Volatile var versionHangs = 0
        private set

    /** Хоть раз за процесс установилась настоящая AA-сессия: сервер работал. Не сбрасывается. */
    @Volatile var worked = false
        private set

    /** Сколько миллисекунд сервер отказывает без перерыва (0 = не отказывает). */
    val refusedForMs: Long get() = refusedSince.let { if (it == NONE) 0L else now() - it }

    fun onRefused() {
        if (refusedSince == NONE) refusedSince = now()
        versionHangs = 0
    }

    /** TCP принят: порт уже не отказывает (дальше решит VERSION_RESPONSE). */
    fun onTcpAccepted() {
        refusedSince = NONE
    }

    fun onNoVersionResponse() {
        refusedSince = NONE
        versionHangs++
    }

    /** Сессия установилась: сервер работает, серии обнуляются. */
    fun onEstablished() {
        reset()
        worked = true
    }

    /** Установленная сессия закончилась (наш ByeBye или обрыв): ближайшие [RELISTEN_MS] отказ - норма, AA снова поднимает порт. */
    fun onSessionEnded() {
        lastEndAt = now()
    }

    /** Наша установленная сессия закончилась меньше [RELISTEN_MS] назад: AA ещё может не слушать порт. */
    fun inRelistenWindow(): Boolean = lastEndAt.let { it != NONE && now() - it < RELISTEN_MS }

    /**
     * Сервер отказывает, и это не окно [RELISTEN_MS] после закрытия нашей же сессии: на свежем старте моста отказ
     * значит, что сервер не запущен. Запас на перезапуск порта нужен только сразу после своего ByeBye.
     */
    val refusedFresh: Boolean
        get() = refusedSince != NONE && (lastEndAt == NONE || refusedSince - lastEndAt >= RELISTEN_MS)

    /**
     * Пора просить пользователя включить сервер (текст заглушки на ГУ): зависания подряд, отказ у сервера, который
     * в этом процессе ещё не работал, отказ вне окна после закрытия своей сессии ([refusedFresh]) или отказ дольше
     * [START_HINT_REFUSED_MS] у работавшего (как HomeLogic.REFUSED_DOWN_MS).
     */
    fun needsStart(): Boolean =
        versionHangs >= START_HINT_HANGS ||
            (refusedSince != NONE && (!worked || refusedFresh || refusedForMs >= START_HINT_REFUSED_MS))

    /** Любой другой исход (голый EOF, TLS и т.п.), начало и конец цикла коннектора. */
    fun reset() {
        refusedSince = NONE
        versionHangs = 0
    }

    private companion object {
        const val NONE = Long.MIN_VALUE
        const val START_HINT_REFUSED_MS = 15_000L
        const val RELISTEN_MS = 10_000L
        const val START_HINT_HANGS = 2
    }
}

/**
 * Проба сервера ГУ: кнопка в «Для разработчиков» (Actions.checkServer) и автопроба при открытии главного экрана.
 * Мост перед подключением ждёт конца идущей пробы.
 */
object AaServerCheck {
    val autoRunning: Boolean? get() = null
    val autoBusy: Boolean get() = false
    fun wantAuto() {}
    fun forgetAuto() {}
    fun autoTick(ctx: Context) {}
    fun start(ctx: Context, onDone: (ProbeResult, String?) -> Unit): ManualServerCheck.Refusal? {
        onDone(ProbeResult.ERROR, "Android Auto retired")
        return null
    }
    fun beforeBridgeConnect() {}
}
