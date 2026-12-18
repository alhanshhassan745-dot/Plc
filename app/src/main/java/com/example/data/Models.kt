package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ActivationPlan(
  val arabicLabel: String,
  val codePrefix: String,
  val durationDays: Long?,
) {
  NONE("غير مفعّل", "NO", null),
  ONE_MONTH("شهر واحد (30 يوم)", "1M", 30L),
  SIX_MONTHS("ستة أشهر (180 يوم)", "6M", 180L),
  ONE_YEAR("سنة كاملة (365 يوم)", "1Y", 365L),
  PERMANENT("مفتوح دائماً", "PM", null);

  companion object {
    fun fromRaw(raw: String?): ActivationPlan =
      entries.firstOrNull { it.name == raw } ?: NONE
  }
}

@Keep
@IgnoreExtraProperties
data class AppConfig(
  val openForAll: Boolean = false,
  val adminWhatsApp: String = "963939545761",
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class DeviceCustomer(
  @DocumentId val id: String = "",
  val deviceCode: String = "",
  val ownerUid: String = "",
  val ownerEmail: String = "",
  val ownerName: String = "",
  val deviceModel: String = "",
  val activated: Boolean = false,
  val planType: String = ActivationPlan.NONE.name,
  val activationCode: String = "",
  val expiresAt: Timestamp? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
) {
  val plan: ActivationPlan
    get() = ActivationPlan.fromRaw(planType)

  fun isEffectivelyActive(nowMillis: Long = System.currentTimeMillis()): Boolean {
    if (!activated) return false
    return when (plan) {
      ActivationPlan.PERMANENT -> true
      ActivationPlan.NONE -> false
      ActivationPlan.ONE_MONTH,
      ActivationPlan.SIX_MONTHS,
      ActivationPlan.ONE_YEAR -> {
        val exp = expiresAt?.toDate()?.time ?: return false
        exp > nowMillis
      }
    }
  }
}

@Keep
@IgnoreExtraProperties
data class UserSubmission(
  @DocumentId val id: String = "",
  val deviceCode: String = "",
  val ownerUid: String = "",
  val equation: String = "",
  val university: String = "",
  val studentName: String = "",
  val supervisorName: String = "",
  val reportDate: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
)
