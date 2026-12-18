package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DeviceCustomer
import com.example.data.PlcRepository
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivationGateScreen(
  deviceCode: String,
  deviceCustomer: DeviceCustomer?,
  adminWhatsApp: String,
  restoreError: String?,
  actionMessage: String?,
  onVerifyCode: (String) -> Unit,
  onClearError: () -> Unit,
  onRefreshStatus: () -> Unit,
  onSignOut: () -> Unit,
) {
  val context = LocalContext.current
  var enteredCode by remember { mutableStateOf("") }

  fun copyDeviceCode() {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("PLC Device Code", deviceCode))
    Toast.makeText(context, "تم نسخ رمز الجهاز: $deviceCode", Toast.LENGTH_SHORT).show()
  }

  fun openWhatsAppForActivation() {
    val message =
      "السلام عليكم ورحمة الله وبركاته أستاذ حسان الحنش بدي تفعل تطبيق وهذا رمز الجهاز:\n" +
        "$deviceCode\n\n" +
        "رمز التفعيل:"
    val cleanNumber = adminWhatsApp.filter { it.isDigit() }.ifBlank { PlcRepository.ADMIN_WHATSAPP_NUMBER }
    val url = "https://wa.me/$cleanNumber?text=${Uri.encode(message)}"
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    try {
      context.startActivity(intent)
    } catch (_: Exception) {
      Toast.makeText(context, "تعذر فتح تطبيق واتساب، تم نسخ رمز الجهاز.", Toast.LENGTH_SHORT).show()
      copyDeviceCode()
    }
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Text(
            text = "تفعيل تطبيق PLC Solver",
            style = MaterialTheme.typography.titleLarge,
          )
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primary,
            titleContentColor = MaterialTheme.colorScheme.onPrimary,
            actionIconContentColor = MaterialTheme.colorScheme.onPrimary,
          ),
        actions = {
          IconButton(
            onClick = onRefreshStatus,
            modifier = Modifier.testTag("refresh_activation_button"),
          ) {
            Icon(Icons.Filled.Refresh, contentDescription = "تحديث حالة التفعيل")
          }
          IconButton(
            onClick = onSignOut,
            modifier = Modifier.testTag("sign_out_gate_button"),
          ) {
            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "تسجيل الخروج")
          }
        },
      )
    }
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(MaterialTheme.colorScheme.background)
          .padding(innerPadding)
          .verticalScroll(rememberScrollState())
          .padding(16.dp),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().widthIn(max = 560.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        // Header Lock Status Card
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Lock,
              contentDescription = "التطبيق بانتظار التفعيل",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(44.dp),
            )
            Text(
              text = "رمز الجهاز الثابت الخاص بهاتفك",
              style = MaterialTheme.typography.titleLarge,
              textAlign = TextAlign.Center,
            )
            Text(
              text =
                "هذا الرقم من 9 أرقام ثابت ومرتبط بهاتفك فقط ولا يتغير حتى لو تم حذف التطبيق أو مسح البيانات. اضغط عليه لنسخه أو أرسله مباشرة عبر واتساب للأستاذ حسان الحنش لتفعيل حسابك.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )

            // Clickable 9-digit deterministic Device Code box
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .clip(RoundedCornerShape(16.dp))
                  .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                  .border(
                    width = 1.5.dp,
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(16.dp),
                  )
                  .clickable { copyDeviceCode() }
                  .padding(vertical = 18.dp, horizontal = 16.dp)
                  .testTag("device_code_box"),
              contentAlignment = Alignment.Center,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
              ) {
                Text(
                  text = deviceCode,
                  fontFamily = JetBrainsMonoFontFamily,
                  fontWeight = FontWeight.Bold,
                  fontSize = 30.sp,
                  letterSpacing = 3.sp,
                  color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(12.dp))
                Icon(
                  imageVector = Icons.Filled.ContentCopy,
                  contentDescription = "نسخ رمز الجهاز",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(22.dp),
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              OutlinedButton(
                onClick = { copyDeviceCode() },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(50.dp).testTag("copy_device_code_button"),
              ) {
                Icon(
                  imageVector = Icons.Filled.ContentCopy,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("نسخ الرمز", style = MaterialTheme.typography.labelLarge)
              }

              Button(
                onClick = { openWhatsAppForActivation() },
                shape = RoundedCornerShape(12.dp),
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF16A34A),
                    contentColor = Color.White,
                  ),
                modifier =
                  Modifier.weight(1.4f).height(50.dp).testTag("whatsapp_send_code_button"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Filled.Send,
                  contentDescription = null,
                  modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("إرسال عبر واتساب", style = MaterialTheme.typography.labelLarge)
              }
            }
          }
        }

        // Server Status Info
        if (deviceCustomer != null && deviceCustomer.activated && !deviceCustomer.isEffectivelyActive()) {
          Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors =
              CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer
              ),
          ) {
            Text(
              text = "انتهت مدة التفعيل السابقة لهذا الجهاز (${deviceCustomer.plan.arabicLabel}). يرجى مراسلة الإدارة للتجديد.",
              color = MaterialTheme.colorScheme.onTertiaryContainer,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.padding(14.dp),
              textAlign = TextAlign.Center,
            )
          }
        }

        if (actionMessage != null) {
          Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors =
              CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer
              ),
          ) {
            Text(
              text = actionMessage,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              style = MaterialTheme.typography.bodyMedium,
              modifier = Modifier.padding(14.dp),
              textAlign = TextAlign.Center,
            )
          }
        }

        // Restore or Manual Activation Code Entry Card
        Card(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(20.dp),
          colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
          elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        ) {
          Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Filled.Key,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(22.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "إدخال أو استعادة رمز التفعيل",
                style = MaterialTheme.typography.titleMedium,
              )
            }

            Text(
              text =
                "عند تفعيل جهازك من الإدارة سيُفتح التطبيق تلقائياً، أو يمكنك لصق رمز التفعيل المُرسل لك عبر واتساب هنا:",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
              value = enteredCode,
              onValueChange = {
                enteredCode = it
                onClearError()
              },
              label = { Text("رمز التفعيل (مثال: PLC-1Y-123456)") },
              singleLine = true,
              shape = RoundedCornerShape(12.dp),
              modifier = Modifier.fillMaxWidth().testTag("activation_code_input"),
            )

            if (restoreError != null) {
              Text(
                text = restoreError,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
              )
            }

            Button(
              onClick = { onVerifyCode(enteredCode) },
              enabled = enteredCode.isNotBlank(),
              shape = RoundedCornerShape(12.dp),
              colors =
                ButtonDefaults.buttonColors(
                  containerColor = MaterialTheme.colorScheme.secondary
                ),
              modifier =
                Modifier.fillMaxWidth().height(50.dp).testTag("activate_code_submit_button"),
            ) {
              Icon(
                imageVector = Icons.Filled.VerifiedUser,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text("تفعيل واستعادة الجلسة", style = MaterialTheme.typography.labelLarge)
            }
          }
        }
      }
    }
  }
}
