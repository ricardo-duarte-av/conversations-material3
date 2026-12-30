package eu.siacs.conversations.m3.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import eu.siacs.conversations.R
import eu.siacs.conversations.entities.Account
import eu.siacs.conversations.m3.data.XmppController
import eu.siacs.conversations.m3.data.rememberRevision
import eu.siacs.conversations.m3.data.rememberService
import eu.siacs.conversations.m3.ui.components.BackButton
import eu.siacs.conversations.m3.ui.components.MorphingBlob

@Composable
fun LoadingScreen() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            LoadingIndicator(Modifier.size(72.dp))
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(R.string.m3_waiting_for_service),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun WelcomeScreen(onLogin: () -> Unit, onRegister: () -> Unit, onRestore: () -> Unit = {}) {
    Scaffold { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))
            MorphingBlob(Modifier.size(260.dp)) {
                Icon(
                    painterResource(R.drawable.ic_launcher_monochrome),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(220.dp),
                )
            }
            Spacer(Modifier.height(40.dp))
            Text(
                stringResource(R.string.m3_welcome_title),
                style = MaterialTheme.typography.displayMediumEmphasized,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.m3_welcome_body),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.widthIn(max = 420.dp),
            )
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(32.dp))
            val height = ButtonDefaults.MediumContainerHeight
            Button(
                onClick = onLogin,
                shapes = ButtonDefaults.shapesFor(height),
                contentPadding = ButtonDefaults.contentPaddingFor(height),
                modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp).heightIn(min = height),
            ) {
                Text(stringResource(R.string.m3_welcome_login), style = ButtonDefaults.textStyleFor(height))
            }
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(
                onClick = onRegister,
                shapes = ButtonDefaults.shapesFor(height),
                contentPadding = ButtonDefaults.contentPaddingFor(height),
                modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp).heightIn(min = height),
            ) {
                Text(stringResource(R.string.m3_welcome_register), style = ButtonDefaults.textStyleFor(height))
            }
            Spacer(Modifier.height(4.dp))
            androidx.compose.material3.TextButton(onClick = onRestore) { Text(stringResource(R.string.restore_backup)) }
            Spacer(Modifier.height(8.dp))
        }
        }
    }
}

/** UI state of the sign-in form. */
data class LoginUiState(
    val address: String = "",
    val password: String = "",
    val hostname: String = "",
    val port: String = "",
    val addressError: String? = null,
    val connecting: Boolean = false,
    val statusText: String? = null,
    val statusIsError: Boolean = false,
)

@Composable
fun LoginRoute(register: Boolean, controller: XmppController, onBack: () -> Unit, onDone: () -> Unit) {
    val resources = LocalResources.current
    val service by rememberService()
    val revision by rememberRevision()
    var state by remember { mutableStateOf(LoginUiState()) }
    var accountUuid by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(revision, accountUuid) {
        val uuid = accountUuid ?: return@LaunchedEffect
        val account = service?.accounts?.firstOrNull { it.uuid == uuid } ?: return@LaunchedEffect
        val status = account.status
        when {
            status == Account.State.ONLINE -> onDone()
            status.isError ->
                state = state.copy(connecting = false, statusText = resources.getString(status.readableId), statusIsError = true)
            else -> state = state.copy(connecting = true, statusText = resources.getString(status.readableId), statusIsError = false)
        }
    }

    LoginScreen(
        register = register,
        state = state,
        onStateChange = { state = it },
        onBack = onBack,
        onSubmit = {
            val existing = accountUuid
            if (existing != null && controller.account(existing)?.jid?.asBareJid()?.toString() == state.address.trim()) {
                controller.retryLogin(existing, state.password, state.hostname.ifBlank { null }, state.port.toIntOrNull())
                state = state.copy(connecting = true, statusText = null, statusIsError = false)
            } else {
                if (existing != null) controller.deleteAccount(existing)
                when (
                    val result =
                        controller.login(
                            state.address,
                            state.password,
                            register,
                            state.hostname.ifBlank { null },
                            state.port.toIntOrNull(),
                        )
                ) {
                    is XmppController.LoginResult.Started -> {
                        accountUuid = result.accountUuid
                        state = state.copy(connecting = true, addressError = null, statusText = null, statusIsError = false)
                    }
                    is XmppController.LoginResult.InvalidAddress -> state = state.copy(addressError = result.message)
                    is XmppController.LoginResult.Failed ->
                        state = state.copy(statusText = result.message, statusIsError = true)
                }
            }
        },
    )
}

