package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.UserProfile
import com.example.data.model.YerRegion
import com.example.data.prefs.TawfeerPreferences
import com.example.ui.theme.LocalTawfeerColors

@Composable
fun ConfirmProfileScreen(
    onProfileComplete: (userProfile: UserProfile) -> Unit,
    existingProfile: UserProfile? = null,
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    var phoneNumber by remember { mutableStateOf(existingProfile?.phoneNumber ?: "") }
    var displayName by remember { mutableStateOf(existingProfile?.displayName ?: "مستخدم توفير") }
    var email by remember { mutableStateOf(existingProfile?.email ?: "") }

    // Auto-fill country code based on profile if available
    val countryCode = existingProfile?.countryCode ?: "YE"

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Text(
                text = "إكمال الملف الشخصي",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            // Name field
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("اسم المستخدم") },
                modifier = Modifier.fillMaxWidth()
            )

            // Email field
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("البريد الإلكتروني") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth()
            )

            // Phone field
            OutlinedTextField(
                value = phoneNumber,
                onValueChange = { phoneNumber = it },
                label = { Text("رقم الهاتف") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth()
            )

            // Buttons row
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { onBack() },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("إلغاء", style = MaterialTheme.typography.labelMedium)
                }

                Button(
                    onClick = {
                        val profile = UserProfile(
                            displayName = displayName.take(80).ifBlank { "مستخدم توفير" },
                            email = email.take(120).ifBlank { null },
                            phoneNumber = phoneNumber.take(30).ifBlank { null },
                            countryCode = countryCode.take(5).ifBlank { "YE" },
                            defaultCurrency = existingProfile?.defaultCurrency ?: "YER",
                            yerRegion = existingProfile?.yerRegion ?: YerRegion.SANAA.name,
                            biometricEnabled = existingProfile?.biometricEnabled ?: false,
                            onboardingCompleted = existingProfile?.onboardingCompleted ?: false
                        )
                        onProfileComplete(profile)
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                    enabled = displayName.isNotBlank() && email.isNotBlank() && phoneNumber.isNotBlank()
                ) {
                    Text("إنهاء", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}