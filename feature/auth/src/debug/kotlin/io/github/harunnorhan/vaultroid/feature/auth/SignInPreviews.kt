package io.github.harunnorhan.vaultroid.feature.auth

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidTheme
import io.github.harunnorhan.vaultroid.core.domain.auth.DemoIdentity
import io.github.harunnorhan.vaultroid.core.domain.auth.SignInValidator.IdentifierError

@Preview(name = "Compact", widthDp = 393, heightDp = 852)
@Preview(name = "Compact, 200% text", widthDp = 320, heightDp = 480, fontScale = 2f)
@Preview(name = "Expanded", widthDp = 960, heightDp = 840)
@Preview(name = "Short landscape", widthDp = 720, heightDp = 320)
@Composable
private fun DefaultPreview() = PreviewForm(SignInUiState())

@Preview(name = "Field validation", widthDp = 393, heightDp = 900)
@Composable
private fun ValidationPreview() = PreviewForm(
    SignInUiState(identifierError = IdentifierError.Required, passwordMissing = true),
)

@Preview(name = "Authentication failure", widthDp = 393, heightDp = 852)
@Composable
private fun FailurePreview() = PreviewForm(SignInUiState(invalidCredentials = true))

@Preview(name = "Loading", widthDp = 393, heightDp = 852)
@Composable
private fun LoadingPreview() = PreviewForm(SignInUiState(isSubmitting = true))

@Preview(name = "Session locked", widthDp = 393, heightDp = 852)
@Preview(name = "Session locked, 200% text", widthDp = 320, heightDp = 480, fontScale = 2f)
@Composable
private fun LockedPreview() = PreviewForm(
    SignInUiState(session = SessionState.Locked(DemoIdentity("preview"), LockReason.Inactivity)),
)

@Preview(name = "Visible password", widthDp = 393, heightDp = 852)
@Composable
private fun VisibilityPreview() = PreviewForm(SignInUiState(), visible = true)

@Composable
private fun PreviewForm(state: SignInUiState, visible: Boolean = false) {
    val fields = remember {
        SignInFields().apply {
            if (visible) {
                populate("preview@example.invalid", "Preview only")
                this.visible = true
            }
        }
    }
    VaultroidTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            SignInContent(state, fields, submit = {}, useDemo = {}, onLogout = {})
        }
    }
}
