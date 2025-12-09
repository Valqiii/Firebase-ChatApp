package com.valqi.chatapp

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.valqi.chatapp.ui.theme.ChatAppTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ChatAppTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    ChatApp()
                }
            }
        }
    }
}

@Composable
fun ChatApp() {
    val auth = FirebaseAuth.getInstance()
    var user by remember { mutableStateOf(auth.currentUser) }

    DisposableEffect(auth) {
        val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            user = firebaseAuth.currentUser
        }
        auth.addAuthStateListener(authStateListener)
        onDispose {
            auth.removeAuthStateListener(authStateListener)
        }
    }

    if (user == null) {
        LoginScreen(auth)
    } else {
        ChatScreen(auth, user!!)
    }
}

@Composable
fun LoginScreen(auth: FirebaseAuth) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(8.dp))
        TextField(value = password, onValueChange = { password = it }, label = { Text("Password") }, modifier = Modifier.fillMaxWidth())
        Spacer(modifier = Modifier.height(16.dp))

        errorMessage?.let {
            Text(text = it, color = MaterialTheme.colorScheme.error)
            Spacer(modifier = Modifier.height(8.dp))
        }

        Button(onClick = {
            if (email.isBlank() || password.isBlank()) {
                errorMessage = "Email and password cannot be empty."
                return@Button
            }
            errorMessage = null
            auth.signInWithEmailAndPassword(email, password)
                .addOnCompleteListener { task ->
                    if (!task.isSuccessful) {
                        Log.w("LoginScreen", "signInWithEmail:failure", task.exception)
                        errorMessage = task.exception?.message ?: "Authentication failed."
                    }
                }
        }) {
            Text("Login")
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(onClick = {
            if (email.isBlank() || password.isBlank()) {
                errorMessage = "Email and password cannot be empty."
                return@Button
            }
            errorMessage = null
            auth.createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener { task ->
                    if (!task.isSuccessful) {
                        Log.w("LoginScreen", "createUserWithEmail:failure", task.exception)
                        errorMessage = task.exception?.message ?: "Registration failed."
                    }
                }
        }) {
            Text("Register")
        }
    }
}

@Composable
fun ChatScreen(auth: FirebaseAuth, user: FirebaseUser) {
    val db = FirebaseFirestore.getInstance()
    val messages = remember { mutableStateListOf<Message>() }
    var newMessage by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    DisposableEffect(Unit) {
        val listener = db.collection("messages")
            .orderBy("timestamp", Query.Direction.ASCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w("ChatScreen", "Listen failed.", error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val newMessages = snapshot.toObjects(Message::class.java)
                    messages.clear()
                    messages.addAll(newMessages)
                    coroutineScope.launch {
                        listState.animateScrollToItem(if (messages.size > 0) messages.size - 1 else 0)
                    }
                }
            }
        onDispose { listener.remove() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Welcome ${user.email}", modifier = Modifier.weight(1f))
            Button(onClick = { auth.signOut() }) {
                Text("Logout")
            }
        }

        LazyColumn(state = listState, modifier = Modifier.weight(1f).padding(8.dp)) {
            items(messages) { message ->
                Column(modifier = Modifier.padding(vertical = 4.dp)){
                    Text("${message.sender}", style = MaterialTheme.typography.labelSmall)
                    Text("  ${message.text}")
                }
            }
        }

        Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextField(
                value = newMessage,
                onValueChange = { newMessage = it },
                modifier = Modifier.weight(1f),
                label = { Text("Message") }
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = {
                if (newMessage.isNotBlank()) {
                    val message = Message(
                        text = newMessage,
                        sender = user.email ?: "Anonymous",
                        timestamp = System.currentTimeMillis()
                    )
                    newMessage = "" // Clear text field immediately for better UX
                    db.collection("messages").add(message)
                        .addOnFailureListener { e ->
                            Log.e("ChatScreen", "Error sending message", e)
                             newMessage = message.text // Restore text on failure
                        }
                }
            }) {
                Text("Send")
            }
        }
    }
}