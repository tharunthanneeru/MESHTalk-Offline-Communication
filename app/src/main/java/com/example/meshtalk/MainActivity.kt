package com.example.meshtalk

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.ui.setupWithNavController
import com.example.meshtalk.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController

    private val navigationReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == MESHTalkApp.ACTION_NAVIGATE_TO_MESSAGES) {
                navController.navigate(R.id.navigation_messages)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navHostFragment = supportFragmentManager
            .findFragmentById(R.id.nav_host_fragment_activity_main) as NavHostFragment
        navController = navHostFragment.navController

        binding.navView.setupWithNavController(navController)

        // Register the receiver to listen for navigation events
        val filter = IntentFilter(MESHTalkApp.ACTION_NAVIGATE_TO_MESSAGES)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(navigationReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(navigationReceiver, filter)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // Unregister the receiver to avoid memory leaks
        unregisterReceiver(navigationReceiver)
    }

    override fun onResume() {
        super.onResume()
        // When returning to MainActivity, restore the global callbacks to ensure reconnections are handled.
        (application as MESHTalkApp).setupGlobalBluetoothCallbacks()
    }
}
