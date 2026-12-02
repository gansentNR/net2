package com.netrunner.scanner

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.ConnectException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicInteger

data class SubnetInfo(val address: Inet4Address, val prefix: Int)

/**
 * Реальный сканер локальной сети без root и без хаба умного дома.
 *
 * Ограничения платформы Android (честно, без приукрашивания):
 *  - Начиная с Android 10 приложениям закрыт прямой доступ к ARP-таблице,
 *    поэтому точный MAC-адрес/производителя устройства штатно получить нельзя.
 *  - Обнаружение "живости" хоста идёт через ICMP (isReachable) + пробник
 *    по частым портам (80/443/22/554/9100 и т.д.). Устройства, которые не
 *    отвечают ни на ping, ни на один из этих портов, могут быть пропущены.
 *  - Тип устройства — эвристика по открытому порту, не точный факт.
 */
object NetworkScanner {

    private val PORT_LABELS = mapOf(
        80 to "Веб-интерфейс",
        443 to "Веб-интерфейс (HTTPS)",
        8080 to "Веб-сервис",
        22 to "SSH / Linux",
        23 to "Telnet-устройство",
        554 to "Камера (RTSP)",
        631 to "Принтер (IPP)",
        9100 to "Принтер",
        445 to "Windows-устройство",
        139 to "Windows-устройство",
        62078 to "Apple-устройство"
    )
    private val PORTS = PORT_LABELS.keys.toList()

    fun getSubnetInfo(context: Context): SubnetInfo? {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return null
        val network = cm.activeNetwork ?: return null
        val lp = cm.getLinkProperties(network) ?: return null
        val linkAddr = lp.linkAddresses.firstOrNull { it.address is Inet4Address } ?: return null
        return SubnetInfo(linkAddr.address as Inet4Address, linkAddr.prefixLength)
    }

    private fun hostRange(info: SubnetInfo): List<String> {
        // Ради скорости сканируем не шире сегмента /24, даже если реальная подсеть больше.
        val effectivePrefix = maxOf(info.prefix, 24)
        val ipInt = ByteBuffer.wrap(info.address.address).int
        val mask = -1 shl (32 - effectivePrefix)
        val networkBase = ipInt and mask
        val hostCount = (1 shl (32 - effectivePrefix)) - 2
        val list = mutableListOf<String>()
        for (h in 1..hostCount) {
            val hostIpInt = networkBase + h
            val bytes = ByteBuffer.allocate(4).putInt(hostIpInt).array()
            InetAddress.getByAddress(bytes).hostAddress?.let { list.add(it) }
        }
        return list
    }

    suspend fun scan(
        context: Context,
        onFound: (Device) -> Unit,
        onProgress: (Int, Int) -> Unit,
        onDone: () -> Unit
    ) = withContext(Dispatchers.IO) {
        val info = getSubnetInfo(context)
        if (info == null) {
            onDone()
            return@withContext
        }
        val hosts = hostRange(info)
        val total = hosts.size
        val doneCounter = AtomicInteger(0)
        val semaphore = Semaphore(32)

        val jobs = hosts.map { ip ->
            async {
                semaphore.withPermit {
                    probeHost(ip)?.let { onFound(it) }
                }
                onProgress(doneCounter.incrementAndGet(), total)
            }
        }
        jobs.awaitAll()
        onDone()
    }

    private fun probeHost(ip: String): Device? {
        val start = System.currentTimeMillis()
        var alive = false
        var openPort = -1

        try {
            if (InetAddress.getByName(ip).isReachable(250)) alive = true
        } catch (_: Exception) { /* ICMP недоступен — попробуем порты ниже */ }

        for (port in PORTS) {
            if (alive && openPort != -1) break
            try {
                Socket().use { s ->
                    s.connect(InetSocketAddress(ip, port), 150)
                    alive = true
                    openPort = port
                }
            } catch (_: ConnectException) {
                // Порт закрыт, но хост ответил отказом соединения — значит, он есть в сети.
                alive = true
            } catch (_: Exception) {
                // Таймаут/недоступность — пробуем следующий порт.
            }
        }

        if (!alive) return null
        val elapsed = System.currentTimeMillis() - start
        val hostname = try {
            val h = InetAddress.getByName(ip).hostName
            if (h == ip) "неизвестно" else h
        } catch (_: Exception) { "неизвестно" }
        val type = PORT_LABELS[openPort] ?: "неизвестное устройство"
        return Device(ip, hostname, elapsed, type)
    }
}
