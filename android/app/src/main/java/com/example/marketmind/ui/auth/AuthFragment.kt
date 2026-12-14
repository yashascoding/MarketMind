package com.example.marketmind.ui.auth

import android.os.Bundle
import android.util.Patterns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavOptions
import androidx.navigation.fragment.findNavController
import com.example.marketmind.R
import com.example.marketmind.data.cache.SettingsDataStore
import com.example.marketmind.domain.model.MarketMood
import com.example.marketmind.ui.common.AppTelemetryViewModel
import com.example.marketmind.ui.components.GlassCard
import com.example.marketmind.ui.components.HapticPrimaryButton
import com.example.marketmind.ui.components.MarketMindBrandOrb
import com.example.marketmind.ui.components.MoodBadgePill
import com.example.marketmind.ui.components.RegimeMeshBackground
import com.example.marketmind.ui.theme.LocalReducedMotion
import com.example.marketmind.ui.theme.MarketMindComposeTheme
import com.example.marketmind.ui.theme.MarketMindTheme
import com.example.marketmind.ui.theme.tabularStyle
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

class AuthFragment : Fragment() {

    private val telemetryViewModel: AppTelemetryViewModel by activityViewModels()

    private var isSignUpState by mutableStateOf(false)
    private var nameState by mutableStateOf("")
    private var emailState by mutableStateOf("")
    private var passwordState by mutableStateOf("")
    private var confirmPasswordState by mutableStateOf("")
    private var nameError by mutableStateOf<String?>(null)
    private var emailError by mutableStateOf<String?>(null)
    private var passwordError by mutableStateOf<String?>(null)
    private var confirmPasswordError by mutableStateOf<String?>(null)
    private var bannerMessage by mutableStateOf<String?>(null)
    private var isSubmitting by mutableStateOf(false)
    private var isGoogleSubmitting by mutableStateOf(false)
    private var errorShakeTrigger by mutableStateOf(0)
    private var canUseBiometrics by mutableStateOf(false)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val themeMode by telemetryViewModel.themeMode.collectAsStateWithLifecycle()
                val mood by telemetryViewModel.activeMood.collectAsStateWithLifecycle()
                val currency by telemetryViewModel.currencyCode.collectAsStateWithLifecycle()
                val reducedMotion by telemetryViewModel.reducedMotionOverride.collectAsStateWithLifecycle()
                val liveRisk by telemetryViewModel.liveRisk.collectAsStateWithLifecycle()

                MarketMindComposeTheme(
                    themeMode = themeMode,
                    mood = mood,
                    currencyCode = currency,
                    reducedMotionOverride = reducedMotion
                ) {
                    AuthScreen(
                        isSignUp = isSignUpState,
                        name = nameState,
                        email = emailState,
                        password = passwordState,
                        confirmPassword = confirmPasswordState,
                        nameError = nameError,
                        emailError = emailError,
                        passwordError = passwordError,
                        confirmPasswordError = confirmPasswordError,
                        bannerMessage = bannerMessage,
                        isSubmitting = isSubmitting,
                        isGoogleSubmitting = isGoogleSubmitting,
                        canUseBiometrics = canUseBiometrics,
                        shakeTrigger = errorShakeTrigger,
                        mood = mood,
                        previewRiskPct = liveRisk?.probability ?: 34.2f,
                        onNameChange = { nameState = it; nameError = null },
                        onEmailChange = { emailState = it; emailError = null },
                        onPasswordChange = { passwordState = it; passwordError = null },
                        onConfirmPasswordChange = { confirmPasswordState = it; confirmPasswordError = null },
                        onToggleMode = {
                            isSignUpState = !isSignUpState
                            clearValidationErrors()
                            bannerMessage = null
                        },
                        onSubmit = { submitCredentials() },
                        onGoogleSignIn = { signInWithGoogle() },
                        onBiometricUnlock = { triggerBiometricPrompt() },
                        onDemoMode = { openDemoDashboard() }
                    )
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val biometricStatus = BiometricManager.from(requireContext()).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
        )
        canUseBiometrics = biometricStatus == BiometricManager.BIOMETRIC_SUCCESS

