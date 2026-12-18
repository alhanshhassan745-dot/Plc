package com.example.data

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.provider.Settings
import java.math.BigInteger
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object DeviceIdGenerator {
  private const val DEVICE_BIND_SECRET = "PLC_SOLVER_HASSAN_ALHANASH_963_KEY_V1"

  /**
   * Computes a deterministic, fixed 9-digit numeric Device ID derived from
   * stable hardware and system properties (ANDROID_ID + Build hardware fields).
   * Never uses Math.random(), UUID.randomUUID(), or timestamps.
   * Survives app uninstall/reinstall and clearing app cache/data on the same device.
   */
  @SuppressLint("HardwareIds")
  fun computeDeterministicDeviceCode(context: Context): String {
    val androidId =
      try {
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: ""
      } catch (_: Exception) {
        ""
      }

    val hardwareSignature =
      listOf(
        androidId,
        Build.BOARD,
        Build.BRAND,
        Build.DEVICE,
        Build.HARDWARE,
        Build.MANUFACTURER,
        Build.MODEL,
        Build.PRODUCT,
        Build.SUPPORTED_ABIS.joinToString(","),
      ).joinToString("|")

    val digest = MessageDigest.getInstance("SHA-256").digest(hardwareSignature.toByteArray(Charsets.UTF_8))
    val unsigned = BigInteger(1, digest.copyOfRange(0, 8))
    val nineDigitNumber = 100_000_000L + unsigned.mod(BigInteger.valueOf(900_000_000L)).toLong()
    return nineDigitNumber.toString()
  }

  fun getDeviceModelLabel(): String {
    val manufacturer = Build.MANUFACTURER.orEmpty().trim()
    val model = Build.MODEL.orEmpty().trim()
    val combined =
      if (model.startsWith(manufacturer, ignoreCase = true)) {
        model
      } else {
        "$manufacturer $model".trim()
      }
    return combined.ifBlank { "Android Device" }.take(140)
  }

  /**
   * Generates a deterministic, device-locked activation code bound exclusively
   * to the target 9-digit deviceCode and ActivationPlan.
   */
  fun generateBoundActivationCode(deviceCode: String, plan: ActivationPlan): String {
    if (plan == ActivationPlan.NONE) return ""
    val payload = "$deviceCode:${plan.name}"
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(DEVICE_BIND_SECRET.toByteArray(Charsets.UTF_8), "HmacSHA256"))
    val raw = mac.doFinal(payload.toByteArray(Charsets.UTF_8))
    val numericPart =
      BigInteger(1, raw.copyOfRange(0, 6))
        .mod(BigInteger.valueOf(1_000_000L))
        .toLong()
        .toString()
        .padStart(6, '0')
    return "PLC-${plan.codePrefix}-$numericPart"
  }

  /**
   * Verifies if an entered activation code cryptographically belongs to this
   * exact 9-digit deviceCode. Codes generated for any other phone fail verification.
   */
  fun verifyBoundActivationCode(deviceCode: String, enteredCode: String): ActivationPlan? {
    val normalized = enteredCode.trim().uppercase()
    if (normalized.isEmpty()) return null
    val plans =
      listOf(
        ActivationPlan.ONE_MONTH,
        ActivationPlan.SIX_MONTHS,
        ActivationPlan.ONE_YEAR,
        ActivationPlan.PERMANENT,
      )
    return plans.firstOrNull { plan ->
      generateBoundActivationCode(deviceCode, plan).equals(normalized, ignoreCase = true)
    }
  }
}
