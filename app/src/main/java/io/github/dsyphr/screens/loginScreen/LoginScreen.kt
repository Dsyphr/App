package io.github.dsyphr.screens.loginScreen

import com.google.firebase.auth.FirebaseAuth

import android.R.attr.padding
import android.widget.Toast
import io.github.dsyphr.R
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode.Companion.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.google.firebase.Firebase

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(navController: NavController) {

    var email by remember() {
        mutableStateOf("")
    }
    var password by remember() {
        mutableStateOf("")
    }
    val context = LocalContext.current

    Scaffold(
        modifier = Modifier,
        topBar = {
            TopAppBar(
                title = {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Box(modifier = Modifier.width(8.dp)) {  }
                        Image(
                            painter = painterResource(id = R.drawable.logo2),
                            contentDescription = "Logo of Dsyphr",
                            modifier = Modifier.size(40.dp)
                        )
                        Box(modifier = Modifier.width(12.dp)) {  }
                        Text(
                            "Dsyphr", style = TextStyle(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xFFF45DFF), Color(0xFF7907FF),
                                    )
                                )
                            ), fontSize = 30.sp, fontWeight = FontWeight.ExtraBold
                        )


                    }
                },
            )

        },


        ) {

        Column(
            modifier = Modifier
                .padding(it)
                .background(color = MaterialTheme.colorScheme.background)
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,

            ) {
            Text("Log in to your account", style = TextStyle(color = MaterialTheme.colorScheme.primary, fontSize = 20.sp))
            Spacer(modifier = Modifier.size(16.dp))

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Email") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(
                modifier = Modifier
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password") },
                modifier = Modifier.fillMaxWidth(),
                visualTransformation = PasswordVisualTransformation(),
            )
            Spacer(
                modifier = Modifier.padding(16.dp)
            )
            Button(
                onClick = {
                    FirebaseAuth.getInstance().signInWithEmailAndPassword(email.trim(), password).addOnCompleteListener { task ->
                        if(task.isSuccessful && FirebaseAuth.getInstance().currentUser?.isEmailVerified == true){
                            navController.navigate("home")
                        }else{
                            if(FirebaseAuth.getInstance().currentUser == null){
                                Toast.makeText(context,  "Email or password is incorrect", Toast.LENGTH_SHORT).show()
                            }else{
                                if(FirebaseAuth.getInstance().currentUser?.isEmailVerified == false){
                                    FirebaseAuth.getInstance().currentUser?.sendEmailVerification()
                                        ?.addOnCompleteListener { task ->
                                            if(task.isSuccessful){
                                                Toast.makeText(context,  "A verification link has been sent to your email", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    Toast.makeText(context,  "Please verify your email.", Toast.LENGTH_SHORT).show()

                                }
                            }
                        }
                    }

                },
                enabled = password.isNotEmpty() && email.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Sign in", color = MaterialTheme.colorScheme.onPrimary)
            }
            TextButton(
                modifier = Modifier.fillMaxWidth(),
                onClick = { navController.navigate("signup") }) {
                Text("Don't have an account? Sign up")
            }

        }
    }
}