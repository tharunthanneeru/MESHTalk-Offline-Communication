package com.example.meshtalk.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.meshtalk.R

data class Device(val name: String, val address: String)

class DeviceAdapter(
    private val devices: MutableList<Device>,
    private val onDeviceClicked: (Device) -> Unit
) : RecyclerView.Adapter<DeviceAdapter.DeviceViewHolder>() {

    inner class DeviceViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val nameTextView: TextView = itemView.findViewById(R.id.deviceName)
        private val addressTextView: TextView = itemView.findViewById(R.id.deviceAddress)

        fun bind(device: Device) {
            nameTextView.text = device.name
            addressTextView.text = device.address
            // Set the click listener on the entire item view
            itemView.setOnClickListener { onDeviceClicked(device) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DeviceViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_device, parent, false)
        return DeviceViewHolder(view)
    }

    override fun getItemCount(): Int = devices.size

    override fun onBindViewHolder(holder: DeviceViewHolder, position: Int) {
        holder.bind(devices[position])
    }

    fun addDevice(name: String, address: String) {
        if (devices.none { it.address == address }) {
            devices.add(Device(name, address))
            notifyItemInserted(devices.size - 1)
        }
    }
}