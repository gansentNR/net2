package com.netrunner.scanner

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class DeviceAdapter : RecyclerView.Adapter<DeviceAdapter.VH>() {

    private val items = mutableListOf<Device>()

    fun add(device: Device) {
        items.add(device)
        notifyItemInserted(items.size - 1)
    }

    fun clear() {
        val size = items.size
        items.clear()
        notifyItemRangeRemoved(0, size)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_device, parent, false)
        return VH(view)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount() = items.size

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        private val tvIp: TextView = view.findViewById(R.id.tvIp)
        private val tvDetail: TextView = view.findViewById(R.id.tvDetail)

        fun bind(device: Device) {
            tvIp.text = device.ip
            tvDetail.text = "${device.hostname} · ${device.type} · ${device.responseMs} мс"
        }
    }
}
