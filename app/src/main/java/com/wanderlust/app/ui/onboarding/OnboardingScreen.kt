package com.wanderlust.app.ui.onboarding

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wanderlust.app.LocalApp
import com.wanderlust.app.expenses.ExchangeRates
import com.wanderlust.app.ui.theme.Coral
import com.wanderlust.app.ui.theme.Display
import com.wanderlust.app.ui.theme.Gold
import com.wanderlust.app.ui.theme.ImmersiveDark
import com.wanderlust.app.ui.theme.Night
import com.wanderlust.app.ui.theme.Teal
import com.wanderlust.app.ui.theme.Violet

/** First-launch setup: welcome → name → home currency → (optional) Claude API key. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen() = ImmersiveDark {
    val app = LocalApp.current
    val context = LocalContext.current
    val current = app.settings.state.value
    var step by remember { mutableIntStateOf(0) }
    var name by remember { mutableStateOf(current.travelerName) }
    var home by remember { mutableStateOf(current.homeCity) }
    var currency by remember { mutableStateOf(current.homeCurrency) }
    var key by remember { mutableStateOf(current.anthropicApiKey) }

    fun finish() = app.settings.update {
        it.copy(travelerName = name.trim(), homeCity = home.trim(), homeCurrency = currency, anthropicApiKey = key.trim(), onboarded = true)
    }

    Box(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Violet.copy(alpha = 0.55f), Night, Night)))
            .statusBarsPadding().navigationBarsPadding().imePadding(),
    ) {
        Column(Modifier.fillMaxSize().padding(28.dp).widthIn(max = 560.dp).align(Alignment.TopCenter)) {
            // progress dots
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(4) { i -> Box(Modifier.height(4.dp).width(if (i == step) 28.dp else 12.dp).clip(CircleShape).background(if (i <= step) Gold else Color.White.copy(alpha = 0.25f))) }
            }
            Spacer(Modifier.height(32.dp))
            AnimatedContent(step, transitionSpec = {
                (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 } + fadeOut())
            }, modifier = Modifier.weight(1f), label = "step") { s ->
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    when (s) {
                        0 -> {
                            Text("🌍", fontSize = 64.sp)
                            Text("Wanderlust", style = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 52.sp,
                                brush = Brush.linearGradient(listOf(Color.White, Gold, Coral))))
                            Text("All your trips in one place — tickets, plans, places, money and memories.", fontSize = 18.sp, color = Color.White.copy(alpha = 0.85f))
                            Spacer(Modifier.height(8.dp))
                            listOf("✈️" to "Flights & hotels from your tickets", "🗺️" to "A day-by-day itinerary with weather", "💸" to "Expenses in any currency",
                                "✨" to "An AI travel assistant", "📖" to "A journal that writes your trip story").forEach { (e, t) ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) { Text(e, fontSize = 18.sp) }
                                    Spacer(Modifier.width(12.dp)); Text(t, fontSize = 15.sp)
                                }
                            }
                        }
                        1 -> {
                            Text("What should we call you?", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 32.sp)
                            OutlinedTextField(name, { name = it }, label = { Text("Your name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(home, { home = it }, label = { Text("Home city (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Text("Used for greetings and to help the AI assistant plan around where you start.", fontSize = 13.sp, color = Color.White.copy(alpha = 0.7f))
                        }
                        2 -> {
                            Text("Your home currency", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 32.sp)
                            Text("Trip expenses in any currency are converted to this one.", fontSize = 14.sp, color = Color.White.copy(alpha = 0.75f))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                (listOf(currency) + ExchangeRates.COMMON).distinct().forEach { c ->
                                    FilterChip(selected = c == currency, onClick = { currency = c }, label = { Text(c) })
                                }
                            }
                            Text(ExchangeRates.name(currency), color = Teal)
                        }
                        else -> {
                            Text("Turn on AI (optional)", fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 32.sp)
                            Text("Wanderlust uses Claude to read tickets, receipts and itineraries, answer travel questions and write your trip story. " +
                                "Paste your Anthropic API key — it’s encrypted on this phone. You can do this later in Settings.",
                                fontSize = 14.sp, color = Color.White.copy(alpha = 0.8f))
                            OutlinedTextField(key, { key = it }, label = { Text("Anthropic API key") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                            TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://console.anthropic.com/settings/keys"))) }) { Text("Get an API key") }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (step > 0) TextButton(onClick = { step-- }) { Text("Back") }
                Spacer(Modifier.weight(1f))
                if (step == 3) TextButton(onClick = { key = ""; finish() }) { Text("Skip for now") }
                Button(onClick = { if (step < 3) step++ else finish() }) { Text(when (step) { 0 -> "Get started"; 3 -> "Finish"; else -> "Next" }) }
            }
        }
    }
}
