package io.github.harunnorhan.vaultroid.feature.auth

import android.os.Build
import android.view.SurfaceControl
import android.view.View
import android.view.Window
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.annotation.RequiresApi
import java.time.Duration

internal fun Window.protectSignIn(): () -> Unit {
    val decor = decorView
    val key = R.id.sign_in_capture_owner
    if (attributes.flags and FLAG_SECURE != 0) {
        // Inherit protection and disarm any pending release from an earlier form.
        decor.setTag(key, null)
        return {}
    }
    addFlags(FLAG_SECURE)
    if (Build.VERSION.SDK_INT < 35) return {}

    val owner = Any()
    decor.setTag(key, owner)
    return {
        // Leave the traversal that disposed the editors. Without positive confirmation
        // the flag stays on this window, including after a later Sign In.
        decor.post {
            if (decor.getTag(key) === owner) releaseAfterReplacement(decor, owner)
        }
    }
}

@RequiresApi(35)
private fun Window.releaseAfterReplacement(decor: View, owner: Any) {
    val key = R.id.sign_in_capture_owner
    val root = decor.rootSurfaceControl ?: return
    fun stillOwned() = decor.getTag(key) === owner && decor.isAttachedToWindow &&
        decor.rootSurfaceControl === root && decor.isHardwareAccelerated &&
        decor.isShown && decor.windowVisibility == View.VISIBLE

    if (!stillOwned()) return
    // A transaction can be applied separately if a draw is skipped. First require
    // submission of a credential-free draw, then confirm presentation on its redraw.
    decor.viewTreeObserver.registerFrameCommitCallback {
        if (!stillOwned()) return@registerFrameCommitCallback
        val requestedAt = System.nanoTime()
        var accepted = false
        try {
            SurfaceControl.Transaction().use { transaction ->
                transaction.addTransactionCompletedListener(context.mainExecutor) { stats ->
                    if (accepted && stillOwned() && stats.confirmsPresentation(requestedAt)) {
                        decor.setTag(key, null)
                        clearFlags(FLAG_SECURE)
                    }
                }
                if (root.applyTransactionOnDraw(transaction)) {
                    decor.invalidate()
                    accepted = true
                }
            }
        } catch (_: RuntimeException) {
            // A lost surface or rejected transaction must never authorize release.
            accepted = false
        }
    }
    decor.invalidate()
}

@RequiresApi(35)
private fun SurfaceControl.TransactionStats.confirmsPresentation(requestedAt: Long): Boolean =
    try {
        presentFence.use { fence ->
            // A wait on an invalid fence can succeed. Never block the UI or trust a
            // pending, failed or older presentation.
            fence.isValid && fence.await(Duration.ZERO) &&
                latchTimeNanos >= requestedAt && fence.signalTime in latchTimeNanos..System.nanoTime()
        }
    } catch (_: RuntimeException) {
        false
    }
