package pro.depworks.frostmost.ui.shortcut

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import pro.depworks.frostmost.ui.base.HelperBaseComponentActivity
import pro.depworks.frostmost.ui.main.MainActivity
import pro.depworks.frostmost.ui.main.sharedTextExtra

/** Scans a code and hands it to [MainActivity], which imports and reports it like a link: a subscription needs the network. */
class ScScannerActivity : HelperBaseComponentActivity() {

    @Composable
    override fun ScreenContent() {
        LaunchedEffect(Unit) {
            importQRcode()
        }
    }

    private fun importQRcode() {
        launchQRCodeScanner { scanResult ->
            if (scanResult != null) startActivity(importIntent(this, scanResult))
            finish()
        }
    }

    internal companion object {
        fun importIntent(context: Context, scanned: String): Intent =
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_IMPORT_LINK, sharedTextExtra(scanned))
    }
}
