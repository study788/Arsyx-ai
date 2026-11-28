package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.security.configureAppCheck
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.AuthenticatedArsyxWorkspace
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.ArsyxAiTheme
import com.example.ui.theme.ObsidianVoid
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Configure Firebase App Check before UI composition or ViewModel creation.
        configureAppCheck(this, intent)

        setContent {
            ArsyxAiTheme {
                Surface(
                    color = ObsidianVoid,
                    modifier = Modifier.fillMaxSize()
                ) {
                    ArsyxAppRoot()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureAppCheck(this, intent)
    }
}

@Composable
private fun ArsyxAppRoot() {
    var showSplash by remember { mutableStateOf(true) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val routeKey = when {
        showSplash -> "splash"
        currentUser == null -> "auth"
        else -> "chat_${currentUser!!.uid}"
    }

    AnimatedContent(
        targetState = routeKey,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "root_navigation"
    ) { target ->
        when {
            target == "splash" -> {
                SplashScreen(onFinished = { showSplash = false })
            }
            target == "auth" || currentUser == null -> {
                AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
            }
            else -> {
                val user = currentUser!!
                key(user.uid) {
                    AuthenticatedArsyxWorkspace(
                        currentUserId = user.uid,
                        userDisplayName = user.displayName.orEmpty(),
                        userEmail = user.email.orEmpty()
                    )
                }
            }
        }
    }
}