        viewLifecycleOwner.lifecycleScope.launch {
            val ds = SettingsDataStore(requireContext())
            val bioLockEnabled = ds.biometricEnabled.first()
            val signedInUser = getFirebaseAuth()?.currentUser
            if (signedInUser != null && !bioLockEnabled) {
                ds.saveDemoMode(false)
                telemetryViewModel.refreshTelemetry()
                navigateToDashboard()
            } else if (signedInUser != null && bioLockEnabled && canUseBiometrics) {
                triggerBiometricPrompt()
            }
        }
    }

    private fun triggerBiometricPrompt() {
        val executor = ContextCompat.getMainExecutor(requireContext())
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    val auth = getFirebaseAuth()
                    if (auth?.currentUser != null) {
                        viewLifecycleOwner.lifecycleScope.launch {
                            SettingsDataStore(requireContext()).saveDemoMode(false)
                            telemetryViewModel.refreshTelemetry()
                            navigateToDashboard()
                        }
                    } else {
                        bannerMessage = "Sign in with email or Google first to link biometric unlock, or tap Explore Demo Dashboard."
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                    ) {
                        bannerMessage = errString.toString()
                    }
                }
            }
        )

        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock MarketMind Vault")
            .setSubtitle("Verify identity to access portfolio & crisis telemetry")
            .setNegativeButtonText("Use credentials")
            .build()
        prompt.authenticate(info)
    }

    private fun submitCredentials() {
        if (!validateInputs()) {
            errorShakeTrigger++
            return
        }

        val auth = getFirebaseAuth()
        if (auth == null) {
            bannerMessage = getString(R.string.auth_firebase_setup_required)
            return
        }

        val name = nameState.trim()
        val email = emailState.trim()
        val password = passwordState
        val task = if (isSignUpState) {
            auth.createUserWithEmailAndPassword(email, password)
        } else {
            auth.signInWithEmailAndPassword(email, password)
        }

        bannerMessage = null
        isSubmitting = true
        isGoogleSubmitting = false

        task.addOnCompleteListener { result ->
            if (!isAdded) return@addOnCompleteListener
            if (!result.isSuccessful) {
                isSubmitting = false
                bannerMessage = getString(authErrorMessage(result.exception))
                errorShakeTrigger++
                return@addOnCompleteListener
            }

            if (isSignUpState) {
                val user = auth.currentUser
                if (user == null) {
                    isSubmitting = false
                    bannerMessage = getString(R.string.auth_error_generic)
                    return@addOnCompleteListener
                }
                val profile = UserProfileChangeRequest.Builder()
                    .setDisplayName(name)
                    .build()
                user.updateProfile(profile).addOnCompleteListener { profileResult ->
                    if (!isAdded) return@addOnCompleteListener
                    if (!profileResult.isSuccessful) {
                        Toast.makeText(
                            requireContext(),
                            R.string.auth_profile_name_update_failed,
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    finishAuthentication()
                }
            } else {
                finishAuthentication()
            }
        }
    }

    private fun signInWithGoogle() {
        val auth = getFirebaseAuth()
        if (auth == null) {
            bannerMessage = getString(R.string.auth_firebase_setup_required)
            return
        }

        val webClientIdResource = resources.getIdentifier(
            "default_web_client_id",
            "string",
            requireContext().packageName
        )
        if (webClientIdResource == 0 || getString(webClientIdResource).isBlank()) {
            bannerMessage = getString(R.string.auth_google_setup_required)
            return
        }

        val context = requireContext()
        val webClientId = getString(webClientIdResource)
        bannerMessage = null
        isSubmitting = true
        isGoogleSubmitting = true

        viewLifecycleOwner.lifecycleScope.launch {
            val credential = try {
                val googleIdOption = GetGoogleIdOption.Builder()
                    .setServerClientId(webClientId)
                    .setFilterByAuthorizedAccounts(false)
                    .build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()
                CredentialManager.create(context).getCredential(context, request).credential
            } catch (_: GetCredentialCancellationException) {
                if (isAdded) {
                    isSubmitting = false
                    isGoogleSubmitting = false
                }
                return@launch
            } catch (_: GetCredentialException) {
                if (!isAdded) return@launch
                isSubmitting = false
                isGoogleSubmitting = false
                bannerMessage = getString(R.string.auth_google_error)
                return@launch
            }

            if (!isAdded) return@launch
            if (credential !is CustomCredential ||
                credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                isSubmitting = false
                isGoogleSubmitting = false
                bannerMessage = getString(R.string.auth_google_error)
                return@launch
            }

            val idToken = try {
                GoogleIdTokenCredential.createFrom(credential.data).idToken
            } catch (_: GoogleIdTokenParsingException) {
                isSubmitting = false
                isGoogleSubmitting = false
                bannerMessage = getString(R.string.auth_google_error)
                return@launch
            }

            auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null))
                .addOnCompleteListener { result ->
                    if (!isAdded) return@addOnCompleteListener
                    if (!result.isSuccessful) {
                        isSubmitting = false
                        isGoogleSubmitting = false
                        bannerMessage = getString(authErrorMessage(result.exception, googleSignIn = true))
                        return@addOnCompleteListener
                    }
                    finishAuthentication()
                }
        }
    }

    private fun getFirebaseAuth(): FirebaseAuth? {
        val app = FirebaseApp.getApps(requireContext())
            .firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
            ?: return null
        return FirebaseAuth.getInstance(app)
    }

    private fun authErrorMessage(error: Exception?, googleSignIn: Boolean = false): Int {
        return when ((error as? FirebaseAuthException)?.errorCode) {
            "ERROR_INVALID_EMAIL" -> R.string.auth_error_email_invalid
            "ERROR_INVALID_CREDENTIAL",
            "ERROR_WRONG_PASSWORD",
            "ERROR_USER_NOT_FOUND" -> R.string.auth_error_credentials
            "ERROR_EMAIL_ALREADY_IN_USE" -> R.string.auth_error_email_in_use
            "ERROR_WEAK_PASSWORD" -> R.string.auth_error_password_weak
            "ERROR_NETWORK_REQUEST_FAILED" -> R.string.auth_error_network
            "ERROR_TOO_MANY_REQUESTS" -> R.string.auth_error_rate_limited
            "ERROR_OPERATION_NOT_ALLOWED" -> if (googleSignIn) {
                R.string.auth_google_provider_disabled
            } else {
                R.string.auth_error_provider_disabled
            }
            else -> R.string.auth_error_generic
        }
    }

    private fun finishAuthentication() {
        passwordState = ""
        confirmPasswordState = ""
        isSubmitting = false
        isGoogleSubmitting = false
        viewLifecycleOwner.lifecycleScope.launch {
            SettingsDataStore(requireContext()).saveDemoMode(false)
            telemetryViewModel.clearAuthError()
            telemetryViewModel.refreshTelemetry()
            navigateToDashboard()
        }
    }

    private fun navigateToDashboard() {
        if (!isAdded) return
        val options = NavOptions.Builder()
            .setPopUpTo(R.id.navigation_auth, true)
            .setLaunchSingleTop(true)
            .build()
        findNavController().navigate(R.id.action_auth_to_dashboard, null, options)
    }

    private fun validateInputs(): Boolean {
        clearValidationErrors()
        val name = nameState.trim()
        val email = emailState.trim()
        val password = passwordState

        if (isSignUpState && name.isBlank()) {
            nameError = getString(R.string.auth_error_name_required)
            return false
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            emailError = getString(R.string.auth_error_email_invalid)
            return false
        }
        if (password.length < 8) {
            passwordError = getString(R.string.auth_error_password_short)
            return false
        }
        if (isSignUpState && password != confirmPasswordState) {
            confirmPasswordError = getString(R.string.auth_error_password_mismatch)
            return false
        }
        return true
    }

    private fun clearValidationErrors() {
        nameError = null
        emailError = null
        passwordError = null
        confirmPasswordError = null
    }

    private fun openDemoDashboard() {
        viewLifecycleOwner.lifecycleScope.launch {
            SettingsDataStore(requireContext()).saveDemoMode(true)
            telemetryViewModel.clearAuthError()
            telemetryViewModel.refreshTelemetry()
            Toast.makeText(requireContext(), R.string.auth_demo_toast, Toast.LENGTH_SHORT).show()
            navigateToDashboard()
        }
    }
}

