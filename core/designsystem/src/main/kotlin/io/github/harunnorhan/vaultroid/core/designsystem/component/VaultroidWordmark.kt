package io.github.harunnorhan.vaultroid.core.designsystem.component

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import io.github.harunnorhan.vaultroid.core.designsystem.R

@Composable
fun VaultroidWordmark(contentDescription: String?, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.ic_vaultroid_wordmark_primary),
        contentDescription = contentDescription,
        modifier = modifier,
    )
}
