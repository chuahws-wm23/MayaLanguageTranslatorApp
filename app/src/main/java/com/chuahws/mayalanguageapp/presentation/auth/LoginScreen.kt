package com.chuahws.mayalanguageapp.presentation.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.chuahws.mayalanguageapp.presentation.components.AppGradientBackground
import com.chuahws.mayalanguageapp.presentation.theme.MayaSize

@Composable
fun LoginScreen(
    state: AuthUiState,
    firebaseConfigured: Boolean,
    onEmailChanged: (String) -> Unit,
    onPasswordChanged: (String) -> Unit,
    onLogin: () -> Unit,
    onRegister: () -> Unit,
    onForgotPassword: () -> Unit,
) {
    val focusManager = LocalFocusManager.current

    AppGradientBackground {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp).fillMaxWidth().fillMaxHeight()
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AuthHeader(
                title = "Sign in",
                subtitle = "Access your saved scans, favourites and activity.",
            )

            Spacer(Modifier.height(24.dp))

            AuthForm {
                if (!firebaseConfigured) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor =
                                MaterialTheme.colorScheme
                                    .secondaryContainer,
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                        ) {
                            Text(
                                text = "Development mode",
                                color =
                                    MaterialTheme.colorScheme.secondary,
                                style =
                                    MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text =
                                    "Firebase is not connected. Test accounts are session-only.",
                                color =
                                    MaterialTheme.colorScheme
                                        .onSurfaceVariant,
                                style =
                                    MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = state.email,
                    onValueChange = onEmailChanged,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.loading,
                    label = {
                        Text("Email address")
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Email,
                            contentDescription = null,
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = {
                            focusManager.moveFocus(
                                FocusDirection.Down
                            )
                        },
                    ),
                )

                PasswordField(
                    value = state.password,
                    onValueChange = onPasswordChanged,
                    label = "Password",
                    enabled = !state.loading,
                    imeAction = ImeAction.Done,
                    keyboardActions = KeyboardActions(
                        onDone = {
                            focusManager.clearFocus()
                            onLogin()
                        },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                state.message?.let {
                    val success =
                        state.registrationCompleted ||
                            state.passwordResetSent
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor =
                                if (success) {
                                    MaterialTheme.colorScheme
                                        .secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme
                                        .errorContainer
                                },
                        ),
                    ) {
                        Text(
                            text = it,
                            color =
                                if (success) {
                                    MaterialTheme.colorScheme
                                        .onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme
                                        .onErrorContainer
                                },
                            style =
                                MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp),
                        )
                    }
                }

                Button(
                    onClick = {
                        focusManager.clearFocus()
                        onLogin()
                    },
                    enabled = !state.loading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = MayaSize.buttonHeight),
                ) {
                    if (state.loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.height(20.dp),
                            strokeWidth = 2.dp,
                            color =
                                MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text(
                            "Sign in",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                TextButton(
                    onClick = onForgotPassword,
                    enabled = !state.loading,
                    modifier = Modifier.align(
                        Alignment.CenterHorizontally
                    ),
                ) {
                    Text("Forgot password?")
                }
            }

            TextButton(
                onClick = onRegister,
                enabled = !state.loading,
                modifier = Modifier.padding(top = 8.dp),
            ) {
                Text("New here? Create an account")
            }
        }
    }
}
