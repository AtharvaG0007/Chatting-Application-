package com.example.feature.auth

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.core.auth.onGoogleSignInClicked
import com.example.core.designsystem.BackgroundVariant
import com.example.core.designsystem.ErrorBanner
import com.example.core.designsystem.GlassSurface
import com.example.core.designsystem.GlassTextField
import com.example.core.designsystem.NovaBackground
import com.example.core.designsystem.PrimaryButton
import com.example.core.designsystem.RoundIconButton
import com.example.core.designsystem.SecondaryButton
import com.example.ui.theme.NovaTheme
import com.example.ui.theme.avatarBrushFor
import kotlinx.coroutines.delay

@Composable
fun SplashIntroScreen(
    onFinished: () -> Unit
) {
    var revealed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (revealed) 1f else 0.78f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 240f),
        label = "splash_scale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (revealed) 1f else 0f,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "splash_alpha"
    )

    LaunchedEffect(Unit) {
        revealed = true
        delay(1750L)
        onFinished()
    }

    NovaBackground(variant = BackgroundVariant.Base) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(32.dp)
                .alpha(alpha),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .scale(scale)
                    .size(88.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(NovaTheme.colors.glassFillElevated)
                    .border(1.dp, NovaTheme.colors.glassBorderStrong, RoundedCornerShape(28.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.ChatBubbleOutline,
                    contentDescription = "Nova Chat",
                    tint = NovaTheme.colors.textPrimary,
                    modifier = Modifier.size(40.dp)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(18.dp)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(NovaTheme.colors.accentOrange)
                )
            }
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "NOVA CHAT",
                style = MaterialTheme.typography.titleMedium.copy(
                    letterSpacing = 4.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = NovaTheme.colors.textPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Talk freely. Stay close.",
                style = MaterialTheme.typography.bodyMedium,
                color = NovaTheme.colors.textSecondary
            )
            Spacer(modifier = Modifier.height(36.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                color = NovaTheme.colors.accentPeachLink,
                strokeWidth = 2.dp
            )
        }
    }
}

