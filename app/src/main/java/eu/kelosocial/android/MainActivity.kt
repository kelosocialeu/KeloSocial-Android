package eu.kelosocial.android

import android.os.Bundle
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

private val KeloBlue = Color(0xFF2563FF)
private val KeloPurple = Color(0xFF8B5CFF)
private val KeloInk = Color(0xFF17151F)
private val KeloMuted = Color(0xFF777486)
private val KeloBackground = Color(0xFFF7F7FC)
private val KeloGradient = Brush.linearGradient(listOf(KeloBlue, KeloPurple))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { KeloSocialApp() }
    }
}

private enum class AuthPage { WELCOME, LOGIN }

private enum class KeloTab(val label: String) {
    HOME("Accueil"), DISCOVER("Découvrir"), REELS("Réel"), MESSAGES("Messages"), PROFILE("Profil")
}

@Composable
private fun KeloSocialApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val session by SecureSessionStore.sessionFlow(context).collectAsStateWithLifecycle(initialValue = SecureSessionStore.read(context))
    var selectedTab by remember { mutableStateOf(KeloTab.HOME) }
    var authPage by remember { mutableStateOf(AuthPage.WELCOME) }
    var posts by remember { mutableStateOf<List<KeloPost>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var composerOpen by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    val activeSession = session

    fun refreshFeed() {
        scope.launch {
            loading = true
            error = null
            runCatching { AtProtoClient.getKeloFeed() }
                .onSuccess { posts = it }
                .onFailure { error = it.message ?: "Impossible de charger le fil." }
            loading = false
        }
    }

    LaunchedEffect(session?.did, selectedTab) {
        if (session != null && (selectedTab == KeloTab.HOME || selectedTab == KeloTab.DISCOVER)) refreshFeed()
    }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = KeloBlue,
            secondary = KeloPurple,
            background = KeloBackground,
            surface = Color.White,
            onBackground = KeloInk,
            onSurface = KeloInk
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = KeloBackground) {
            if (activeSession == null) {
                AnimatedContent(targetState = authPage, label = "auth-navigation") { page ->
                    when (page) {
                        AuthPage.WELCOME -> WelcomeScreen(
                            onLogin = { error = null; authPage = AuthPage.LOGIN },
                            onSignup = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://kelosocial.eu/signup"))
                                context.startActivity(intent)
                            }
                        )
                        AuthPage.LOGIN -> LoginScreen(
                            onBack = { error = null; authPage = AuthPage.WELCOME },
                            onLogin = { identifier, password ->
                                scope.launch {
                                    loading = true
                                    error = null
                                    runCatching { AtProtoClient.login(identifier, password) }
                                        .onSuccess { SecureSessionStore.save(context, it) }
                                        .onFailure { error = it.message ?: "Connexion impossible." }
                                    loading = false
                                }
                            },
                            loading = loading,
                            error = error
                        )
                    }
                }
            } else {
                Scaffold(
                    containerColor = KeloBackground,
                    topBar = {
                        KeloTopBar(
                            title = when (selectedTab) {
                                KeloTab.HOME -> "Accueil"
                                KeloTab.DISCOVER -> "Découvrir"
                                KeloTab.REELS -> "Réel"
                                KeloTab.MESSAGES -> "Messages"
                                KeloTab.PROFILE -> "Profil"
                            },
                            onCompose = { composerOpen = true },
                            onLogout = {
                                scope.launch { SecureSessionStore.clear(context) }
                            }
                        )
                    },
                    bottomBar = {
                        NavigationBar(containerColor = Color.White, tonalElevation = 8.dp) {
                            KeloTab.entries.forEach { tab ->
                                val icon = when (tab) {
                                    KeloTab.HOME -> Icons.Default.Home
                                    KeloTab.DISCOVER -> Icons.Default.Explore
                                    KeloTab.REELS -> Icons.Default.PlayCircle
                                    KeloTab.MESSAGES -> Icons.AutoMirrored.Filled.Chat
                                    KeloTab.PROFILE -> Icons.Default.Person
                                }
                                NavigationBarItem(
                                    selected = selectedTab == tab,
                                    onClick = { selectedTab = tab },
                                    icon = { Icon(icon, contentDescription = tab.label) },
                                    label = { Text(tab.label, fontSize = 10.sp, maxLines = 1) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = KeloBlue,
                                        selectedTextColor = KeloBlue,
                                        indicatorColor = Color(0xFFECEBFF),
                                        unselectedIconColor = KeloMuted,
                                        unselectedTextColor = KeloMuted
                                    )
                                )
                            }
                        }
                    },
                    floatingActionButton = {
                        if (selectedTab == KeloTab.HOME || selectedTab == KeloTab.DISCOVER) {
                            FloatingActionButton(
                                onClick = { composerOpen = true },
                                containerColor = KeloBlue,
                                contentColor = Color.White
                            ) { Icon(Icons.Default.Add, contentDescription = "Créer une publication") }
                        }
                    }
                ) { padding ->
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        modifier = Modifier.padding(padding),
                        label = "kelo-native-pages"
                    ) { tab ->
                        when (tab) {
                            KeloTab.HOME, KeloTab.DISCOVER -> FeedScreen(
                                posts = posts,
                                loading = loading,
                                error = error,
                                onRefresh = ::refreshFeed,
                                onCompose = { composerOpen = true },
                                discover = tab == KeloTab.DISCOVER
                            )
                            KeloTab.REELS -> NativePlaceholder("Réel", "Retrouve les vidéos Kelo Social et les sélections TikTok.", Icons.Default.PlayCircle)
                            KeloTab.MESSAGES -> NativePlaceholder("Messages", "La messagerie native sera connectée aux conversations AT Protocol.", Icons.AutoMirrored.Filled.Chat)
                            KeloTab.PROFILE -> ProfileScreen(activeSession, onLogout = { scope.launch { SecureSessionStore.clear(context) } })
                        }
                    }
                }

                if (composerOpen) {
                    AlertDialog(
                        onDismissRequest = { composerOpen = false },
                        title = { Text("Nouvelle publication", fontWeight = FontWeight.Bold) },
                        text = {
                            OutlinedTextField(
                                value = draft,
                                onValueChange = { if (it.length <= 300) draft = it },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                                placeholder = { Text("Quoi de neuf ?") },
                                supportingText = { Text("${draft.length}/300") }
                            )
                        },
                        confirmButton = {
                            TextButton(
                                enabled = draft.isNotBlank(),
                                onClick = {
                                    val text = draft.trim()
                                    composerOpen = false
                                    draft = ""
                                    scope.launch {
                                        loading = true
                                        runCatching { AtProtoClient.createPost(activeSession, text) }
                                            .onSuccess { refreshFeed() }
                                            .onFailure { error = it.message ?: "Publication impossible." }
                                        loading = false
                                    }
                                }
                            ) { Text("Publier") }
                        },
                        dismissButton = { TextButton(onClick = { composerOpen = false }) { Text("Annuler") } }
                    )
                }
            }
        }
    }
}

