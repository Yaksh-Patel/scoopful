package com.yaksh.thali.scan

import android.content.Context
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.tasks.Task
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScanner
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Google's code scanner, from Play services: it shows its own camera screen, so the app needs no
 * camera permission and bundles no model. The scanning module downloads on first use; until it's
 * there, a scan says so instead of failing. No Play services type leaves this file.
 */
object BarcodeScanner {

    sealed interface Result {
        data class Code(val value: String) : Result
        data object Cancelled : Result
        data class Failed(val message: String) : Result
    }

    /** Packaged food only. Manual input: a creased barcode can still be typed in. */
    private val options = GmsBarcodeScannerOptions.Builder()
        .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
        .allowManualInput()
        .enableAutoZoom()
        .build()

    /** [context] should be the activity: the scanner opens its own screen on top of it. */
    suspend fun scan(context: Context): Result {
        val scanner = GmsBarcodeScanning.getClient(context, options)
        val ready = outcome(ModuleInstall.getClient(context).areModulesAvailable(scanner))
        if (ready is Outcome.Ok && !ready.value.areModulesAvailable()) return downloading(context, scanner)
        return when (val r = outcome(scanner.startScan())) {
            is Outcome.Ok -> r.value.rawValue?.trim()?.takeIf(String::isNotEmpty)?.let(Result::Code)
                ?: Result.Failed("Couldn't read that barcode. Try again, or type the number in.")
            Outcome.Cancelled -> Result.Cancelled
            is Outcome.Error -> when ((r.e as? MlKitException)?.errorCode) {
                MlKitException.CODE_SCANNER_CANCELLED, MlKitException.CODE_SCANNER_TASK_IN_PROGRESS -> Result.Cancelled
                MlKitException.UNAVAILABLE, MlKitException.CODE_SCANNER_UNAVAILABLE -> downloading(context, scanner)
                MlKitException.CODE_SCANNER_GOOGLE_PLAY_SERVICES_VERSION_TOO_OLD ->
                    Result.Failed("Scanning needs a newer Google Play services. Update it from the Play Store.")
                else -> Result.Failed("The scanner didn't start. Try again, or search by name.")
            }
        }
    }

    /** Asks Play services for the module (it downloads in the background) and says so. */
    private fun downloading(context: Context, scanner: GmsBarcodeScanner): Result {
        ModuleInstall.getClient(context).installModules(ModuleInstallRequest.newBuilder().addApi(scanner).build())
        return Result.Failed("Google Play services is getting the scanner ready. Try again in a minute.")
    }

    private sealed interface Outcome<out T> {
        data class Ok<T>(val value: T) : Outcome<T>
        data object Cancelled : Outcome<Nothing>
        data class Error(val e: Exception) : Outcome<Nothing>
    }

    /** A Play services task, awaited. The scanner's task is *cancelled* (not failed) when the user backs out. */
    private suspend fun <T> outcome(task: Task<T>): Outcome<T> = suspendCancellableCoroutine { c ->
        task.addOnSuccessListener { c.resume(Outcome.Ok(it)) }
            .addOnCanceledListener { c.resume(Outcome.Cancelled) }
            .addOnFailureListener { c.resume(Outcome.Error(it)) }
    }
}
