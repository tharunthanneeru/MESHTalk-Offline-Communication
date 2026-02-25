package com.example.meshtalk.ui.discovery

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.fragment.app.Fragment
import com.example.meshtalk.R
import com.example.meshtalk.bluetooth.BluetoothSocketManager


@SuppressLint("MissingPermission")
class DiscoveryFragment : Fragment() {

    private var bluetoothAdapter: BluetoothAdapter? = null
    private lateinit var listView: ListView
    private lateinit var statusText: TextView
    private val deviceList = mutableListOf<BluetoothDevice>()
    private lateinit var adapter: ArrayAdapter<String>

    private val REQUEST_PERMISSIONS = 1
    private val REQUEST_ENABLE_BT = 2
    private val REQUEST_DISCOVERABLE_BT = 3

    // Track pending devices waiting for UUID verification
    private val pendingDevices = mutableMapOf<String, PendingDeviceInfo>()
    private val handler = Handler(Looper.getMainLooper())
    
    // Timeout and retry configuration
    private val UUID_TIMEOUT_MS = 10000L // 10 seconds timeout
    private val MAX_RETRY_COUNT = 2

    data class PendingDeviceInfo(
        val device: BluetoothDevice,
        var retryCount: Int = 0,
        var isVerified: Boolean = false
    )

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    device?.let { handleDeviceFound(it) }
                }
                BluetoothDevice.ACTION_UUID -> {
                    val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                    }
                    val uuids = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableArrayExtra(BluetoothDevice.EXTRA_UUID, ParcelUuid::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableArrayExtra(BluetoothDevice.EXTRA_UUID)
                    }
                    
                    device?.let { d ->
                        pendingDevices[d.address]?.let { info ->
                            if (!info.isVerified) {
                                uuids?.forEach { uuid ->
                                    if (uuid.toString().lowercase() == BluetoothSocketManager.APP_UUID.toString().lowercase()) {
                                        info.isVerified = true
                                        addDeviceToList(d, isVerified = true)
                                    }
                                }
                            }
                        }
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    val meshtalkCount = deviceList.count { pendingDevices[it.address]?.isVerified == true }
                    statusText.text = "Status: Discovery Finished. Found ${deviceList.size} devices ($meshtalkCount MESHTalk)."
                }
            }
        }
    }

    private fun handleDeviceFound(device: BluetoothDevice) {
        if (deviceList.any { it.address == device.address }) return
        
        val deviceClass = device.bluetoothClass?.majorDeviceClass
        val isPhone = deviceClass == BluetoothClass.Device.Major.PHONE
        val isUncategorized = deviceClass == BluetoothClass.Device.Major.UNCATEGORIZED
        val isComputer = deviceClass == BluetoothClass.Device.Major.COMPUTER
        
        // Some devices report as null class during initial discovery
        if (deviceClass == null || isPhone || isUncategorized || isComputer) {
            // Add to list immediately so user sees discovery is working
            addDeviceToList(device, isVerified = false)
            
            // Start UUID verification
            if (!pendingDevices.containsKey(device.address)) {
                pendingDevices[device.address] = PendingDeviceInfo(device)
                startUuidTimeout(device.address)
                device.fetchUuidsWithSdp()
            }
        }
    }

    private fun startUuidTimeout(deviceAddress: String) {
        handler.postDelayed({
            val pendingInfo = pendingDevices[deviceAddress]
            if (pendingInfo != null && !pendingInfo.isVerified) {
                if (pendingInfo.retryCount < MAX_RETRY_COUNT) {
                    pendingInfo.retryCount++
                    pendingInfo.device.fetchUuidsWithSdp()
                    startUuidTimeout(deviceAddress)
                }
            }
        }, UUID_TIMEOUT_MS)
    }

    private fun addDeviceToList(device: BluetoothDevice, isVerified: Boolean) {
        val address = device.address
        val index = deviceList.indexOfFirst { it.address == address }
        
        if (index != -1) {
            deviceList[index] = device
            if (isVerified) {
                pendingDevices[address]?.isVerified = true
            }
            refreshAdapter()
        } else {
            deviceList.add(device)
            if (isVerified) {
                pendingDevices[address]?.isVerified = true
            }
            refreshAdapter()
        }
        
        val meshtalkCount = deviceList.count { pendingDevices[it.address]?.isVerified == true }
        statusText.text = "Status: Found ${deviceList.size} devices ($meshtalkCount MESHTalk)"
    }

    private fun refreshAdapter() {
        adapter.clear()
        for (device in deviceList) {
            val isVerified = pendingDevices[device.address]?.isVerified ?: false
            val name = device.name ?: "Unknown Device"
            val label = if (isVerified) " [MESHTalk User]" else ""
            adapter.add("$name$label\n${device.address}")
        }
        adapter.notifyDataSetChanged()
    }


    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        val view = inflater.inflate(R.layout.fragment_discovery, container, false)

        listView = view.findViewById(R.id.listDevices)
        statusText = view.findViewById(R.id.tvStatus)
        val btnDiscover = view.findViewById<Button>(R.id.btnDiscover)
        val btnWaitForConnection = view.findViewById<Button>(R.id.btnWaitForConnection)

        val bluetoothManager = requireActivity().getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothAdapter = bluetoothManager.adapter

        if (bluetoothAdapter == null) {
            Toast.makeText(requireContext(), "This device does not support Bluetooth", Toast.LENGTH_LONG).show()
            btnDiscover.isEnabled = false
            btnWaitForConnection.isEnabled = false
            return view
        }

        adapter = ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1)
        listView.adapter = adapter

        btnDiscover.setOnClickListener { startDiscovery() }

        btnWaitForConnection.setOnClickListener {
            if (!checkAndRequestPermissions()) {
                return@setOnClickListener
            }
            if (BluetoothSocketManager.currentStatus.startsWith("CONNECTED")) {
                Toast.makeText(requireContext(), "A connection is already active.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            
            val discoverableIntent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
                putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
            }
            startActivityForResult(discoverableIntent, REQUEST_DISCOVERABLE_BT)
        }

        listView.setOnItemClickListener { _, _, position, _ ->
            try {
                if (ActivityCompat.checkSelfPermission(requireContext(), Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED) {
                    bluetoothAdapter?.cancelDiscovery()
                }
                val device = deviceList[position]
                statusText.text = "Status: Connecting to ${device.name ?: "User"}..."
                BluetoothSocketManager.connectToDevice(device)
            } catch (e: Exception) {
                Toast.makeText(requireContext(), "Error connecting: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }

        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothDevice.ACTION_UUID)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        
        // Use RECEIVER_EXPORTED for system broadcasts on API 33+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
             requireActivity().registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
             requireActivity().registerReceiver(receiver, filter)
        }

        return view
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_ENABLE_BT && resultCode == Activity.RESULT_OK) {
            Toast.makeText(requireContext(), "Bluetooth enabled.", Toast.LENGTH_SHORT).show()
        }
        if (requestCode == REQUEST_DISCOVERABLE_BT && resultCode != Activity.RESULT_CANCELED) {
            statusText.text = "Status: Waiting for MESHTalk User..."
            BluetoothSocketManager.startServer()
        }
    }

    private fun checkAndRequestPermissions(): Boolean {
        val requiredPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_ADVERTISE
            )
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

        val missingPermissions = requiredPermissions.filter {
            ContextCompat.checkSelfPermission(requireContext(), it) != PackageManager.PERMISSION_GRANTED
        }

        if (missingPermissions.isNotEmpty()) {
            requestPermissions(missingPermissions.toTypedArray(), REQUEST_PERMISSIONS)
            return false
        }

        if (bluetoothAdapter?.isEnabled == false) {
            try {
                val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
                startActivityForResult(enableBtIntent, REQUEST_ENABLE_BT)
            } catch (e: SecurityException) {
                Toast.makeText(requireContext(), "Permission denied to enable Bluetooth", Toast.LENGTH_SHORT).show()
            }
            return false
        }
        
        // Check if Location is enabled (required for discovery on many devices)
        val locationManager = requireContext().getSystemService(Context.LOCATION_SERVICE) as LocationManager
        if (!LocationManagerCompat.isLocationEnabled(locationManager)) {
            Toast.makeText(requireContext(), "Please enable Location Services for discovery to work.", Toast.LENGTH_LONG).show()
            // Optionally open location settings, but showing a toast is a good first step.
        }

        return true
    }

    private fun startDiscovery() {
        if (!checkAndRequestPermissions()) {
            return
        }

        try {
            if (bluetoothAdapter?.isDiscovering == true) {
                bluetoothAdapter?.cancelDiscovery()
            }
            adapter.clear()
            deviceList.clear()
            pendingDevices.clear()
            handler.removeCallbacksAndMessages(null)
            
            statusText.text = "Status: Searching for devices..."
            val started = bluetoothAdapter?.startDiscovery() ?: false
            if (!started) {
                statusText.text = "Status: Failed to start discovery."
            }
        } catch (e: SecurityException) {
            Toast.makeText(requireContext(), "Permission denied for discovery", Toast.LENGTH_SHORT).show()
        }
    }


    override fun onDestroyView() {
        super.onDestroyView()
        handler.removeCallbacksAndMessages(null)
        try {
            requireActivity().unregisterReceiver(receiver)
        } catch (e: Exception) {}
    }
}
