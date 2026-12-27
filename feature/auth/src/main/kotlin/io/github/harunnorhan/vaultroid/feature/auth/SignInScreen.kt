package io.github.harunnorhan.vaultroid.feature.auth

import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentDataType
import androidx.compose.ui.autofill.FillableData
import androidx.compose.ui.autofill.createFromText
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalAutofillManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDataType
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.fillableData
import androidx.compose.ui.semantics.getTextLayoutResult
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.inputText
import androidx.compose.ui.semantics.isSensitiveData
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onFillData
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidButton
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidPasswordField
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidTextField
import io.github.harunnorhan.vaultroid.core.designsystem.component.VaultroidWordmark
import io.github.harunnorhan.vaultroid.core.designsystem.icon.VaultroidIcons
import io.github.harunnorhan.vaultroid.core.designsystem.theme.VaultroidSpacing
import io.github.harunnorhan.vaultroid.core.domain.auth.SignInValidator.IdentifierError
import kotlinx.coroutines.flow.first
import io.github.harunnorhan.vaultroid.core.designsystem.R as DesignSystemR

// Keep editor contents local to this composition. TextFieldState's default saver also saves undo history.
@OptIn(ExperimentalFoundationApi::class)
internal class SignInFields {
    val identifier = TextFieldState()
    val password = TextFieldState()
    var visible by mutableStateOf(false)
    var reviewingIdentifier by mutableStateOf(false)

    fun clear() {
        reviewingIdentifier = false
        identifier.clearText()
        identifier.undoState.clearHistory()
        clearPassword()
    }

    fun clearPassword() {
        visible = false
        password.clearText()
        password.undoState.clearHistory()
    }

    fun populate(email: String, sample: String) {
        visible = false
        reviewingIdentifier = false
        identifier.setTextAndPlaceCursorAtEnd(email)
        password.setTextAndPlaceCursorAtEnd(sample)
        identifier.undoState.clearHistory()
        password.undoState.clearHistory()
    }
}

@Composable
fun SignInScreen(
    state: SignInUiState,
    onSubmit: (String, String) -> Unit,
    onInputChanged: () -> Unit,
    onAbandon: () -> Unit,
    fillDemo: ((String, String) -> Unit) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fields = remember { SignInFields() }
    val focus = LocalFocusManager.current
    val autofill = LocalAutofillManager.current
    val view = LocalView.current
    val activity = LocalActivity.current
    val abandon by rememberUpdatedState(onAbandon)
    val inputChanged by rememberUpdatedState(onInputChanged)

    DisposableEffect(view, activity) {
        val release = activity?.window?.protectSignIn()
        val previous = view.importantForAutofill
        view.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        val listener = ViewTreeObserver.OnWindowFocusChangeListener { focused ->
            // Overview can take focus while this Activity remains RESUMED.
            if (!focused) {
                fields.visible = false
                fields.reviewingIdentifier = false
            }
        }
        view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        onDispose {
            view.viewTreeObserver.removeOnWindowFocusChangeListener(listener)
            autofill?.cancel()
            fields.clear()
            if (activity?.isChangingConfigurations != true) abandon()
            view.importantForAutofill = previous
            release?.invoke()
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        fields.visible = false
        fields.reviewingIdentifier = false
        autofill?.cancel()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        fields.clear()
        if (activity?.isChangingConfigurations != true) abandon()
    }
    LaunchedEffect(state.resetCount) { fields.clear() }
    if (state.invalidCredentials || state.passwordMissing || state.identifierError != null) {
        LaunchedEffect(state) {
            val identifier = fields.identifier.text
            snapshotFlow { fields.identifier.text != identifier || fields.password.text.isNotEmpty() }.first { it }
            inputChanged()
        }
    }

    SignInContent(
        state = state,
        fields = fields,
        submit = {
            if (!state.isSubmitting) {
                autofill?.cancel()
                focus.clearFocus()
                onSubmit(fields.identifier.text.toString(), fields.password.text.toString())
                fields.clearPassword()
            }
        },
        useDemo = {
            autofill?.cancel()
            focus.clearFocus()
            fillDemo(fields::populate)
            onInputChanged()
        },
        onLogout = {
            autofill?.cancel()
            focus.clearFocus()
            fields.clear()
            onLogout()
        },
        modifier = modifier,
    )
}

// Preserve field labels, edit actions and selection offsets without publishing typed values to
// semantics diagnostics or the platform's virtual autofill nodes, even during password reveal.
private fun Modifier.demoInput(field: TextFieldState) = semantics {
    isSensitiveData = true
    val redacted = AnnotatedString("•".repeat(field.text.length))
    inputText = redacted
    editableText = redacted
    // A layout result also contains the original text, including a revealed password.
    getTextLayoutResult { false }
    contentDataType = ContentDataType.None
    FillableData.createFromText("")?.let { fillableData = it }
    onFillData { false }
}

// Compose also prints EditableText in failed assertions. Keep native selection and editing
// over the length-preserving mask, and opt in to feedback for just the character at the caret.
@Composable
private fun IdentifierField(fields: SignInFields, active: Boolean, error: IdentifierError?) {
    val reviewing = fields.reviewingIdentifier
    val label = stringResource(if (reviewing) R.string.auth_stop_review else R.string.auth_start_review)
    val feedback = if (reviewing) {
        val input = fields.identifier
        val offset = input.selection.end
        if (offset == 0) {
            stringResource(R.string.auth_cursor_start)
        } else {
            val code = Character.codePointBefore(input.text, offset)
            val name = Character.getName(code) ?: stringResource(R.string.auth_unknown_character)
            stringResource(R.string.auth_cursor_after, offset, name)
        }
    } else null
    // Keep the live feedback separate. TalkBack gives the editor's own masked text
    // precedence over its state description during character navigation.
    val region = if (feedback == null) Modifier else Modifier.semantics {
        contentDescription = feedback
        liveRegion = LiveRegionMode.Polite
        isSensitiveData = true
    }
    Box(region) {
        VaultroidTextField(
            state = fields.identifier,
            label = stringResource(R.string.auth_identifier),
            modifier = Modifier.testTag("auth_identifier").demoInput(fields.identifier)
                .onFocusChanged { if (!it.isFocused) fields.reviewingIdentifier = false }
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction(label) {
                            fields.reviewingIdentifier = !fields.reviewingIdentifier
                            true
                        },
                    )
                },
            enabled = active,
            leadingIcon = { Icon(painterResource(VaultroidIcons.User), contentDescription = null) },
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
            error = when (error) {
                IdentifierError.Required -> stringResource(R.string.auth_identifier_required)
                IdentifierError.InvalidFormat -> stringResource(R.string.auth_identifier_format)
                null -> null
            },
        )
    }
}

