package io.github.harunnorhan.vaultroid.core.designsystem.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidRadius
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing

@Composable
fun VaultroidPasswordField(
    state: TextFieldState,
    label: String,
    visible: Boolean,
    visibilityActionLabel: String,
    onToggleVisibility: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    error: String? = null,
    enabled: Boolean = true,
) {
    OutlinedSecureTextField(
        state = state,
        modifier = modifier.fillMaxWidth().semantics { if (error != null) this.error(error) },
        enabled = enabled,
        label = { Text(label) },
        labelPosition = fieldLabelPosition(),
        leadingIcon = { Icon(painterResource(VaultroidIcons.Lock), contentDescription = null) },
        trailingIcon = {
            IconButton(onClick = onToggleVisibility, enabled = enabled, modifier = Modifier.size(VaultroidSpacing.D48)) {
                Icon(
                    painterResource(if (visible) VaultroidIcons.Eye else VaultroidIcons.EyeOff),
                    contentDescription = visibilityActionLabel,
                )
            }
        },
        supportingText = error?.let { { Text(it) } },
        isError = error != null,
        shape = RoundedCornerShape(VaultroidRadius.R12),
        colors = fieldColors(),
        textObfuscationMode = if (visible) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done,
        ),
        onKeyboardAction = { onDone() },
    )
}