@Composable
private fun KeloTopBar(title: String, onCompose: () -> Unit, onLogout: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().background(Color.White).statusBarsPadding().padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(13.dp)).background(KeloGradient), contentAlignment = Alignment.Center) {
            Text("K", color = Color.White, fontWeight = FontWeight.Black, fontSize = 23.sp)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("Kelo Social", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = KeloInk)
            Text(title, fontSize = 11.sp, color = KeloMuted)
        }
        IconButton(onClick = onCompose) { Icon(Icons.Default.Edit, contentDescription = "Créer", tint = KeloBlue) }
        IconButton(onClick = onLogout) { Icon(Icons.Default.Logout, contentDescription = "Déconnexion", tint = KeloMuted) }
    }
}

@Composable
private fun WelcomeScreen(onLogin: () -> Unit, onSignup: () -> Unit) {
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFFF0F1FF), Color.White, Color(0xFFF8F1FF)))
        ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier.size(104.dp).clip(RoundedCornerShape(30.dp)).background(KeloGradient),
                contentAlignment = Alignment.Center
            ) {
                Text("K", color = Color.White, fontWeight = FontWeight.Black, fontSize = 64.sp)
            }
            Spacer(Modifier.height(22.dp))
            Text("Kelo Social", fontSize = 34.sp, fontWeight = FontWeight.Black, color = KeloInk)
            Spacer(Modifier.height(8.dp))
            Text(
                "Votre réseau, vos choix.",
                color = KeloMuted,
                fontSize = 16.sp
            )
            Spacer(Modifier.height(14.dp))
            Text(
                "Retrouvez votre communauté sur un réseau social ouvert, fédéré et pensé pour vous.",
                color = KeloMuted,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(Modifier.height(38.dp))
            Button(
                onClick = onLogin,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(17.dp)
            ) {
                Text("Se connecter", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = onSignup,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(17.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = KeloBlue)
            ) {
                Text("Créer un compte", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
            Spacer(Modifier.height(24.dp))
            Text("Propulsé par l’AT Protocol", color = KeloMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun LoginScreen(
    onBack: () -> Unit,
    onLogin: (String, String) -> Unit,
    loading: Boolean,
    error: String?
) {
    var identifier by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFFF1F2FF), Color.White, Color(0xFFF9F3FF)))
        )
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().align(Alignment.Center).padding(horizontal = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier.size(66.dp).clip(RoundedCornerShape(21.dp)).background(KeloGradient),
                contentAlignment = Alignment.Center
            ) {
                Text("K", color = Color.White, fontWeight = FontWeight.Black, fontSize = 40.sp)
            }
            Spacer(Modifier.height(14.dp))
            Text("Bienvenue sur Kelo Social", fontSize = 25.sp, fontWeight = FontWeight.Black, color = KeloInk)
            Text("Connectez-vous à votre compte", color = KeloMuted, fontSize = 13.sp)
            Spacer(Modifier.height(28.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(5.dp)
            ) {
                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Connexion", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = KeloInk)
                    OutlinedTextField(
                        value = identifier,
                        onValueChange = { identifier = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Adresse e-mail ou identifiant") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Mot de passe") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation()
                    )
                    if (error != null) {
                        Text(error, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                    Button(
                        onClick = { onLogin(identifier.trim(), password) },
                        enabled = identifier.isNotBlank() && password.isNotBlank() && !loading,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        if (loading) CircularProgressIndicator(
                            Modifier.size(19.dp), color = Color.White, strokeWidth = 2.dp
                        ) else Text("Se connecter", fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = onBack) { Text("Retour") }
        }
    }
}

@Composable
private fun FeedScreen(
    posts: List<KeloPost>,
    loading: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    onCompose: () -> Unit,
    discover: Boolean
) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (discover) "À découvrir" else "Ton fil", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, color = KeloInk)
                Text(if (discover) "Les tendances de la communauté" else "Les dernières publications", color = KeloMuted, fontSize = 12.sp)
            }
            IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, contentDescription = "Actualiser") }
        }
        if (loading && posts.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = KeloBlue) }
        } else if (error != null && posts.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Default.CloudOff, contentDescription = null, tint = KeloMuted, modifier = Modifier.size(42.dp))
                Spacer(Modifier.height(12.dp))
                Text(error, color = KeloMuted)
                TextButton(onClick = onRefresh) { Text("Réessayer") }
            }
        } else if (posts.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("Aucune publication à afficher pour le moment.", color = KeloMuted) }
        } else {
            LazyColumn(contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 90.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(posts, key = { it.uri }) { post -> PostCard(post) }
            }
        }
    }
}

