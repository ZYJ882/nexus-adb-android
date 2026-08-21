package app.nexus.adb

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput

/** Handles only explicit notification actions created by PairingDiscoveryService. */
class PairingNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            PairingDiscoveryService.ACTION_STOP -> PairingDiscoveryService.stop(context)
            PairingDiscoveryService.ACTION_SUBMIT_CODE -> {
                val reply = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(PairingDiscoveryService.REMOTE_INPUT_PAIRING_CODE)
                    ?.toString()
                    .orEmpty()
                PairingDiscoveryService.submitCode(context, reply)
            }
        }
    }
}
