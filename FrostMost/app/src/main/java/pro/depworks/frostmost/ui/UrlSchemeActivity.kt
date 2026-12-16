package pro.depworks.frostmost.ui

import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.Composable
import pro.depworks.frostmost.handler.ImportClassifier
import pro.depworks.frostmost.ui.base.BaseComponentActivity
import pro.depworks.frostmost.ui.main.MainActivity
import pro.depworks.frostmost.ui.main.deepLinkExtra
import pro.depworks.frostmost.ui.main.sharedTextExtra

/**
 * Entry for `<scheme>://install-sub?url=...`, `install-config` and shared text. It only validates the
 * address and hands it to [MainActivity], which asks, imports and reports; nothing is imported here and
 * no address is logged.
 */
class UrlSchemeActivity : BaseComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A recreated activity must not send the same link twice.
        if (savedInstanceState == null) {
            val link = linkFrom(intent)
            val target = Intent(this, MainActivity::class.java)
            val routing = routingLink(intent)
            if (routing != null) {
                target.putExtra(MainActivity.EXTRA_IMPORT_ROUTING_LINK, routing)
            } else {
                val split = splitLink(intent)
                if (split != null) {
                    target.putExtra(MainActivity.EXTRA_IMPORT_SPLIT_LINK, split)
                } else {
                    target.putExtra(MainActivity.EXTRA_IMPORT_LINK, link)
                }
            }
            startActivity(target)
        }
        finish()
    }

    @Composable
    override fun ScreenContent() {
    }

    /** The validated address, or "" when the intent holds no acceptable link. */
    private fun linkFrom(source: Intent): String = when (source.action) {
        // Shared text keeps its old reach: the home screen classifies it (subscription, servers, rules).
        Intent.ACTION_SEND ->
            if (source.type == "text/plain") sharedTextExtra(source.getStringExtra(Intent.EXTRA_TEXT)) else ""
        Intent.ACTION_VIEW -> {
            val data = source.data
            // New payload hosts (add/crypt/routing/split) carry their link Base64URL-encoded in the
            // path; the old install-config/install-sub contract stays on the `url` query parameter.
            // add/crypt validate the transported address like install-config; routing and split are
            // handed to [routingLink] and [splitLink] respectively.
            when (data?.host) {
                ImportClassifier.HOST_ADD, ImportClassifier.HOST_CRYPT ->
                    ImportClassifier.parseImportPayloadDeepLink(data?.scheme, data?.host, data?.encodedPath).orEmpty()
                in ImportClassifier.payloadHosts ->
                    ImportClassifier.parsePayloadDeepLink(data?.scheme, data?.host, data?.encodedPath).orEmpty()
                else -> deepLinkExtra(data?.host, data?.getQueryParameter("url"), data?.fragment)
            }
        }
        else -> ""
    }

    /** The validated http(s) URL a `routing` deep link downloads its ruleset from, or null when none. */
    private fun routingLink(source: Intent): String? =
        if (source.action == Intent.ACTION_VIEW) {
            val data = source.data
            ImportClassifier.parseRoutingDeepLink(data?.scheme, data?.host, data?.encodedPath)
        } else null

    /** The validated http(s) URL a `split` deep link downloads its app-bypass list from, or null when none. */
    private fun splitLink(source: Intent): String? =
        if (source.action == Intent.ACTION_VIEW) {
            val data = source.data
            ImportClassifier.parseSplitDeepLink(data?.scheme, data?.host, data?.encodedPath)
        } else null
}
