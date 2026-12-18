package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActivationPlan
import com.example.data.ActivationRestoreResult
import com.example.data.AppConfig
import com.example.data.DeviceCustomer
import com.example.data.DeviceIdGenerator
import com.example.data.PlcRepository
import com.example.data.UserSubmission
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
  data object Loading : UiState<Nothing>
  data class Success<T>(val data: T) : UiState<T>
  data class Error(val message: String) : UiState<Nothing>
}

class PlcViewModel(
  private val repository: PlcRepository,
  val deviceCode: String,
  private val currentUserId: String,
  private val userEmail: String,
  private val userName: String,
  private val deviceModel: String,
  val isAdmin: Boolean,
) : ViewModel() {

  private companion object {
    const val TAG = "PlcViewModel"
    const val STOP_TIMEOUT_MILLIS = 5000L
  }

  private val _localRestoredPlan = MutableStateFlow<ActivationPlan?>(null)
  val localRestoredPlan: StateFlow<ActivationPlan?> = _localRestoredPlan.asStateFlow()

  private val _restoreError = MutableStateFlow<String?>(null)
  val restoreError: StateFlow<String?> = _restoreError.asStateFlow()

  private val _actionMessage = MutableStateFlow<String?>(null)
  val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

  private val _selectedCustomer = MutableStateFlow<DeviceCustomer?>(null)
  val selectedCustomer: StateFlow<DeviceCustomer?> = _selectedCustomer.asStateFlow()

  private val _remoteGeneratedCode = MutableStateFlow<String?>(null)
  val remoteGeneratedCode: StateFlow<String?> = _remoteGeneratedCode.asStateFlow()

  val globalConfigState: StateFlow<UiState<AppConfig>> =
    repository
      .observeGlobalConfig()
      .map<AppConfig, UiState<AppConfig>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing global config", rootError)
        emit(UiState.Error(rootError.message ?: "تعذر تحميل إعدادات التطبيق"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
      )

  val deviceState: StateFlow<UiState<DeviceCustomer?>> =
    repository
      .observeDevice(deviceCode)
      .map<DeviceCustomer?, UiState<DeviceCustomer?>> { UiState.Success(it) }
      .catch { error ->
        val firestoreError =
          generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error observing device", rootError)
        emit(UiState.Error(rootError.message ?: "تعذر التحقق من حالة الجهاز"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading,
      )

  val allDevicesState: StateFlow<UiState<List<DeviceCustomer>>> =
    if (isAdmin) {
      repository
        .observeAllDevices()
        .map<List<DeviceCustomer>, UiState<List<DeviceCustomer>>> { UiState.Success(it) }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val rootError = firestoreError ?: error
          Log.w(TAG, "Error observing all devices", rootError)
          emit(UiState.Error(rootError.message ?: "تعذر تحميل قائمة الزبائن"))
        }
        .stateIn(
          scope = viewModelScope,
          started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
          initialValue = UiState.Loading,
        )
    } else {
      MutableStateFlow<UiState<List<DeviceCustomer>>>(UiState.Success(emptyList())).asStateFlow()
    }

  @OptIn(ExperimentalCoroutinesApi::class)
  val selectedCustomerSubmissionsState: StateFlow<UiState<List<UserSubmission>>> =
    _selectedCustomer
      .flatMapLatest { customer ->
        if (!isAdmin || customer == null) {
          flowOf(UiState.Success(emptyList()))
        } else {
          repository
            .observeCustomerSubmissions(customer.deviceCode)
            .map<List<UserSubmission>, UiState<List<UserSubmission>>> { UiState.Success(it) }
            .catch { error ->
              val firestoreError =
                generateSequence(error) { it.cause }
                  .filterIsInstance<FirebaseFirestoreException>()
                  .firstOrNull()
              if (firestoreError == null && error is CancellationException) throw error
              val rootError = firestoreError ?: error
              Log.w(TAG, "Error observing customer submissions", rootError)
              emit(UiState.Error(rootError.message ?: "تعذر تحميل بيانات الزبون"))
            }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Success(emptyList()),
      )

  init {
    syncDeviceOnStartup()
  }

  fun syncDeviceOnStartup() {
    viewModelScope.launch {
      repository
        .ensureDeviceRegistered(
          deviceCode = deviceCode,
          email = userEmail,
          displayName = userName,
          deviceModel = deviceModel,
        )
        .onFailure { err ->
          Log.w(TAG, "Startup device sync warning: ${err.message}")
        }
    }
  }

  fun verifyAndRestoreActivationCode(enteredCode: String) {
    _restoreError.value = null
    viewModelScope.launch {
      when (val result = repository.restoreOrVerifyActivationCode(deviceCode, enteredCode)) {
        is ActivationRestoreResult.RestoredFromServer -> {
          _localRestoredPlan.value = result.device.plan
          _actionMessage.value = "تم استعادة التفعيل من السحابة بنجاح (${result.device.plan.arabicLabel})"
        }
        is ActivationRestoreResult.VerifiedLocally -> {
          _localRestoredPlan.value = result.plan
          _actionMessage.value = "تم التحقق من رمز التفعيل المرتبط بجهازك (${result.plan.arabicLabel})"
        }
        is ActivationRestoreResult.Rejected -> {
          _restoreError.value = result.reason
        }
      }
    }
  }

  fun recordPlcSubmission(
    equation: String,
    university: String,
    studentName: String,
    supervisorName: String,
    reportDate: String,
  ) {
    viewModelScope.launch {
      repository.recordSubmission(
        deviceCode = deviceCode,
        equation = equation,
        university = university,
        studentName = studentName,
        supervisorName = supervisorName,
        reportDate = reportDate,
      )
    }
  }

  fun toggleOpenForAll(openForAll: Boolean) {
    if (!isAdmin) return
    viewModelScope.launch {
      repository
        .setOpenForAll(openForAll)
        .onSuccess {
          _actionMessage.value =
            if (openForAll) "تم فتح التطبيق لجميع المستخدمين"
            else "تم إغلاق الفتح العام — يتطلب التطبيق رمز تفعيل الآن"
        }
        .onFailure { err ->
          _actionMessage.value = err.localizedMessage ?: "تعذر تحديث الإعدادات"
        }
    }
  }

  fun activateCustomer(targetDeviceCode: String, plan: ActivationPlan) {
    if (!isAdmin) return
    viewModelScope.launch {
      repository
        .activateDevice(targetDeviceCode, plan)
        .onSuccess { code ->
          _actionMessage.value = "تم تفعيل الجهاز $targetDeviceCode (${plan.arabicLabel}) — الرمز: $code"
        }
        .onFailure { err ->
          _actionMessage.value = err.localizedMessage ?: "تعذر تفعيل الجهاز"
        }
    }
  }

  fun deactivateCustomer(targetDeviceCode: String) {
    if (!isAdmin) return
    viewModelScope.launch {
      repository
        .deactivateDevice(targetDeviceCode)
        .onSuccess {
          _actionMessage.value = "تم إيقاف التفعيل للجهاز $targetDeviceCode"
        }
        .onFailure { err ->
          _actionMessage.value = err.localizedMessage ?: "تعذر إيقاف التفعيل"
        }
    }
  }

  fun generateCodeForRemoteDevice(targetDeviceCode: String, plan: ActivationPlan) {
    if (!isAdmin) return
    val clean = targetDeviceCode.filter { it.isDigit() }
    if (clean.length != 9) {
      _actionMessage.value = "يجب إدخال رمز جهاز مكون من 9 أرقام"
      return
    }
    if (plan == ActivationPlan.NONE) {
      _actionMessage.value = "الرجاء اختيار مدة التفعيل"
      return
    }
    val generated = DeviceIdGenerator.generateBoundActivationCode(clean, plan)
    _remoteGeneratedCode.value = generated
    _actionMessage.value = "تم توليد رمز التفعيل المرتبط بالجهاز $clean"
  }

  fun selectCustomer(customer: DeviceCustomer?) {
    if (!isAdmin) return
    _selectedCustomer.value = customer
  }

  fun clearMessage() {
    _actionMessage.value = null
  }

  fun clearRestoreError() {
    _restoreError.value = null
  }
}
