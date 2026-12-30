package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.security.GoogleAuthHelper
import com.example.ui.components.GoldPremiumBadge
import com.example.ui.components.LiveClockBadge
import com.example.ui.theme.LocalSmartStoreColors
import com.example.util.Formatters
import com.example.util.StructureCatalog
import com.example.util.StructureLogoBadge
import kotlinx.coroutines.delay
import android.util.Patterns
import androidx.compose.ui.text.input.KeyboardType
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.cancellation.CancellationException

@Composable
fun CloudGoogleAuthScreen(
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = LocalSmartStoreColors.current
    val credentialManager = remember { CredentialManager.create(context) }
    var isSignUp by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var isError by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        GoogleAuthHelper.attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = onAuthSuccess,
            onUnauthenticated = {},
            scope = scope
        )
    }

    fun show(text: String, error: Boolean = true) {
        message = text
        isError = error
    }

    fun submit() {
        if (isLoading) return
        val mail = email.trim()
        when {
            !Patterns.EMAIL_ADDRESS.matcher(mail).matches() -> show("Adresse e-mail invalide.")
            password.isEmpty() -> show("Saisissez votre mot de passe.")
            isSignUp && (password.length < 8 || password.none { it.isLetter() } || password.none { it.isDigit() }) ->
                show("Mot de passe : 8 caractères minimum, avec lettres et chiffres.")
            isSignUp && password != confirm -> show("Les mots de passe ne correspondent pas.")
            else -> {
                isLoading = true
                message = null
                scope.launch {
                    try {
                        if (isSignUp) Firebase.auth.createUserWithEmailAndPassword(mail, password).await()
                        else Firebase.auth.signInWithEmailAndPassword(mail, password).await()
                        onAuthSuccess()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        show(authErrorMessage(e, isSignUp))
                    } finally {
                        isLoading = false
                    }
                }
            }
        }
    }

    fun resetPassword() {
        val mail = email.trim()
        if (!Patterns.EMAIL_ADDRESS.matcher(mail).matches()) {
            show("Saisissez d'abord votre adresse e-mail.")
            return
        }
        scope.launch {
            try {
                Firebase.auth.sendPasswordResetEmail(mail).await()
                show("Si un compte existe, un e-mail de réinitialisation a été envoyé.", error = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                show(authErrorMessage(e, false))
            }
        }
    }

    @Composable
    fun Field(value: String, onChange: (String) -> Unit, label: String, secret: Boolean, last: Boolean) {
        OutlinedTextField(
            value = value,
            onValueChange = { onChange(it); message = null },
            label = { Text(label) },
            singleLine = true,
            enabled = !isLoading,
            leadingIcon = { Icon(if (secret) Icons.Rounded.Lock else Icons.Rounded.Email, contentDescription = null) },
            trailingIcon = if (secret) {
                {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Afficher le mot de passe"
                        )
                    }
                }
            } else null,
            visualTransformation = if (secret && !showPassword) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(
                keyboardType = if (secret) KeyboardType.Password else KeyboardType.Email,
                imeAction = if (last) ImeAction.Done else ImeAction.Next
            ),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(ext.heroGradientStart, ext.heroGradientEnd)))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 520.dp),
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 10.dp
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    "SMART STORE PRO",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    if (isSignUp) "Créer un compte" else "Se connecter",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Field(email, { email = it }, "Adresse e-mail", secret = false, last = false)
                Field(password, { password = it }, "Mot de passe", secret = true, last = !isSignUp)
                if (isSignUp) Field(confirm, { confirm = it }, "Confirmer le mot de passe", secret = true, last = true)

                message?.let {
                    Text(
                        it,
                        color = if (isError) MaterialTheme.colorScheme.error else ext.successGreen,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Button(
                    onClick = { submit() },
                    enabled = !isLoading,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(54.dp)
                ) {
                    if (isLoading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    else Text(if (isSignUp) "Créer mon compte" else "Se connecter")
                }
                if (!isSignUp) {
                    TextButton(onClick = { resetPassword() }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        Text("Mot de passe oublié ?")
                    }
                }
                OutlinedButton(
                    onClick = {
                        isLoading = true
                        message = null
                        GoogleAuthHelper.onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = { isLoading = false; onAuthSuccess() },
                            onAuthError = { isLoading = false; show(it) },
                            scope = scope,
                            onAuthCancelled = { isLoading = false }
                        )
                    },
                    enabled = !isLoading,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().height(54.dp).testTag("google_signin_button")
                ) { Text("Continuer avec Google") }
                TextButton(
                    onClick = { isSignUp = !isSignUp; message = null; confirm = "" },
                    enabled = !isLoading,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) { Text(if (isSignUp) "J'ai déjà un compte" else "Créer un nouveau compte") }
            }
        }
    }
}

