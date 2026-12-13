package dlxs.cloude.r50i

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import dlxs.cloude.r50i.bluetooth.SoundcoreBluetoothManager
import dlxs.cloude.r50i.ui.SoundcoreDashboard
import dlxs.cloude.r50i.ui.SoundcoreTheme

class MainActivity : ComponentActivity() {
    private lateinit var btManager: SoundcoreBluetoothManager

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        btManager.connect()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        btManager = SoundcoreBluetoothManager(applicationContext)

        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onResume(owner: LifecycleOwner) {
                if (btManager.hasRequiredPermissions()) {
                    btManager.connect()
                } else {
                    permissionLauncher.launch(btManager.requiredPermissions())
                }
            }

            override fun onPause(owner: LifecycleOwner) {
                btManager.disconnect()
            }
        })

        setContent {
            SoundcoreTheme {
                val state by btManager.uiState.collectAsState()
                SoundcoreDashboard(
                    connectionState = state,
                    onRequestPermissions = {
                        permissionLauncher.launch(btManager.requiredPermissions())
                    },
                    onOpenBluetoothSettings = {
                        startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                    },
                    onRefreshOrConnect = {
                        if (state is dlxs.cloude.r50i.bluetooth.ConnectionUiState.Connected) {
                            btManager.refreshState()
                        } else {
                            btManager.connect()
                        }
                    },
                    onApplyEq = btManager::applyEqualizer,
                    onSetGamingMode = btManager::setGamingMode,
                    onSetPromptTones = btManager::setPromptTones,
                    onRemapTouch = btManager::remapTouchButton,
                    onRingEarbud = btManager::setFindEarbud
                )
            }
        }
    }
}
