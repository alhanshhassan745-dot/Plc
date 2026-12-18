package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.ActivationPlan
import com.example.data.AppConfig
import com.example.data.DeviceCustomer
import com.example.data.UserSubmission
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AdminDashboardScreen(
  globalConfigState: UiState<AppConfig>,
  allDevicesState: UiState<List<DeviceCustomer>>,
  selectedCustomer: DeviceCustomer?,
  selectedCustomerSubmissionsState: UiState<List<UserSubmission>>,
  remoteGeneratedCode: String?,
  actionMessage: String?,
  onClearMessage: () -> Unit,
  onToggleOpenForAll: (Boolean) -> Unit,
  onActivateCustomer: (String, ActivationPlan) -> Unit,
  onDeactivateCustomer: (String) -> Unit,
  onGenerateRemoteCode: (String, ActivationPlan) -> Unit,
  onSelectCustomer: (DeviceCustomer?) -> Unit,
  onBack: () -> Unit,
) {
  BackHandler { onBack() }

  val context = LocalContext.current
  val snackbarHostState = remember { SnackbarHostState() }
  var searchQuery by remember { mutableStateOf("") }
  var manualDeviceInput by remember { mutableStateOf("") }
  var selectedManualPlan by remember { mutableStateOf(ActivationPlan.ONE_MONTH) }

  LaunchedEffect(actionMessage) {
    if (actionMessage != null) {
      snackbarHostState.showSnackbar(actionMessage)
      onClearMessage()
    }
  }

  fun copyText(label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "تم النسخ: $text", Toast.LENGTH_SHORT).show()
  }

  Scaffold(
    snackbarHost = { SnackbarHost(snackbarHostState) },
    topBar = {
      TopAppBar(
        title = { Text("لوحة تحكم الإدارة", style = MaterialTheme.typography.titleLarge) },
        navigationIcon = {
          IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع للتطبيق")
          }
        },
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primary,
            titleContentColor = MaterialTheme.colorScheme.onPrimary,
            navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
          ),
      )
    },
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(MaterialTheme.colorScheme.background)
          .padding(innerPadding),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier = Modifier.fillMaxSize().widthIn(max = 720.dp).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // 1. Global Open Mode Toggle
        item {
          Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(18.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Icon(
                    imageVector = Icons.Filled.LockOpen,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                  )
                  Spacer(modifier = Modifier.width(8.dp))
                  Text(
                    text = "فتح التطبيق لجميع المستخدمين",
                    style = MaterialTheme.typography.titleMedium,
                  )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                  text =
                    "عند التفعيل، يفتح التطبيق للجميع مباشرة دون الحاجة لرمز تفعيل. عند الإيقاف، يتطلب التفعيل المخصص لكل جهاز.",
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }

              val isOpen = (globalConfigState as? UiState.Success)?.data?.openForAll ?: false
              Switch(
                checked = isOpen,
                onCheckedChange = onToggleOpenForAll,
                modifier = Modifier.testTag("open_for_all_switch"),
              )
            }
          }
        }

        // 2. Manual / Remote Activation Code Generator
        item {
          Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(18.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                  imageVector = Icons.Filled.Key,
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = "توليد رمز تفعيل لرقم جهاز (واتساب)",
                  style = MaterialTheme.typography.titleMedium,
                )
              }

              OutlinedTextField(
                value = manualDeviceInput,
                onValueChange = { manualDeviceInput = it.filter { ch -> ch.isDigit() }.take(9) },
                label = { Text("رقم الجهاز (9 أرقام)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("admin_manual_device_input"),
              )

              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                listOf(
                    ActivationPlan.ONE_MONTH to "شهر",
                    ActivationPlan.SIX_MONTHS to "6 أشهر",
                    ActivationPlan.ONE_YEAR to "سنة",
                    ActivationPlan.PERMANENT to "دائم",
                  )
                  .forEach { (plan, label) ->
                    FilterChip(
                      selected = selectedManualPlan == plan,
                      onClick = { selectedManualPlan = plan },
                      label = { Text(label) },
                    )
                  }
              }

              Button(
                onClick = { onGenerateRemoteCode(manualDeviceInput, selectedManualPlan) },
                enabled = manualDeviceInput.length == 9,
                shape = RoundedCornerShape(12.dp),
                modifier =
                  Modifier.fillMaxWidth().height(48.dp).testTag("admin_generate_code_button"),
              ) {
                Text("توليد رمز التفعيل للجهاز")
              }

              if (remoteGeneratedCode != null) {
                Surface(
                  color = MaterialTheme.colorScheme.secondaryContainer,
                  shape = RoundedCornerShape(12.dp),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(
                      text = remoteGeneratedCode,
                      fontFamily = JetBrainsMonoFontFamily,
                      fontWeight = FontWeight.Bold,
                      style = MaterialTheme.typography.titleMedium,
                      color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    IconButton(
                      onClick = { copyText("Activation Code", remoteGeneratedCode) }
                    ) {
                      Icon(Icons.Filled.ContentCopy, contentDescription = "نسخ رمز التفعيل")
                    }
                  }
                }
              }
            }
          }
        }

        // 3. Search Customers
        item {
          OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            label = { Text("بحث برقم الجهاز (9 أرقام) أو الاسم أو البريد") },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().testTag("admin_search_input"),
          )
        }

        // 4. Customer List
        when (allDevicesState) {
          is UiState.Loading -> {
            item {
              Box(
                modifier = Modifier.fillMaxWidth().padding(32.dp),
                contentAlignment = Alignment.Center,
              ) {
                CircularProgressIndicator()
              }
            }
          }
          is UiState.Error -> {
            item {
              Text(
                text = allDevicesState.message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
              )
            }
          }
          is UiState.Success -> {
            val filtered =
              allDevicesState.data.filter { dev ->
                val q = searchQuery.trim()
                q.isEmpty() ||
                  dev.deviceCode.contains(q, ignoreCase = true) ||
                  dev.ownerName.contains(q, ignoreCase = true) ||
                  dev.ownerEmail.contains(q, ignoreCase = true) ||
                  dev.deviceModel.contains(q, ignoreCase = true)
              }

            if (filtered.isEmpty()) {
              item {
                Card(
                  shape = RoundedCornerShape(16.dp),
                  colors =
                    CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text(
                    text = "لا توجد أجهزة مسجلة مطابقة للبحث حالياً.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                  )
                }
              }
            } else {
              items(filtered, key = { it.deviceCode }) { customer ->
                CustomerDeviceCard(
                  customer = customer,
                  onCopy = { label, value -> copyText(label, value) },
                  onActivate = { plan -> onActivateCustomer(customer.deviceCode, plan) },
                  onDeactivate = { onDeactivateCustomer(customer.deviceCode) },
                  onInspectSubmissions = { onSelectCustomer(customer) },
                )
              }
            }
          }
        }
      }
    }
  }

  // Bottom sheet to inspect customer-added PLC equations and report data
  if (selectedCustomer != null) {
    ModalBottomSheet(onDismissRequest = { onSelectCustomer(null) }) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Text(
          text = "بيانات الزبون: ${selectedCustomer.ownerName.ifBlank { selectedCustomer.deviceCode }}",
          style = MaterialTheme.typography.titleLarge,
        )
        Text(
          text = "رقم الجهاز: ${selectedCustomer.deviceCode} • ${selectedCustomer.deviceModel}",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider()

        when (selectedCustomerSubmissionsState) {
          is UiState.Loading -> {
            Box(
              modifier = Modifier.fillMaxWidth().padding(24.dp),
              contentAlignment = Alignment.Center,
            ) {
              CircularProgressIndicator()
            }
          }
          is UiState.Error -> {
            Text(
              text = selectedCustomerSubmissionsState.message,
              color = MaterialTheme.colorScheme.error,
            )
          }
          is UiState.Success -> {
            val subs = selectedCustomerSubmissionsState.data
            if (subs.isEmpty()) {
              Text(
                text = "لم يضف هذا الزبون أي معادلات أو بيانات بعد.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 20.dp),
              )
            } else {
              LazyColumn(
                modifier = Modifier.fillMaxWidth().height(340.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                items(subs, key = { it.id }) { sub ->
                  Card(
                    shape = RoundedCornerShape(14.dp),
                    colors =
                      CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                      ),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Column(
                      modifier = Modifier.padding(12.dp),
                      verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                      Text(
                        text = sub.equation,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                      )
                      if (sub.studentName.isNotBlank()) {
                        Text(
                          text = "الطالب: ${sub.studentName}",
                          style = MaterialTheme.typography.bodyMedium,
                        )
                      }
                      if (sub.university.isNotBlank()) {
                        Text(
                          text = "الجهة: ${sub.university}",
                          style = MaterialTheme.typography.bodyMedium,
                        )
                      }
                      if (sub.supervisorName.isNotBlank() || sub.reportDate.isNotBlank()) {
                        Text(
                          text = "المشرف: ${sub.supervisorName} • ${sub.reportDate}",
                          style = MaterialTheme.typography.labelSmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                  }
                }
              }
            }
          }
        }
        Spacer(modifier = Modifier.height(16.dp))
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CustomerDeviceCard(
  customer: DeviceCustomer,
  onCopy: (String, String) -> Unit,
  onActivate: (ActivationPlan) -> Unit,
  onDeactivate: () -> Unit,
  onInspectSubmissions: () -> Unit,
) {
  val activeNow = customer.isEffectivelyActive()
  val dateFmt = remember { SimpleDateFormat("yyyy/MM/dd", Locale.ENGLISH) }

  Card(
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    modifier = Modifier.fillMaxWidth().testTag("customer_card_${customer.deviceCode}"),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = customer.deviceCode,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
          )
          IconButton(onClick = { onCopy("Device Code", customer.deviceCode) }) {
            Icon(
              imageVector = Icons.Filled.ContentCopy,
              contentDescription = "نسخ رقم الجهاز",
              modifier = Modifier.size(18.dp),
            )
          }
        }

        Surface(
          shape = RoundedCornerShape(20.dp),
          color =
            if (activeNow) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = if (activeNow) Icons.Filled.CheckCircle else Icons.Filled.Block,
              contentDescription = null,
              tint =
                if (activeNow) MaterialTheme.colorScheme.secondary
                else MaterialTheme.colorScheme.error,
              modifier = Modifier.size(14.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
              text = if (activeNow) customer.plan.arabicLabel else "غير مفعّل",
              style = MaterialTheme.typography.labelSmall,
              color =
                if (activeNow) MaterialTheme.colorScheme.onSecondaryContainer
                else MaterialTheme.colorScheme.error,
            )
          }
        }
      }

      Text(
        text =
          "${customer.ownerName.ifBlank { "مستخدم" }} (${customer.ownerEmail.ifBlank { "-" }})",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = "الجهاز: ${customer.deviceModel}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      if (customer.expiresAt != null && activeNow) {
        Text(
          text = "ينتهي في: ${dateFmt.format(customer.expiresAt.toDate())}",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      if (customer.activationCode.isNotBlank()) {
        Surface(
          color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
          shape = RoundedCornerShape(10.dp),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "رمز التفعيل: ${customer.activationCode}",
              fontFamily = JetBrainsMonoFontFamily,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            IconButton(onClick = { onCopy("Activation Code", customer.activationCode) }) {
              Icon(
                Icons.Filled.ContentCopy,
                contentDescription = "نسخ رمز التفعيل",
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        OutlinedButton(
          onClick = { onActivate(ActivationPlan.ONE_MONTH) },
          shape = RoundedCornerShape(10.dp),
        ) {
          Text("شهر")
        }
        OutlinedButton(
          onClick = { onActivate(ActivationPlan.SIX_MONTHS) },
          shape = RoundedCornerShape(10.dp),
        ) {
          Text("6 أشهر")
        }
        OutlinedButton(
          onClick = { onActivate(ActivationPlan.ONE_YEAR) },
          shape = RoundedCornerShape(10.dp),
        ) {
          Text("سنة")
        }
        Button(
          onClick = { onActivate(ActivationPlan.PERMANENT) },
          shape = RoundedCornerShape(10.dp),
          colors =
            ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
        ) {
          Text("دائم")
        }
        if (customer.activated) {
          OutlinedButton(
            onClick = onDeactivate,
            shape = RoundedCornerShape(10.dp),
            colors =
              ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
          ) {
            Text("إيقاف")
          }
        }
      }

      OutlinedButton(
        onClick = onInspectSubmissions,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().height(48.dp),
      ) {
        Icon(
          imageVector = Icons.Filled.FolderOpen,
          contentDescription = null,
          modifier = Modifier.size(18.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text("عرض بيانات ومعادلات الزبون")
      }
    }
  }
}
