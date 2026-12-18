package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutUser
import com.example.data.DeviceIdGenerator
import com.example.data.PlcRepository
import com.example.ui.ActivationGateScreen
import com.example.ui.AdminDashboardScreen
import com.example.ui.AuthScreen
import com.example.ui.PlcSolverWebViewScreen
import com.example.ui.PlcViewModel
import com.example.ui.UiState
import com.example.ui.theme.MyApplicationTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      MyApplicationTheme {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
          AppContent()
        }
      }
    }
  }
}

@Composable
fun AppContent() {
  var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

  DisposableEffect(Unit) {
    val listener = FirebaseAuth.AuthStateListener { auth -> currentUser = auth.currentUser }
    Firebase.auth.addAuthStateListener(listener)
    onDispose { Firebase.auth.removeAuthStateListener(listener) }
  }

  val user = currentUser
  if (user == null) {
    AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
  } else {
    key(user.uid) { AuthenticatedAppShell(user = user) }
  }
}

@Composable
private fun AuthenticatedAppShell(user: FirebaseUser) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  val deviceCode = remember(context) { DeviceIdGenerator.computeDeterministicDeviceCode(context) }
  val deviceModel = remember { DeviceIdGenerator.getDeviceModelLabel() }
  val isAdmin =
    remember(user.uid, user.email, user.isEmailVerified) {
      user.isEmailVerified && user.email.equals(PlcRepository.ADMIN_EMAIL, ignoreCase = true)
    }

  val viewModel: PlcViewModel =
    viewModel(
      key = user.uid,
      factory =
        viewModelFactory {
          initializer {
            val app = checkNotNull(this[APPLICATION_KEY])
            val databaseId = app.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(databaseId)
            val repository = PlcRepository(db)
            PlcViewModel(
              repository = repository,
              deviceCode = deviceCode,
              currentUserId = user.uid,
              userEmail = user.email.orEmpty(),
              userName = user.displayName.orEmpty(),
              deviceModel = deviceModel,
              isAdmin = isAdmin,
            )
          }
        },
    )

  val globalConfigState by viewModel.globalConfigState.collectAsStateWithLifecycle()
  val deviceState by viewModel.deviceState.collectAsStateWithLifecycle()
  val allDevicesState by viewModel.allDevicesState.collectAsStateWithLifecycle()
  val selectedCustomer by viewModel.selectedCustomer.collectAsStateWithLifecycle()
  val selectedCustomerSubmissionsState by
    viewModel.selectedCustomerSubmissionsState.collectAsStateWithLifecycle()
  val localRestoredPlan by viewModel.localRestoredPlan.collectAsStateWithLifecycle()
  val restoreError by viewModel.restoreError.collectAsStateWithLifecycle()
  val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
  val remoteGeneratedCode by viewModel.remoteGeneratedCode.collectAsStateWithLifecycle()

  var showAdminDashboard by remember { mutableStateOf(false) }

  if (isAdmin && showAdminDashboard) {
    AdminDashboardScreen(
      globalConfigState = globalConfigState,
      allDevicesState = allDevicesState,
      selectedCustomer = selectedCustomer,
      selectedCustomerSubmissionsState = selectedCustomerSubmissionsState,
      remoteGeneratedCode = remoteGeneratedCode,
      actionMessage = actionMessage,
      onClearMessage = viewModel::clearMessage,
      onToggleOpenForAll = viewModel::toggleOpenForAll,
      onActivateCustomer = viewModel::activateCustomer,
      onDeactivateCustomer = viewModel::deactivateCustomer,
      onGenerateRemoteCode = viewModel::generateCodeForRemoteDevice,
      onSelectCustomer = viewModel::selectCustomer,
      onBack = { showAdminDashboard = false },
    )
    return
  }

  val configError = globalConfigState as? UiState.Error
  val deviceError = deviceState as? UiState.Error
  if (configError != null || deviceError != null) {
    val msg = configError?.message ?: deviceError?.message ?: "حدث خطأ في الاتصال بقاعدة البيانات"
    Column(
      modifier = Modifier.fillMaxSize().padding(24.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = msg,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyLarge,
      )
      Spacer(modifier = Modifier.height(12.dp))
      Button(onClick = viewModel::syncDeviceOnStartup) {
        Text("إعادة المحاولة")
      }
    }
    return
  }

  val configSuccess = globalConfigState as? UiState.Success
  val deviceSuccess = deviceState as? UiState.Success

  if (configSuccess == null || deviceSuccess == null) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      CircularProgressIndicator()
    }
    return
  }

  val globalConfig = configSuccess.data
  val deviceCustomer = deviceSuccess.data
  val isUnlocked =
    isAdmin ||
      globalConfig.openForAll ||
      (deviceCustomer?.isEffectivelyActive() == true) ||
      localRestoredPlan != null

  if (!isUnlocked) {
    ActivationGateScreen(
      deviceCode = deviceCode,
      deviceCustomer = deviceCustomer,
      adminWhatsApp = globalConfig.adminWhatsApp,
      restoreError = restoreError,
      actionMessage = actionMessage,
      onVerifyCode = viewModel::verifyAndRestoreActivationCode,
      onClearError = viewModel::clearRestoreError,
      onRefreshStatus = viewModel::syncDeviceOnStartup,
      onSignOut = { signOutUser(credentialManager = credentialManager, scope = scope) },
    )
  } else {
    val statusLabel =
      when {
        isAdmin -> "الإدارة"
        globalConfig.openForAll -> "مفتوح للجميع"
        deviceCustomer?.isEffectivelyActive() == true -> deviceCustomer.plan.arabicLabel
        localRestoredPlan != null -> localRestoredPlan!!.arabicLabel
        else -> "مفعّل"
      }

    PlcSolverWebViewScreen(
      deviceCode = deviceCode,
      statusLabel = statusLabel,
      isAdmin = isAdmin,
      onOpenAdmin = { if (isAdmin) showAdminDashboard = true },
      onRecordSubmission = viewModel::recordPlcSubmission,
      onSignOut = { signOutUser(credentialManager = credentialManager, scope = scope) },
    )
  }
}
