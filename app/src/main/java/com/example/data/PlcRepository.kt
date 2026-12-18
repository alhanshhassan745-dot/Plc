package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

sealed interface ActivationRestoreResult {
  data class RestoredFromServer(val device: DeviceCustomer) : ActivationRestoreResult
  data class VerifiedLocally(val plan: ActivationPlan, val code: String) : ActivationRestoreResult
  data class Rejected(val reason: String) : ActivationRestoreResult
}

class PlcRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {
  constructor(context: Context) : this(
    FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    )
  )

  companion object {
    const val ADMIN_EMAIL = "alhanshhassan745@gmail.com"
    const val ADMIN_WHATSAPP_NUMBER = "963939545761"
    private const val MILLIS_PER_DAY = 86_400_000L
  }

  private fun requireUserId(): String =
    auth.currentUser?.uid
      ?: throw IllegalStateException("يجب تسجيل الدخول بحساب Google أولاً.")

  fun isCurrentUserAdmin(): Boolean {
    val user = auth.currentUser ?: return false
    return user.isEmailVerified && user.email.equals(ADMIN_EMAIL, ignoreCase = true)
  }

  fun observeGlobalConfig(): Flow<AppConfig> = flow {
    requireUserId()
    val docRef = db.collection("app_config").document("global")
    emitAll(
      docRef
        .snapshots()
        .map { snapshot ->
          snapshot.toObject(
            AppConfig::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          ) ?: AppConfig(openForAll = false, adminWhatsApp = ADMIN_WHATSAPP_NUMBER)
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser != null) {
            handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path)
          }
          throw error
        }
    )
  }

  fun observeDevice(deviceCode: String): Flow<DeviceCustomer?> = flow {
    val uid = requireUserId()
    val docRef = db.collection("devices").document(deviceCode)
    emitAll(
      docRef
        .snapshots()
        .map { snapshot ->
          if (!snapshot.exists()) null
          else
            snapshot.toObject(
              DeviceCustomer::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path)
          }
          throw error
        }
    )
  }

  /**
   * Checks the database immediately for the deterministic 9-digit deviceCode.
   * If it already exists, fetches and returns the saved server record without
   * ever overwriting or regenerating its activationCode or status.
   */
  suspend fun ensureDeviceRegistered(
    deviceCode: String,
    email: String,
    displayName: String,
    deviceModel: String,
  ): Result<DeviceCustomer> {
    val docPath = "devices/$deviceCode"
    return try {
      val uid = requireUserId()
      val docRef = db.collection("devices").document(deviceCode)
      val existingSnap = docRef.get().await()

      if (existingSnap.exists()) {
        val existing =
          existingSnap.toObject(
            DeviceCustomer::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          ) ?: DeviceCustomer(deviceCode = deviceCode, ownerUid = uid)

        // Sync basic profile info only if changed and owned by this user,
        // NEVER touching activated / planType / activationCode / expiresAt.
        val cleanEmail = email.take(200)
        val cleanName = displayName.take(150)
        val cleanModel = deviceModel.take(150)
        if (
          existing.ownerUid == uid &&
            (existing.ownerEmail != cleanEmail ||
              existing.ownerName != cleanName ||
              existing.deviceModel != cleanModel)
        ) {
          docRef
            .update(
              mapOf(
                "ownerEmail" to cleanEmail,
                "ownerName" to cleanName,
                "deviceModel" to cleanModel,
                "updatedAt" to FieldValue.serverTimestamp(),
              )
            )
            .await()
        }
        Result.success(existing)
      } else {
        val payload =
          mapOf(
            "deviceCode" to deviceCode,
            "ownerUid" to uid,
            "ownerEmail" to email.take(200),
            "ownerName" to displayName.take(150),
            "deviceModel" to deviceModel.ifBlank { "Android Device" }.take(150),
            "activated" to false,
            "planType" to ActivationPlan.NONE.name,
            "activationCode" to "",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        docRef.set(payload).await()
        val createdSnap = docRef.get().await()
        val created =
          createdSnap.toObject(
            DeviceCustomer::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          ) ?: DeviceCustomer(
            id = deviceCode,
            deviceCode = deviceCode,
            ownerUid = uid,
            ownerEmail = email,
            ownerName = displayName,
            deviceModel = deviceModel,
          )
        Result.success(created)
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  suspend fun restoreOrVerifyActivationCode(
    deviceCode: String,
    enteredCode: String,
  ): ActivationRestoreResult {
    val cleanCode = enteredCode.trim().uppercase()
    if (cleanCode.isEmpty()) {
      return ActivationRestoreResult.Rejected("الرجاء إدخال رمز التفعيل أولاً.")
    }

    val docPath = "devices/$deviceCode"
    try {
      requireUserId()
      val snapshot = db.collection("devices").document(deviceCode).get().await()
      if (snapshot.exists()) {
        val serverDevice =
          snapshot.toObject(
            DeviceCustomer::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        if (
          serverDevice != null &&
            serverDevice.isEffectivelyActive() &&
            serverDevice.activationCode.equals(cleanCode, ignoreCase = true)
        ) {
          return ActivationRestoreResult.RestoredFromServer(serverDevice)
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, docPath)
    }

    val matchedPlan = DeviceIdGenerator.verifyBoundActivationCode(deviceCode, cleanCode)
    return if (matchedPlan != null) {
      ActivationRestoreResult.VerifiedLocally(matchedPlan, cleanCode)
    } else {
      ActivationRestoreResult.Rejected(
        "رمز التفعيل غير صالح لهذا الجهاز. هذا الرمز مرتبط برقم جهاز واحد فقط."
      )
    }
  }

  fun observeMySubmissions(deviceCode: String): Flow<List<UserSubmission>> = flow {
    val uid = requireUserId()
    val path = "devices/$deviceCode/submissions"
    emitAll(
      db.collection("devices")
        .document(deviceCode)
        .collection("submissions")
        .whereEqualTo("ownerUid", uid)
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(
              UserSubmission::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun recordSubmission(
    deviceCode: String,
    equation: String,
    university: String,
    studentName: String,
    supervisorName: String,
    reportDate: String,
  ): Result<Unit> {
    val path = "devices/$deviceCode/submissions"
    return try {
      val uid = requireUserId()
      val cleanEq = equation.trim().take(300)
      require(cleanEq.isNotEmpty()) { "المعادلة مطلوبة" }
      val docRef = db.collection("devices").document(deviceCode).collection("submissions").document()
      val payload =
        mapOf(
          "deviceCode" to deviceCode,
          "ownerUid" to uid,
          "equation" to cleanEq,
          "university" to university.trim().take(250),
          "studentName" to studentName.trim().take(150),
          "supervisorName" to supervisorName.trim().take(150),
          "reportDate" to reportDate.trim().take(50),
          "createdAt" to FieldValue.serverTimestamp(),
        )
      docRef.set(payload).await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, path)
      Result.failure(e)
    }
  }

  // --- Admin-Only Operations (enforced by firestore.rules isAdmin()) ---

  fun observeAllDevices(): Flow<List<DeviceCustomer>> = flow {
    val uid = requireUserId()
    val path = "devices"
    emitAll(
      db.collection("devices")
        .orderBy("updatedAt", Query.Direction.DESCENDING)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            DeviceCustomer::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  fun observeCustomerSubmissions(deviceCode: String): Flow<List<UserSubmission>> = flow {
    val uid = requireUserId()
    val path = "devices/$deviceCode/submissions"
    emitAll(
      db.collection("devices")
        .document(deviceCode)
        .collection("submissions")
        .snapshots()
        .map { snapshot ->
          snapshot
            .toObjects(
              UserSubmission::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            )
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
        }
        .catch { error ->
          val firestoreError =
            generateSequence(error) { it.cause }
              .filterIsInstance<FirebaseFirestoreException>()
              .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun setOpenForAll(openForAll: Boolean): Result<Unit> {
    val path = "app_config/global"
    return try {
      requireUserId()
      val docRef = db.collection("app_config").document("global")
      val snap = docRef.get().await()
      if (snap.exists()) {
        docRef
          .update(
            mapOf(
              "openForAll" to openForAll,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      } else {
        docRef
          .set(
            mapOf(
              "openForAll" to openForAll,
              "adminWhatsApp" to ADMIN_WHATSAPP_NUMBER,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          )
          .await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  suspend fun activateDevice(deviceCode: String, plan: ActivationPlan): Result<String> {
    val path = "devices/$deviceCode"
    return try {
      requireUserId()
      require(plan != ActivationPlan.NONE) { "يرجى اختيار مدة تفعيل صالحة" }
      val code = DeviceIdGenerator.generateBoundActivationCode(deviceCode, plan)
      val expiresAt: Timestamp? =
        plan.durationDays?.let { days ->
          Timestamp(Date(System.currentTimeMillis() + days * MILLIS_PER_DAY))
        }
      val updates =
        mapOf(
          "activated" to true,
          "planType" to plan.name,
          "activationCode" to code,
          "expiresAt" to expiresAt,
          "updatedAt" to FieldValue.serverTimestamp(),
        )
      db.collection("devices").document(deviceCode).update(updates).await()
      Result.success(code)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }

  suspend fun deactivateDevice(deviceCode: String): Result<Unit> {
    val path = "devices/$deviceCode"
    return try {
      requireUserId()
      db.collection("devices")
        .document(deviceCode)
        .update(
          mapOf(
            "activated" to false,
            "planType" to ActivationPlan.NONE.name,
            "expiresAt" to null,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        )
        .await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, path)
      Result.failure(e)
    }
  }
}
