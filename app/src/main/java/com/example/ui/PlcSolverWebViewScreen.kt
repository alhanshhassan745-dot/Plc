package com.example.ui

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.theme.JetBrainsMonoFontFamily

private class PlcWebBridge(
  private val context: Context,
  private val getWebView: () -> WebView?,
  private val onSolutionBuiltCallback: (String, String, String, String, String) -> Unit,
) {
  @JavascriptInterface
  fun onSolutionBuilt(
    equation: String,
    university: String,
    studentName: String,
    supervisorName: String,
    reportDate: String,
  ) {
    onSolutionBuiltCallback(equation, university, studentName, supervisorName, reportDate)
  }

  @JavascriptInterface
  fun printPdf(jobName: String) {
    val webView = getWebView() ?: return
    webView.post {
      val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return@post
      val adapter = webView.createPrintDocumentAdapter(jobName.ifBlank { "PLC_Solution_Report" })
      val attributes =
        PrintAttributes.Builder()
          .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
          .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
          .build()
      printManager.print(jobName.ifBlank { "PLC_Solution_Report" }, adapter, attributes)
    }
  }
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlcSolverWebViewScreen(
  deviceCode: String,
  statusLabel: String,
  isAdmin: Boolean,
  onOpenAdmin: () -> Unit,
  onRecordSubmission: (String, String, String, String, String) -> Unit,
  onSignOut: () -> Unit,
) {
  val context = LocalContext.current
  var webViewRef by remember { mutableStateOf<WebView?>(null) }
  var canGoBackInWeb by remember { mutableStateOf(false) }

  BackHandler(enabled = canGoBackInWeb) {
    webViewRef?.goBack()
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Column {
            Text(
              text = "PLC Solver",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
            Row(
              verticalAlignment = Alignment.CenterVertically,
              modifier =
                Modifier.clickable {
                  val clipboard =
                    context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                  clipboard.setPrimaryClip(ClipData.newPlainText("PLC Device Code", deviceCode))
                  Toast.makeText(context, "تم نسخ رمز الجهاز: $deviceCode", Toast.LENGTH_SHORT)
                    .show()
                },
            ) {
              Text(
                text = deviceCode,
                fontFamily = JetBrainsMonoFontFamily,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Icon(
                imageVector = Icons.Filled.ContentCopy,
                contentDescription = "نسخ رمز الجهاز",
                modifier = Modifier.size(12.dp),
                tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
              )
            }
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primary,
            titleContentColor = MaterialTheme.colorScheme.onPrimary,
            actionIconContentColor = MaterialTheme.colorScheme.onPrimary,
          ),
        actions = {
          Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.padding(end = 6.dp),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Filled.Verified,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(14.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text(
                text = statusLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
              )
            }
          }

          if (isAdmin) {
            FilledTonalButton(
              onClick = onOpenAdmin,
              shape = RoundedCornerShape(10.dp),
              modifier = Modifier.padding(end = 4.dp).testTag("open_admin_panel_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.AdminPanelSettings,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(4.dp))
              Text("الإدارة", style = MaterialTheme.typography.labelLarge)
            }
          }

          IconButton(
            onClick = onSignOut,
            modifier = Modifier.testTag("sign_out_plc_button"),
          ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "تسجيل الخروج")
          }
        },
      )
    }
  ) { innerPadding ->
    Column(
      modifier =
        Modifier.fillMaxSize()
          .background(MaterialTheme.colorScheme.background)
          .padding(innerPadding),
      verticalArrangement = Arrangement.Top,
    ) {
      AndroidView(
        modifier = Modifier.fillMaxSize().testTag("plc_webview"),
        factory = { ctx ->
          WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false

            webChromeClient = WebChromeClient()
            webViewClient =
              object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                  canGoBackInWeb = view?.canGoBack() == true
                }
              }

            addJavascriptInterface(
              PlcWebBridge(
                context = ctx,
                getWebView = { this },
                onSolutionBuiltCallback = onRecordSubmission,
              ),
              "AndroidBridge",
            )

            loadUrl("file:///android_asset/plc_solver.html")
            webViewRef = this
          }
        },
        update = { webView ->
          canGoBackInWeb = webView.canGoBack()
        },
      )
    }
  }
}
