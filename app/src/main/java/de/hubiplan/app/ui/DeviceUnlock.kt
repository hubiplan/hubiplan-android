package de.hubiplan.app.ui

import android.app.Activity
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.ContextWrapper
import android.os.Build
import android.provider.Settings
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import de.hubiplan.app.tr

/** Fingerabdruck, Gesicht oder Geräte-PIN für die Verwaltung (Schritt A8). */
object DeviceUnlock {
    /**
     * Wie entsperrt wird. Ab Android 11 starke Biometrie oder Geräte-PIN in einem Dialog.
     * Android 9 und 10 kennen diese Verbindung nicht; dort früher zugelassene schwache
     * Biometrie (Gesichtsentsperrung per Kamera) reicht nicht mehr (Prüfung 13.12., M-13):
     * starke Biometrie mit Knopf „Geräte-PIN“, sonst gleich die Geräte-PIN des Systems.
     */
    enum class Weg { STARK_ODER_PIN, STARK_DANN_PIN, NUR_PIN }

    internal fun weg(sdk: Int, starkMoeglich: Boolean): Weg = when {
        sdk >= 30 -> Weg.STARK_ODER_PIN
        starkMoeglich -> Weg.STARK_DANN_PIN
        else -> Weg.NUR_PIN
    }

    private fun weg(context: Context): Weg = weg(
        Build.VERSION.SDK_INT,
        BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS,
    )

    /** Hat das Telefon eine Bildschirmsperre, mit der sich entsperren lässt? */
    fun available(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= 30) {
            BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS
        } else {
            context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true
        }

    /**
     * Systemeinstellung zum Einrichten einer Bildschirmsperre öffnen (UX-Audit 08.11. A-17):
     * ab Android 11 direkt die Einrichtung (sie fragt zuerst nach PIN oder Muster), sonst die
     * Sperre bzw. die Sicherheitseinstellungen. false, wenn nichts davon geöffnet werden konnte.
     */
    fun openSetup(context: Context): Boolean = setupIntents().any { intent ->
        runCatching { context.startActivity(intent) }.isSuccess
    }

    internal fun setupIntents(): List<Intent> = buildList {
        if (Build.VERSION.SDK_INT >= 30) {
            add(Intent(Settings.ACTION_BIOMETRIC_ENROLL).putExtra(Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED, BIOMETRIC_STRONG or DEVICE_CREDENTIAL))
        }
        add(Intent(DevicePolicyManager.ACTION_SET_NEW_PASSWORD))
        add(Intent(Settings.ACTION_SECURITY_SETTINGS))
    }

    fun ask(context: Context, title: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        val activity = context.findActivity() ?: return onError(tr("Entsperren ist hier nicht möglich."))
        val weg = weg(activity)
        if (weg == Weg.NUR_PIN) return askPin(activity, title, onSuccess, onError)
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON && weg == Weg.STARK_DANN_PIN) {
                        askPin(activity, title, onSuccess, onError)
                    } else if (errorCode != BiometricPrompt.ERROR_USER_CANCELED && errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_CANCELED
                    ) {
                        onError(errString.toString())
                    }
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder().setTitle(title)
        if (weg == Weg.STARK_ODER_PIN) {
            info.setSubtitle(tr("Mit Fingerabdruck, Gesicht oder Geräte-PIN")).setAllowedAuthenticators(BIOMETRIC_STRONG or DEVICE_CREDENTIAL)
        } else {
            info.setAllowedAuthenticators(BIOMETRIC_STRONG).setNegativeButtonText(tr("Geräte-PIN"))
        }
        prompt.authenticate(info.build())
    }

    /** Android 9/10: Geräte-PIN, Muster oder Passwort über die Systemabfrage. */
    @Suppress("DEPRECATION")
    private fun askPin(activity: FragmentActivity, title: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        val intent = activity.getSystemService(KeyguardManager::class.java)?.createConfirmDeviceCredentialIntent(title, null)
            ?: return onError(tr("Bitte richte zuerst eine Bildschirmsperre ein."))
        var launcher: androidx.activity.result.ActivityResultLauncher<Intent>? = null
        launcher = activity.activityResultRegistry.register("geraete-pin", ActivityResultContracts.StartActivityForResult()) { result ->
            launcher?.unregister()
            if (result.resultCode == Activity.RESULT_OK) onSuccess()
        }
        launcher.launch(intent)
    }

    private tailrec fun Context.findActivity(): FragmentActivity? = when (this) {
        is FragmentActivity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