@Composable
private fun PostCard(post: KeloPost) {
    Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(1.dp)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(CircleShape).background(KeloGradient), contentAlignment = Alignment.Center) {
                    Text(post.displayName.firstOrNull()?.uppercase() ?: "K", color = Color.White, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(post.displayName, fontWeight = FontWeight.Bold, color = KeloInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("@${post.handle}", color = KeloMuted, fontSize = 12.sp, maxLines = 1)
                }
                Icon(Icons.Default.MoreHoriz, contentDescription = "Plus", tint = KeloMuted)
            }
            Spacer(Modifier.height(13.dp))
            Text(post.text, color = KeloInk, fontSize = 15.sp, lineHeight = 22.sp)
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = Color(0xFFF0EFF5))
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                PostMetric(Icons.Default.FavoriteBorder, post.likes.toString())
                PostMetric(Icons.AutoMirrored.Filled.Chat, post.replies.toString())
                PostMetric(Icons.AutoMirrored.Filled.Send, "Partager")
                PostMetric(Icons.Default.BookmarkBorder, "Enregistrer")
            }
        }
    }
}

@Composable
private fun PostMetric(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(vertical = 5.dp)) {
        Icon(icon, contentDescription = null, tint = KeloMuted, modifier = Modifier.size(17.dp))
        Text(label, color = KeloMuted, fontSize = 11.sp)
    }
}

@Composable
private fun ProfileScreen(session: KeloSession, onLogout: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(24.dp))
        Box(Modifier.size(86.dp).clip(CircleShape).background(KeloGradient), contentAlignment = Alignment.Center) {
            Text(session.handle.take(1).uppercase(), color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(16.dp))
        Text("@${session.handle}", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = KeloInk)
        Text(session.did, color = KeloMuted, fontSize = 10.sp)
        Spacer(Modifier.height(24.dp))
        OutlinedButton(onClick = onLogout) { Icon(Icons.Default.Logout, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Se déconnecter") }
    }
}

@Composable
private fun NativePlaceholder(title: String, description: String, icon: androidx.compose.ui.graphics.vector.ImageVector) {
    Column(Modifier.fillMaxSize().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Box(Modifier.size(88.dp).clip(RoundedCornerShape(28.dp)).background(KeloGradient), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(42.dp))
        }
        Spacer(Modifier.height(18.dp))
        Text(title, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, color = KeloInk)
        Spacer(Modifier.height(8.dp))
        Text(description, color = KeloMuted, fontSize = 14.sp)
        Spacer(Modifier.height(12.dp))
        Text("Interface native en cours de développement", color = KeloPurple, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}