@Composable
fun IntroScreen(
    onGetStarted: () -> Unit,
    onAlreadyHaveAccount: () -> Unit
) {
    val floatTransition = rememberInfiniteTransition(label = "intro_float")
    val floatY by floatTransition.animateFloat(
        initialValue = -4f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "float_offset"
    )

    NovaBackground(variant = BackgroundVariant.Base) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.Center)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            // Floating chat bubbles composition matching Page 1
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                // Bubble 1: Kira Lindegaard (top-left, slight tilt)
                GlassSurface(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 48.dp)
                        .offset(y = floatY.dp)
                        .rotate(-3f),
                    cornerRadius = 18.dp,
                    fillColor = NovaTheme.colors.receivedBubble,
                    borderColor = NovaTheme.colors.receivedBubbleBorder
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(
                            text = "Kira Lindegaard",
                            style = MaterialTheme.typography.labelMedium,
                            color = NovaTheme.colors.senderName
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Are we still on for Sunday?",
                            style = MaterialTheme.typography.bodyLarge,
                            color = NovaTheme.colors.textPrimary
                        )
                    }
                }

                // Bubble 2: Sent black pill (middle-right, slight tilt)
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(y = (-34 - floatY * 0.7f).dp)
                        .rotate(2.2f)
                        .clip(RoundedCornerShape(22.dp))
                        .background(NovaTheme.colors.sentBubble)
                        .border(1.dp, NovaTheme.colors.glassBorder, RoundedCornerShape(22.dp))
                        .padding(horizontal = 18.dp, vertical = 13.dp)
                ) {
                    Text(
                        text = "Always. I'll bring the van.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = NovaTheme.colors.textPrimary
                    )
                }

                // Bubble 3: Imran (lower-left, slight tilt)
                GlassSurface(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 18.dp)
                        .offset(y = (52 + floatY * 0.85f).dp)
                        .rotate(-1.8f),
                    cornerRadius = 18.dp,
                    fillColor = NovaTheme.colors.receivedBubble,
                    borderColor = NovaTheme.colors.receivedBubbleBorder
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(
                            text = "Imran",
                            style = MaterialTheme.typography.labelMedium,
                            color = NovaTheme.colors.senderName
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Photos are in the group",
                            style = MaterialTheme.typography.bodyLarge,
                            color = NovaTheme.colors.textPrimary
                        )
                    }
                }

                // Warm caramel gradient circle on lower-right (matching Page 1)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 26.dp, bottom = 36.dp)
                        .offset(y = (-floatY * 0.6f).dp)
                        .size(86.dp)
                        .clip(CircleShape)
                        .background(avatarBrushFor("caramel"))
                )
            }

            // Headline, subtitle & CTAs
            Text(
                text = "Talk freely.\nStay close.",
                style = MaterialTheme.typography.displaySmall,
                color = NovaTheme.colors.textPrimary
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Private chats, shared moments and groups that feel like home.",
                style = MaterialTheme.typography.bodyMedium,
                color = NovaTheme.colors.textSecondary
            )
            Spacer(modifier = Modifier.height(28.dp))
            PrimaryButton(
                text = "Get started",
                onClick = onGetStarted,
                tag = "intro_get_started_button"
            )
            Spacer(modifier = Modifier.height(12.dp))
            SecondaryButton(
                text = "I already have an account",
                onClick = onAlreadyHaveAccount,
                tag = "intro_login_button"
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
fun LoginScreen(
    onBack: () -> Unit,
    onNavigateToRegister: () -> Unit,
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    NovaBackground(variant = BackgroundVariant.Base) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.Center)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            RoundIconButton(
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = "Back",
                onClick = onBack,
                tag = "login_back_button"
            )
            Spacer(modifier = Modifier.height(28.dp))
            Text(
                text = "Welcome back",
                style = MaterialTheme.typography.headlineLarge,
                color = NovaTheme.colors.textPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Log in to pick up your conversations.",
                style = MaterialTheme.typography.bodyMedium,
                color = NovaTheme.colors.textSecondary
            )
            Spacer(modifier = Modifier.height(28.dp))

            // Glass security overview card matching the stacked dark mocha card layout of Page 2
            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 18.dp,
                fillColor = NovaTheme.colors.glassFill,
                borderColor = NovaTheme.colors.glassBorderStrong
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(NovaTheme.colors.glassFillElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.VerifiedUser,
                            contentDescription = null,
                            tint = NovaTheme.colors.accentPeachLink,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(
                            text = "Google-verified access",
                            style = MaterialTheme.typography.titleSmall,
                            color = NovaTheme.colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "Instant passwordless sign-in backed by Firebase. No phone number required.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NovaTheme.colors.textSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            GlassSurface(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 18.dp,
                fillColor = NovaTheme.colors.glassFill,
                borderColor = NovaTheme.colors.glassBorder
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(NovaTheme.colors.glassFillElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = NovaTheme.colors.accentOrange,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(
                            text = "Private synced history",
                            style = MaterialTheme.typography.titleSmall,
                            color = NovaTheme.colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "Your direct chats, groups, bookmarks, and wallpapers restore automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = NovaTheme.colors.textSecondary
                        )
                    }
                }
            }

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(16.dp))
                ErrorBanner(message = errorMessage!!)
            }

            Spacer(modifier = Modifier.weight(1f))

            PrimaryButton(
                text = "Sign in with Google",
                loading = isLoading,
                onClick = {
                    errorMessage = null
                    isLoading = true
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        scope = scope,
                        onAuthSuccess = {
                            isLoading = false
                            onAuthSuccess()
                        },
                        onAuthError = { msg ->
                            isLoading = false
                            errorMessage = msg
                        },
                        onAuthCancelled = {
                            isLoading = false
                        }
                    )
                },
                tag = "login_google_button"
            )

            Spacer(modifier = Modifier.height(22.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "New here? ",
                    style = MaterialTheme.typography.bodyMedium,
                    color = NovaTheme.colors.textSecondary
                )
                Text(
                    text = "Create account",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = NovaTheme.colors.accentPeachLink,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("login_to_register_link")
                        .clickable(onClick = onNavigateToRegister)
                        .padding(vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
fun RegisterScreen(
    onBack: () -> Unit,
    onNavigateToLogin: () -> Unit,
    onSavePendingProfile: (fullName: String, username: String) -> Unit,
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var fullName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var agreedToTerms by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    NovaBackground(variant = BackgroundVariant.Base) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .align(Alignment.Center)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            RoundIconButton(
                icon = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                contentDescription = "Back",
                onClick = onBack,
                tag = "register_back_button"
            )
            Spacer(modifier = Modifier.height(28.dp))
            Text(
                text = "Create account",
                style = MaterialTheme.typography.headlineLarge,
                color = NovaTheme.colors.textPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Join in a minute. Your chats stay yours.",
                style = MaterialTheme.typography.bodyMedium,
                color = NovaTheme.colors.textSecondary
            )
            Spacer(modifier = Modifier.height(26.dp))

            GlassTextField(
                label = "Full name",
                value = fullName,
                onValueChange = { fullName = it.take(60) },
                placeholder = "Khadija Dubois",
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                tag = "register_fullname_input"
            )
            Spacer(modifier = Modifier.height(14.dp))
            GlassTextField(
                label = "Username",
                value = username,
                onValueChange = { username = it.lowercase().replace(Regex("[^a-z0-9._]"), "").take(30) },
                placeholder = "khadija.dubois",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                tag = "register_username_input"
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "No phone number needed. People can find you by your username.",
                style = MaterialTheme.typography.labelMedium,
                color = NovaTheme.colors.textMuted,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Spacer(modifier = Modifier.height(18.dp))

            // Terms checkbox matching Page 3
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .testTag("register_terms_checkbox")
                    .clickable { agreedToTerms = !agreedToTerms }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (agreedToTerms) NovaTheme.colors.textPrimary else Color.Transparent)
                        .border(1.5.dp, NovaTheme.colors.textPrimary, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (agreedToTerms) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Agreed",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "I agree to the Terms and Privacy Policy",
                    style = MaterialTheme.typography.bodyMedium,
                    color = NovaTheme.colors.textSecondary
                )
            }

            if (errorMessage != null) {
                Spacer(modifier = Modifier.height(14.dp))
                ErrorBanner(message = errorMessage!!)
            }

            Spacer(modifier = Modifier.weight(1f, fill = true))
            Spacer(modifier = Modifier.height(28.dp))

            PrimaryButton(
                text = "Create account with Google",
                loading = isLoading,
                onClick = {
                    val cleanUsername = username.trim()
                    when {
                        !agreedToTerms -> errorMessage = "Please agree to the Terms and Privacy Policy to continue."
                        cleanUsername.isNotEmpty() && cleanUsername.length < 3 ->
                            errorMessage = "Username must be at least 3 characters."
                        else -> {
                            errorMessage = null
                            onSavePendingProfile(fullName.trim(), cleanUsername)
                            isLoading = true
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                scope = scope,
                                onAuthSuccess = {
                                    isLoading = false
                                    onAuthSuccess()
                                },
                                onAuthError = { msg ->
                                    isLoading = false
                                    errorMessage = msg
                                },
                                onAuthCancelled = {
                                    isLoading = false
                                }
                            )
                        }
                    }
                },
                tag = "register_create_button"
            )

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Already a member? ",
                    style = MaterialTheme.typography.bodyMedium,
                    color = NovaTheme.colors.textSecondary
                )
                Text(
                    text = "Log in",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = NovaTheme.colors.accentPeachLink,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("register_to_login_link")
                        .clickable(onClick = onNavigateToLogin)
                        .padding(vertical = 8.dp)
                )
            }
        }
    }
}