@Composable
fun LoginScreen(
    register: Boolean,
    state: LoginUiState,
    onStateChange: (LoginUiState) -> Unit,
    onBack: () -> Unit,
    onSubmit: () -> Unit,
) {
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    val canSubmit = state.address.contains('@') && state.password.isNotEmpty() && !state.connecting
    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { BackButton(onBack) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding).imePadding()) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(horizontal = 24.dp),
        ) {
            Box(
                Modifier.size(88.dp).background(MaterialTheme.colorScheme.tertiaryContainer, MaterialShapes.Sunny.toShape()),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (register) Icons.Rounded.AlternateEmail else Icons.Rounded.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(36.dp),
                )
            }
            Spacer(Modifier.height(24.dp))
            Text(
                stringResource(if (register) R.string.m3_register_title else R.string.m3_login_title),
                style = MaterialTheme.typography.displaySmallEmphasized,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(if (register) R.string.m3_register_subtitle else R.string.m3_login_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(32.dp))
            OutlinedTextField(
                value = state.address,
                onValueChange = { onStateChange(state.copy(address = it, addressError = null)) },
                label = { Text(stringResource(R.string.m3_address)) },
                leadingIcon = { Icon(Icons.Rounded.AlternateEmail, null) },
                isError = state.addressError != null,
                supportingText = state.addressError?.let { { Text(it) } },
                singleLine = true,
                enabled = !state.connecting,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = state.password,
                onValueChange = { onStateChange(state.copy(password = it)) },
                label = { Text(stringResource(R.string.m3_password)) },
                leadingIcon = { Icon(Icons.Rounded.Key, null) },
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription =
                                stringResource(if (showPassword) R.string.m3_hide_password else R.string.m3_show_password),
                        )
                    }
                },
                singleLine = true,
                enabled = !state.connecting,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (canSubmit) onSubmit() }),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(4.dp))
            TextButton(onClick = { advanced = !advanced }, enabled = !state.connecting) {
                Text(stringResource(R.string.m3_advanced))
                Spacer(Modifier.width(4.dp))
                Icon(if (advanced) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown, null)
            }
            AnimatedVisibility(advanced, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = state.hostname,
                        onValueChange = { onStateChange(state.copy(hostname = it)) },
                        label = { Text(stringResource(R.string.m3_hostname)) },
                        singleLine = true,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.weight(2f),
                    )
                    OutlinedTextField(
                        value = state.port,
                        onValueChange = { value -> onStateChange(state.copy(port = value.filter { it.isDigit() }.take(5))) },
                        label = { Text(stringResource(R.string.m3_port)) },
                        placeholder = { Text("5222") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            AnimatedContent(
                targetState = Triple(state.connecting, state.statusText, state.statusIsError),
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "status",
            ) { (connecting, text, isError) ->
                when {
                    connecting ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                            shape = MaterialTheme.shapes.extraLarge,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                ContainedLoadingIndicator(Modifier.size(48.dp))
                                Spacer(Modifier.width(16.dp))
                                Text(
                                    text ?: stringResource(R.string.m3_connecting),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    isError && text != null ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            shape = MaterialTheme.shapes.extraLarge,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                                Spacer(Modifier.width(16.dp))
                                Text(
                                    text,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            }
                        }
                    else -> Spacer(Modifier.height(1.dp))
                }
            }
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(24.dp))
            val height = ButtonDefaults.MediumContainerHeight
            Button(
                onClick = onSubmit,
                enabled = canSubmit,
                shapes = ButtonDefaults.shapesFor(height),
                contentPadding = ButtonDefaults.contentPaddingFor(height),
                modifier = Modifier.fillMaxWidth().heightIn(min = height).navigationBarsPadding(),
            ) {
                Text(stringResource(R.string.m3_continue), style = ButtonDefaults.textStyleFor(height))
            }
            Spacer(Modifier.height(16.dp))
        }
        }
    }
}