@Composable
internal fun SignInContent(
    state: SignInUiState,
    fields: SignInFields,
    submit: () -> Unit,
    useDemo: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val active = !state.isSubmitting
    val locked = state.session as? SessionState.Locked
    val unavailable = stringResource(R.string.auth_unavailable)
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val glow = painterResource(DesignSystemR.drawable.bg_ambient_glow)
        Image(glow, null, Modifier.align(Alignment.TopEnd).width(296.dp).graphicsLayer { scaleY = -1f }, alpha = 0.6f)
        Image(glow, null, Modifier.align(Alignment.BottomStart).width(296.dp).graphicsLayer { scaleX = -1f }, alpha = 0.45f)
        Column(
            modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = VaultroidSpacing.D24, vertical = VaultroidSpacing.D16),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (locked == null) SignInHeader(unavailable) else LockedSessionHeader(locked.reason)
            DemoDisclosure(active, useDemo)
            Spacer(Modifier.height(VaultroidSpacing.D8))
            IdentifierField(fields, active, state.identifierError)
            Spacer(Modifier.height(VaultroidSpacing.D8))
            VaultroidPasswordField(
                state = fields.password,
                label = stringResource(R.string.auth_password),
                visible = fields.visible,
                visibilityActionLabel = stringResource(
                    if (fields.visible) R.string.auth_hide_password else R.string.auth_show_password,
                ),
                onToggleVisibility = { fields.visible = !fields.visible },
                onDone = submit,
                enabled = active,
                modifier = Modifier.testTag("auth_password").demoInput(fields.password),
                error = if (state.passwordMissing) stringResource(R.string.auth_password_required) else null,
            )
            if (locked == null) {
                Text(
                    stringResource(R.string.auth_forgot),
                    modifier = Modifier.align(Alignment.End).unavailable(Role.Button, unavailable)
                        .padding(vertical = VaultroidSpacing.D16),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Spacer(Modifier.height(VaultroidSpacing.D16))
            }
            if (state.invalidCredentials) {
                Text(
                    stringResource(R.string.auth_invalid),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        .padding(bottom = VaultroidSpacing.D12),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            VaultroidButton(
                text = stringResource(if (locked == null) R.string.auth_sign_in else R.string.auth_unlock),
                onClick = submit,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("auth_submit"),
                loading = state.isSubmitting,
                loadingLabel = stringResource(if (locked == null) R.string.auth_loading else R.string.auth_unlocking),
                trailingIcon = { Icon(painterResource(VaultroidIcons.Forward), contentDescription = null) },
            )
            if (locked == null) {
                UnavailableBiometrics(unavailable)
            } else {
                TextButton(
                    onClick = onLogout,
                    modifier = Modifier.heightIn(min = VaultroidSpacing.D48).testTag("auth_logout"),
                ) { Text(stringResource(R.string.auth_logout)) }
            }
        }
    }
}

@Composable
private fun SignInHeader(unavailable: String) {
    Image(
        painterResource(DesignSystemR.drawable.ic_vaultroid_logo_primary),
        contentDescription = null,
        modifier = Modifier.size(72.dp),
    )
    Spacer(Modifier.height(VaultroidSpacing.D4))
    VaultroidWordmark(stringResource(R.string.auth_brand), Modifier.width(160.dp))
    Text(
        stringResource(R.string.auth_tagline),
        style = MaterialTheme.typography.bodyMedium,
        fontStyle = FontStyle.Italic,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(VaultroidSpacing.D24))
    SignInSegments(unavailable)
}

@Composable
private fun LockedSessionHeader(reason: LockReason) {
    val message = when (reason) {
        LockReason.Inactivity -> R.string.auth_timeout_inactivity
        LockReason.Background -> R.string.auth_timeout_background
    }
    Text(
        stringResource(R.string.auth_session_locked),
        modifier = Modifier.semantics {
            heading()
            liveRegion = LiveRegionMode.Polite
        },
        style = MaterialTheme.typography.headlineSmall,
        textAlign = TextAlign.Center,
    )
    Text(
        stringResource(message),
        modifier = Modifier.padding(vertical = VaultroidSpacing.D12),
        style = MaterialTheme.typography.bodyMedium,
        textAlign = TextAlign.Center,
    )
}

private fun Modifier.unavailable(controlRole: Role, reason: String) = semantics(mergeDescendants = true) {
    role = controlRole
    disabled()
    stateDescription = reason
}

@Composable
private fun SignInSegments(unavailable: String) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.extraLarge),
    ) {
        val stack = maxWidth < 260.dp * LocalDensity.current.fontScale
        FlowRow(Modifier.fillMaxWidth(), maxItemsInEachRow = if (stack) 1 else 2) {
            val cell = Modifier.weight(1f).heightIn(min = VaultroidSpacing.D48)
            Box(
                cell.background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraLarge)
                    .semantics(mergeDescendants = true) {
                        role = Role.Tab
                        selected = true
                        heading()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(R.string.auth_sign_in),
                    color = MaterialTheme.colorScheme.onPrimary,
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                )
            }
            Box(cell.unavailable(Role.Tab, unavailable), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.auth_create),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun DemoDisclosure(active: Boolean, useDemo: () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.auth_demo), style = MaterialTheme.typography.labelLarge)
        TextButton(
            onClick = useDemo,
            modifier = Modifier.heightIn(min = VaultroidSpacing.D48).testTag("auth_fill_demo"),
            enabled = active,
        ) { Text(stringResource(R.string.auth_fill)) }
    }
    Text(
        stringResource(R.string.auth_disclosure),
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun UnavailableBiometrics(unavailable: String) {
    Row(Modifier.padding(vertical = VaultroidSpacing.D12), verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f))
        Text(stringResource(R.string.auth_or), Modifier.padding(horizontal = VaultroidSpacing.D12))
        HorizontalDivider(Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(VaultroidSpacing.D24)) {
        listOf(VaultroidIcons.Fingerprint to R.string.auth_fingerprint, VaultroidIcons.Scan to R.string.auth_face)
            .forEach { (icon, labelId) ->
                val label = stringResource(labelId)
                Box(
                    Modifier.size(64.dp).background(MaterialTheme.colorScheme.surface, MaterialTheme.shapes.large)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.large)
                        .unavailable(Role.Button, unavailable).semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(icon),
                        contentDescription = null,
                        modifier = Modifier.size(VaultroidSpacing.D32),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
    }
    Spacer(Modifier.height(VaultroidSpacing.D12))
    Text(
        stringResource(R.string.auth_unavailable_note),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}