private fun authErrorMessage(e: Exception, isSignUp: Boolean): String = when (e) {
    is FirebaseNetworkException -> "Pas de connexion Internet."
    is FirebaseTooManyRequestsException -> "Trop d'essais. Patientez puis réessayez."
    is FirebaseAuthUserCollisionException -> "Un compte existe déjà avec cet e-mail."
    is FirebaseAuthWeakPasswordException -> "Mot de passe trop faible."
    else -> if (isSignUp) "Création du compte impossible. Réessayez." else "E-mail ou mot de passe incorrect."
}

@Composable
fun StaffLoginScreen(
    cloudEmail: String,
    isDatabaseReady: Boolean,
    hasExistingUsers: Boolean,
    storeName: String,
    storeCity: String,
    storeLocation: String,
    logoKey: String,
    loginError: String?,
    onLogin: (String, String) -> Unit,
    onInitialSetup: (
        storeName: String,
        city: String,
        location: String,
        address: String,
        storePhone: String,
        storeEmail: String,
        structureType: String,
        logoKey: String,
        adminFullName: String,
        adminUsername: String,
        adminPassword: String,
        adminPhone: String,
        adminWhatsapp: String,
        adminEmail: String,
        createManager: Boolean,
        managerFullName: String,
        managerUsername: String,
        managerPassword: String,
        managerPhone: String,
        managerWhatsapp: String,
        managerEmail: String
    ) -> Unit,
    onSignOutGoogle: () -> Unit
) {
    val ext = LocalSmartStoreColors.current
    val liveClockMs by produceState(initialValue = System.currentTimeMillis()) {
        while (true) {
            value = System.currentTimeMillis()
            delay(1000L)
        }
    }
    var selectedPresetKey by remember(logoKey) { mutableStateOf(logoKey.ifBlank { "GENERAL" }) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        if (!isDatabaseReady) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            return@Box
        }

        Surface(
            modifier = Modifier.widthIn(max = 580.dp),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 4.dp,
            border = BorderStroke(1.dp, ext.cardBorder)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ext.midnightSecondary
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            StructureLogoBadge(
                                logoKey = if (!hasExistingUsers) selectedPresetKey else logoKey,
                                size = 48.dp
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    storeName.ifBlank { "SMART STORE PRO" },
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                                val loc = listOf(storeCity, storeLocation).filter { it.isNotBlank() }.joinToString(" · ")
                                Text(
                                    loc,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }
                        }
                        IconButton(onClick = onSignOutGoogle) {
                            Icon(
                                Icons.Rounded.Logout,
                                contentDescription = "Déconnecter le compte Google",
                                tint = Color.White
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            if (!hasExistingUsers) "Initialisation de votre structure" else "Connexion Employé / Caisse",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    LiveClockBadge(
                        epochMs = liveClockMs,
                        isOnlineSync = true,
                        showDate = false
                    )
                }

                HorizontalDivider(color = ext.cardBorder)

                if (!hasExistingUsers) {
                    var initStoreName by remember { mutableStateOf("") }
                    var initCity by remember { mutableStateOf("") }
                    var initLocation by remember { mutableStateOf("") }
                    var initAddress by remember { mutableStateOf("") }
                    var initStorePhone by remember { mutableStateOf("") }
                    var initStoreEmail by remember { mutableStateOf("") }

                    var adminFullName by remember { mutableStateOf("") }
                    var adminUsername by remember { mutableStateOf("") }
                    var adminPhone by remember { mutableStateOf("") }
                    var adminWhatsapp by remember { mutableStateOf("") }
                    var adminEmail by remember { mutableStateOf("") }
                    var adminPassword by remember { mutableStateOf("") }
                    var showPass by remember { mutableStateOf(false) }

                    var createManager by remember { mutableStateOf(false) }
                    var managerFullName by remember { mutableStateOf("") }
                    var managerUsername by remember { mutableStateOf("") }
                    var managerPhone by remember { mutableStateOf("") }
                    var managerWhatsapp by remember { mutableStateOf("") }
                    var managerEmail by remember { mutableStateOf("") }
                    var managerPassword by remember { mutableStateOf("") }
                    var showManagerPass by remember { mutableStateOf(false) }

                    val selectedPreset = StructureCatalog.presetFor(selectedPresetKey)

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                    ) {
                        Text(
                            "Configurez votre structure et créez votre compte Administrateur.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }

                    Text("1. Type & Logo adapté de la structure", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.primary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StructureCatalog.presets.forEach { preset ->
                            val isSelected = preset.key == selectedPresetKey
                            Surface(
                                onClick = { selectedPresetKey = preset.key },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else ext.cardBorder
                                )
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    StructureLogoBadge(logoKey = preset.key, size = 34.dp, useCustom = false)
                                    Column {
                                        Text(
                                            preset.label,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            preset.tagline,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Text("2. Identité & Localisation (${selectedPreset.label})", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(value = initStoreName, onValueChange = { initStoreName = it }, label = { Text("Nom de la structure / magasin *") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(value = initCity, onValueChange = { initCity = it }, label = { Text("Ville *") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f))
                        OutlinedTextField(value = initLocation, onValueChange = { initLocation = it }, label = { Text("Lieu / Quartier") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = initAddress, onValueChange = { initAddress = it }, label = { Text("Adresse complète / Repère") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(value = initStorePhone, onValueChange = { initStorePhone = it }, label = { Text("Tél. structure") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f))
                        OutlinedTextField(value = initStoreEmail, onValueChange = { initStoreEmail = it }, label = { Text("Email structure") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f))
                    }

                    HorizontalDivider(color = ext.cardBorder)
                    Text("3. Compte Administrateur principal", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(value = adminFullName, onValueChange = { adminFullName = it }, label = { Text("Nom complet *") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = adminUsername, onValueChange = { adminUsername = it }, label = { Text("Identifiant de connexion *") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = adminPhone, onValueChange = { adminPhone = it }, label = { Text("Téléphone personnel") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = adminWhatsapp, onValueChange = { adminWhatsapp = it }, label = { Text("Numéro WhatsApp") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f))
                        TextButton(onClick = { adminWhatsapp = adminPhone }) { Text("= Tél.") }
                    }
                    OutlinedTextField(value = adminEmail, onValueChange = { adminEmail = it }, label = { Text("Email personnel") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = adminPassword,
                        onValueChange = { adminPassword = it },
                        label = { Text("Mot de passe (min. 4 car.) *") },
                        trailingIcon = {
                            IconButton(onClick = { showPass = !showPass }) {
                                Icon(
                                    if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Afficher mot de passe"
                                )
                            }
                        },
                        visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    HorizontalDivider(color = ext.cardBorder)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, ext.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "4. Compte Gestionnaire (optionnel)",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = ext.violetPrimary
                                    )
                                    Text(
                                        "Ajouter dès maintenant un compte Gestionnaire (produits, stocks, achats, rapports & reset).",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(checked = createManager, onCheckedChange = { createManager = it })
                            }
                            if (createManager) {
                                OutlinedTextField(value = managerFullName, onValueChange = { managerFullName = it }, label = { Text("Nom complet gestionnaire *") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = managerUsername, onValueChange = { managerUsername = it }, label = { Text("Identifiant gestionnaire *") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = managerPhone, onValueChange = { managerPhone = it }, label = { Text("Téléphone gestionnaire") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(value = managerWhatsapp, onValueChange = { managerWhatsapp = it }, label = { Text("WhatsApp gestionnaire") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.weight(1f))
                                    TextButton(onClick = { managerWhatsapp = managerPhone }) { Text("= Tél.") }
                                }
                                OutlinedTextField(value = managerEmail, onValueChange = { managerEmail = it }, label = { Text("Email gestionnaire") }, singleLine = true, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(
                                    value = managerPassword,
                                    onValueChange = { managerPassword = it },
                                    label = { Text("Mot de passe gestionnaire (min. 4 car.) *") },
                                    trailingIcon = {
                                        IconButton(onClick = { showManagerPass = !showManagerPass }) {
                                            Icon(
                                                if (showManagerPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = "Afficher mot de passe gestionnaire"
                                            )
                                        }
                                    },
                                    visualTransformation = if (showManagerPass) VisualTransformation.None else PasswordVisualTransformation(),
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    if (!loginError.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = loginError,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Button(
                        onClick = {
                            onInitialSetup(
                                initStoreName,
                                initCity,
                                initLocation,
                                initAddress,
                                initStorePhone,
                                initStoreEmail,
                                selectedPreset.label,
                                selectedPreset.key,
                                adminFullName,
                                adminUsername,
                                adminPassword,
                                adminPhone,
                                adminWhatsapp,
                                adminEmail,
                                createManager,
                                managerFullName,
                                managerUsername,
                                managerPassword,
                                managerPhone,
                                managerWhatsapp,
                                managerEmail
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("initial_setup_button")
                    ) {
                        Icon(Icons.Rounded.VerifiedUser, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Créer ma structure & Démarrer", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                    }
                } else {
                    var username by remember { mutableStateOf("") }
                    var password by remember { mutableStateOf("") }
                    var showPass by remember { mutableStateOf(false) }

                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Identifiant utilisateur") },
                        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("staff_username_input")
                    )

                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Mot de passe") },
                        leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { showPass = !showPass }) {
                                Icon(
                                    if (showPass) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Afficher mot de passe"
                                )
                            }
                        },
                        visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { onLogin(username, password) }),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("staff_password_input")
                    )

                    if (!loginError.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text(
                                text = loginError,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    Button(
                        onClick = { onLogin(username, password) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("staff_login_button")
                    ) {
                        Icon(Icons.Rounded.Login, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Ouvrir la session", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                    }
                }
            }
        }
    }
}