@Composable
private fun AuthScreen(
    isSignUp: Boolean,
    name: String,
    email: String,
    password: String,
    confirmPassword: String,
    nameError: String?,
    emailError: String?,
    passwordError: String?,
    confirmPasswordError: String?,
    bannerMessage: String?,
    isSubmitting: Boolean,
    isGoogleSubmitting: Boolean,
    canUseBiometrics: Boolean,
    shakeTrigger: Int,
    mood: MarketMood,
    previewRiskPct: Float,
    onNameChange: (String) -> Unit,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onToggleMode: () -> Unit,
    onSubmit: () -> Unit,
    onGoogleSignIn: () -> Unit,
    onBiometricUnlock: () -> Unit,
    onDemoMode: () -> Unit
) {
    val palette = MarketMindTheme.palette
    val reducedMotion = LocalReducedMotion.current
    val haptic = LocalHapticFeedback.current
    var showPassword by remember { mutableStateOf(false) }
    var touchAura by remember { mutableStateOf(Offset(0.5f, 0.25f)) }

    val shakeOffset = remember { Animatable(0f) }
    LaunchedEffect(shakeTrigger) {
        if (shakeTrigger > 0 && !reducedMotion) {
            for (target in listOf(-12f, 12f, -8f, 8f, 0f)) {
                shakeOffset.animateTo(target, tween(45))
            }
        }
    }

    val logoScale by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "logoEntry"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    touchAura = Offset(
                        (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                        (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                    )
                }
            }
    ) {
        RegimeMeshBackground()

        // Interactive touch aura accent
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(palette.accent.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(touchAura.x * 1100f, touchAura.y * 1900f),
                        radius = 750f
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier.graphicsLayer {
                    scaleX = logoScale * 1.45f
                    scaleY = logoScale * 1.45f
                }
            ) {
                MarketMindBrandOrb(mood = mood)
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "MarketMind",
                style = MaterialTheme.typography.displaySmall.copy(fontSize = MaterialTheme.typography.headlineSmall.fontSize),
                color = palette.textPrimary
            )
            Text(
                text = "Predictive risk & portfolio intelligence.",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.accent
            )

            Spacer(modifier = Modifier.height(22.dp))

            GlassCard(
                modifier = Modifier.offset { IntOffset(shakeOffset.value.roundToInt(), 0) },
                accentGlow = palette.accent,
                elevated = true,
                contentPadding = PaddingValues(20.dp)
            ) {
                AnimatedContent(
                    targetState = isSignUp,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
                    label = "authHeader"
                ) { signUp ->
                    Column {
                        Text(
                            text = if (signUp) "Create your account" else "Welcome back",
                            style = MaterialTheme.typography.headlineSmall,
                            color = palette.textPrimary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (signUp) {
                                "Set up your MarketMind profile to unlock live telemetry."
                            } else {
                                "Sign in to access your market command center."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = palette.accent,
                    unfocusedBorderColor = palette.borderSpecular,
                    focusedTextColor = palette.textPrimary,
                    unfocusedTextColor = palette.textPrimary,
                    focusedLabelColor = palette.accent,
                    unfocusedLabelColor = palette.textSecondary,
                    errorBorderColor = palette.riskDanger
                )

                AnimatedVisibility(
                    visible = isSignUp,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column {
                        OutlinedTextField(
                            value = name,
                            onValueChange = onNameChange,
                            enabled = !isSubmitting,
                            label = { Text("Full name") },
                            leadingIcon = { Icon(Icons.Rounded.Person, null, tint = palette.textSecondary) },
                            isError = nameError != null,
                            supportingText = nameError?.let { { Text(it) } },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }

                OutlinedTextField(
                    value = email,
                    onValueChange = onEmailChange,
                    enabled = !isSubmitting,
                    label = { Text("Email address") },
                    leadingIcon = { Icon(Icons.Rounded.Email, null, tint = palette.textSecondary) },
                    isError = emailError != null,
                    supportingText = emailError?.let { { Text(it) } },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = password,
                    onValueChange = onPasswordChange,
                    enabled = !isSubmitting,
                    label = { Text("Password") },
                    leadingIcon = { Icon(Icons.Rounded.Lock, null, tint = palette.textSecondary) },
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password",
                                tint = palette.textSecondary
                            )
                        }
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    isError = passwordError != null,
                    supportingText = passwordError?.let { { Text(it) } },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (isSignUp) ImeAction.Next else ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { if (!isSignUp) onSubmit() }),
                    modifier = Modifier.fillMaxWidth()
                )

                AnimatedVisibility(
                    visible = isSignUp,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = onConfirmPasswordChange,
                            enabled = !isSubmitting,
                            label = { Text("Confirm password") },
                            leadingIcon = { Icon(Icons.Rounded.Lock, null, tint = palette.textSecondary) },
                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                            isError = confirmPasswordError != null,
                            supportingText = confirmPasswordError?.let { { Text(it) } },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = fieldColors,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                AnimatedVisibility(visible = !bannerMessage.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 10.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.riskWatch.copy(alpha = 0.14f))
                            .border(1.dp, palette.riskWatch.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = palette.riskWatch,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = bannerMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                HapticPrimaryButton(
                    text = when {
                        isSubmitting && !isGoogleSubmitting && isSignUp -> "Creating account..."
                        isSubmitting && !isGoogleSubmitting -> "Signing in..."
                        isSignUp -> "Create account"
                        else -> "Sign in"
                    },
                    onClick = onSubmit,
                    enabled = !isSubmitting,
                    icon = Icons.AutoMirrored.Rounded.ArrowForward,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onGoogleSignIn()
                    },
                    enabled = !isSubmitting,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, palette.borderSpecular),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Text(
                        text = if (isSubmitting && isGoogleSubmitting) "Connecting to Google..." else "Continue with Google",
                        style = MaterialTheme.typography.labelLarge,
                        color = palette.textPrimary
                    )
                }

                if (canUseBiometrics) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onBiometricUnlock()
                        },
                        enabled = !isSubmitting,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, palette.accent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fingerprint,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Quick Unlock with Biometrics",
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.accent
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isSignUp) "Already have an account?" else "New to MarketMind?",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    TextButton(onClick = onToggleMode, enabled = !isSubmitting) {
                        Text(
                            text = if (isSignUp) "Sign in" else "Create account",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = palette.accent
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDemoMode()
                },
                enabled = !isSubmitting,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, palette.borderSpecular),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(
                    text = "Explore Demo Dashboard",
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.textPrimary
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Live Market Mood Preview Pill
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = palette.surfaceGlass,
                border = BorderStroke(1.dp, palette.borderSubtle),
                modifier = Modifier.clickable { onDemoMode() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "LIVE MARKET MOOD",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textMuted
                    )
                    MoodBadgePill(mood = mood)
                    Text(
                        text = String.format(Locale.US, "%.1f%% Risk", previewRiskPct),
                        style = tabularStyle(MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)),
                        color = palette.textPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Demo access uses sample market data. For informational purposes only.",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
                textAlign = TextAlign.Center
            )
        }
    }
}
