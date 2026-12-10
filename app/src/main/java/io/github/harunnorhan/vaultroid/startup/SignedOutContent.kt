package io.github.harunnorhan.vaultroid.startup

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.harunnorhan.vaultroid.R
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidWordmark
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.github.harunnorhan.vaultroid.core.designsystem.R as DesignSystemR

@Composable
internal fun SignedOutContent(modifier: Modifier = Modifier) {
    val resources = LocalResources.current
    val wave by produceState<ImageBitmap?>(null, resources) {
        value = withContext(Dispatchers.IO) {
            BitmapFactory.decodeResource(resources, DesignSystemR.drawable.bg_splash_wave)?.asImageBitmap()
        }
    }

    Box(modifier.fillMaxSize()) {
        wave?.let { bitmap ->
            Image(
                bitmap = bitmap,
                contentDescription = null,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 480.dp)
                    .fillMaxWidth()
                    .fillMaxHeight(),
                alignment = Alignment.BottomCenter,
                contentScale = ContentScale.Fit,
                alpha = 0.35f,
            )
        }
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(VaultroidSpacing.D24),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D24, Alignment.CenterVertically),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(VaultroidSpacing.D8),
            ) {
                Image(
                    painter = painterResource(DesignSystemR.drawable.ic_vaultroid_logo_primary),
                    contentDescription = null,
                    modifier = Modifier.size(96.dp),
                )
                VaultroidWordmark(stringResource(R.string.app_name), Modifier.width(200.dp))
                Text(
                    text = stringResource(R.string.brand_tagline),
                    style = MaterialTheme.typography.bodyMedium,
                    fontStyle = FontStyle.Italic,
                    textAlign = TextAlign.Center,
                )
            }
            Text(
                text = stringResource(R.string.signed_out_message),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
        }
    }
}
