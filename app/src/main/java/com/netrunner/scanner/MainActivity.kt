package com.netrunner.scanner

import android.os.Bundle
import android.widget.Button
import android.widget.ProgressBar
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var tvNetInfo: TextView
    private lateinit var tvStatus: TextView
    private lateinit var btnScan: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var rvDevices: RecyclerView
    private val adapter = DeviceAdapter()
    private val scope = CoroutineScope(Dispatchers.Main)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvNetInfo = findViewById(R.id.tvNetInfo)
        tvStatus = findViewById(R.id.tvStatus)
        btnScan = findViewById(R.id.btnScan)
        progressBar = findViewById(R.id.progressBar)
        rvDevices = findViewById(R.id.rvDevices)

        rvDevices.layoutManager = LinearLayoutManager(this)
        rvDevices.adapter = adapter

        showNetworkInfo()
        btnScan.setOnClickListener { startScan() }
    }

    private fun showNetworkInfo() {
        val info = NetworkScanner.getSubnetInfo(this)
        tvNetInfo.text = if (info != null) {
            "IP устройства: ${info.address.hostAddress} / Маска: /${info.prefix}"
        } else {
            "Нет подключения к Wi-Fi сети"
        }
    }

    private fun startScan() {
        adapter.clear()
        btnScan.isEnabled = false
        progressBar.progress = 0
        tvStatus.text = "Инициализация сканирования..."
        showNetworkInfo()

        scope.launch {
            NetworkScanner.scan(
                context = this@MainActivity,
                onFound = { device ->
                    runOnUiThread { adapter.add(device) }
                },
                onProgress = { done, total ->
                    runOnUiThread {
                        progressBar.max = total
                        progressBar.progress = done
                        tvStatus.text = "Проверено $done из $total · найдено ${adapter.itemCount}"
                    }
                },
                onDone = {
                    runOnUiThread {
                        btnScan.isEnabled = true
                        tvStatus.text = "Сканирование завершено. Найдено устройств: ${adapter.itemCount}"
                    }
                }
            )
        }
    }
}
