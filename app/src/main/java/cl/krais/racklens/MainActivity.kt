package cl.krais.racklens

import android.app.PendingIntent
import android.content.Intent
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.krais.racklens.nfc.NfcQrHelper
import cl.krais.racklens.ui.RackLensViewModel
import cl.krais.racklens.ui.screens.RackLensScreen
import cl.krais.racklens.ui.theme.KraisTheme

class MainActivity : ComponentActivity() {

    private val viewModel: RackLensViewModel by viewModels()
    private var nfcAdapter: NfcAdapter? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        nfcAdapter = NfcAdapter.getDefaultAdapter(this)
        handleIncomingIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            KraisTheme(themeMode = state.settings.themeMode) {
                RackLensScreen(viewModel = viewModel)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        enableNfcForegroundDispatch()
    }

    override fun onPause() {
        super.onPause()
        runCatching { nfcAdapter?.disableForegroundDispatch(this) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun enableNfcForegroundDispatch() {
        val adapter = nfcAdapter ?: return
        if (!adapter.isEnabled) return
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, javaClass).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        )
        runCatching { adapter.enableForegroundDispatch(this, pendingIntent, null, null) }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        val isNfcOrView = action == NfcAdapter.ACTION_NDEF_DISCOVERED ||
            action == NfcAdapter.ACTION_TAG_DISCOVERED ||
            action == NfcAdapter.ACTION_TECH_DISCOVERED ||
            action == Intent.ACTION_VIEW

        if (!isNfcOrView) return

        val pendingWriteUri = viewModel.uiState.value.pendingNfcWriteUri
        if (!pendingWriteUri.isNullOrBlank()) {
            val tag = NfcQrHelper.extractTagFromIntent(intent)
            if (tag != null) {
                val res = NfcQrHelper.writeNdefTag(tag, pendingWriteUri)
                viewModel.setPendingNfcWriteUri(null)
                res.onSuccess {
                    viewModel.showToast("✅ Etiqueta NFC grabada correctamente")
                }.onFailure { err ->
                    viewModel.showToast("Error al grabar NFC: ${err.message}")
                }
                return
            }
        }

        val payload = NfcQrHelper.extractNdefPayload(intent)
        if (!payload.isNullOrBlank()) {
            val matched = viewModel.handleDeepLinkOrNfc(payload)
            if (!matched && action != Intent.ACTION_VIEW) {
                viewModel.showToast("Tag NFC detectado ($payload) sin rack vinculado")
            }
        }
    }
}
