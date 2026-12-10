package io.github.harunnorhan.vaultroid.feature.onboarding

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidTheme

@Preview(name = "01 Banking", widthDp = 393, heightDp = 852)
@Composable
private fun BankingPreview() = PagePreview(OnboardingPage.Banking)

@Preview(name = "02 Security", widthDp = 393, heightDp = 852)
@Composable
private fun SecurityPreview() = PagePreview(OnboardingPage.Security)

@Preview(name = "03 Spending", widthDp = 393, heightDp = 852)
@Preview(name = "Compact, 200% text", widthDp = 320, heightDp = 480, fontScale = 2f)
@Preview(name = "Expanded", widthDp = 960, heightDp = 760)
@Composable
private fun SpendingPreview() = PagePreview(OnboardingPage.Analytics)

@Composable
private fun PagePreview(page: OnboardingPage) {
    VaultroidTheme {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            OnboardingPageContent(
                page = page,
                selectedPage = page.ordinal,
                actionsEnabled = true,
                isSaving = false,
                saveFailed = false,
                onNext = {},
                onComplete = {},
            )
        }
    }
}
