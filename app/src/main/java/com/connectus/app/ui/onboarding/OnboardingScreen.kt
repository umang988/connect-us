package com.connectus.app.ui.onboarding

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connectus.app.Graph
import com.connectus.app.core.Prefs
import com.connectus.app.pairing.PairingManager
import com.connectus.app.ui.common.toast
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

private enum class Step { Welcome, Choose, EnterCode }

private val Green = Color(0xFF00A884)
private val Deep = Color(0xFF075E54)

@Composable
fun OnboardingScreen() {
    val prefs = Graph.prefs
    val pairing = Graph.pairing
    val status by pairing.status.collectAsStateWithLifecycle()
    var step by remember { mutableStateOf(if (prefs.myName.isBlank()) Step.Welcome else Step.Choose) }
    val ctx = LocalContext.current

    val scanner = rememberLauncherForActivityResult(ScanContract()) { result ->
        val text = result.contents ?: return@rememberLauncherForActivityResult
        if (!pairing.join(text)) ctx.toast("That isn't a Connect Us pairing code")
    }

    val busy = status is PairingManager.Status.ShowingCode || status is PairingManager.Status.Joining
    BackHandler(enabled = busy || step == Step.EnterCode) {
        if (busy) pairing.reset() else step = Step.Choose
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Deep, Color(0xFF00826B), Green)))
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (val s = status) {
                is PairingManager.Status.ShowingCode -> ShowCode(s.code, onCancel = { pairing.reset() })
                PairingManager.Status.Joining -> Waiting("Connecting to your partner's phone…", onCancel = { pairing.reset() })
                PairingManager.Status.Done -> Waiting("Paired! Opening your chat…", onCancel = null)
                is PairingManager.Status.Failed -> Failed(s.message, onRetry = { pairing.reset() })
                PairingManager.Status.Idle -> when (step) {
                    Step.Welcome -> Welcome(onContinue = { name ->
                        prefs.myName = name
                        step = Step.Choose
                    })
                    Step.Choose -> Choose(
                        onShow = { pairing.createInvite() },
                        onScan = {
                            scanner.launch(
                                ScanOptions()
                                    .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                                    .setPrompt("Scan the code shown on your partner's phone")
                                    .setBeepEnabled(false)
                                    .setOrientationLocked(false)
                            )
                        },
                        onEnter = { step = Step.EnterCode },
                        onEditName = { step = Step.Welcome },
                    )
                    Step.EnterCode -> EnterCode(
                        onBack = { step = Step.Choose },
                        onJoin = { code -> if (!pairing.join(code)) ctx.toast("That code doesn't look right") },
                    )
                }
            }
        }
    }
}

@Composable
private fun Header(subtitle: String) {
    Spacer(Modifier.height(28.dp))
    Box(
        Modifier
            .size(88.dp)
            .background(Color.White.copy(alpha = 0.15f), RoundedCornerShape(28.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.Favorite, null, tint = Color.White, modifier = Modifier.size(46.dp))
    }
    Spacer(Modifier.height(18.dp))
    Text("Connect Us", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
    Text(
        subtitle, color = Color.White.copy(alpha = 0.9f), fontSize = 15.sp,
        textAlign = TextAlign.Center, lineHeight = 21.sp,
    )
    Spacer(Modifier.height(28.dp))
}

@Composable
private fun Welcome(onContinue: (String) -> Unit) {
    var name by remember { mutableStateOf(Graph.prefs.myName) }
    Header("A private line for just the two of you.\nMessages, voice and HD video calls go straight between your phones. Nothing is stored on any server.")
    Feature(Icons.Default.Shield, "End-to-end encrypted", "Only your two phones hold the keys.")
    Feature(Icons.Default.Favorite, "One person only", "Once paired, no one else can reach you here.")
    Spacer(Modifier.height(24.dp))
    OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(40) },
        label = { Text("Your name") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        colors = whiteFieldColors(),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(20.dp))
    Button(
        onClick = { onContinue(name.trim()) },
        enabled = name.isNotBlank(),
        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Deep),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
    ) { Text("Continue", fontWeight = FontWeight.SemiBold, fontSize = 16.sp) }
}

@Composable
private fun Feature(icon: ImageVector, title: String, text: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
            Text(text, color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
        }
    }
}

@Composable
private fun Choose(onShow: () -> Unit, onScan: () -> Unit, onEnter: () -> Unit, onEditName: () -> Unit) {
    var advanced by remember { mutableStateOf(false) }
    Header("Hi ${Graph.prefs.myName}! Pair with your partner's phone.\nDo this once, with both phones in front of you.")
    BigChoice(Icons.Default.QrCode2, "Show my code", "Your partner scans it with their phone", onShow)
    Spacer(Modifier.height(12.dp))
    BigChoice(Icons.Default.QrCodeScanner, "Scan their code", "Point your camera at the code on their phone", onScan)
    Spacer(Modifier.height(8.dp))
    TextButton(onClick = onEnter) {
        Icon(Icons.Default.Keyboard, null, tint = Color.White)
        Spacer(Modifier.width(8.dp))
        Text("Enter a code instead", color = Color.White)
    }
    TextButton(onClick = onEditName) { Text("Change my name", color = Color.White.copy(alpha = 0.8f)) }
    Spacer(Modifier.height(8.dp))
    TextButton(onClick = { advanced = !advanced }) {
        Text(if (advanced) "Hide advanced" else "Advanced: doorbell server", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
    }
    if (advanced) BrokerPicker()
}

@Composable
private fun BrokerPicker() {
    val prefs = Graph.prefs
    var current by remember { mutableStateOf(prefs.brokerUrl) }
    var custom by remember { mutableStateOf(if (current in Prefs.ALT_BROKERS) "" else current) }
    Surface(color = Color.White.copy(alpha = 0.12f), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "Phones find each other through a public relay that only passes tiny encrypted \"knock\" messages. It never sees your chats or calls. The person showing the code picks it.",
                color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, lineHeight = 17.sp,
            )
            Spacer(Modifier.height(8.dp))
            Prefs.ALT_BROKERS.forEach { b ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { current = b; prefs.brokerUrl = b },
                ) {
                    RadioButton(
                        selected = current == b, onClick = { current = b; prefs.brokerUrl = b },
                        colors = RadioButtonDefaults.colors(selectedColor = Color.White, unselectedColor = Color.White),
                    )
                    Text(b.removePrefix("ssl://"), color = Color.White, fontSize = 14.sp)
                }
            }
            OutlinedTextField(
                value = custom,
                onValueChange = {
                    custom = it.trim()
                    if (custom.startsWith("ssl://") || custom.startsWith("tcp://")) {
                        current = custom
                        prefs.brokerUrl = custom
                    }
                },
                label = { Text("Your own MQTT server (ssl://host:8883)") },
                singleLine = true,
                colors = whiteFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun BigChoice(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = Color.White,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(48.dp)
                    .background(Color(0xFFD9FDD3), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = Deep, modifier = Modifier.size(28.dp)) }
            Spacer(Modifier.width(16.dp))
            Column {
                Text(title, color = Color(0xFF111B21), fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Text(subtitle, color = Color(0xFF667781), fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun ShowCode(code: String, onCancel: () -> Unit) {
    val ctx = LocalContext.current
    val bitmap = remember(code) { PairingManager.qrBitmap(code).asImageBitmap() }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onCancel) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
        Text("Your pairing code", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    }
    Spacer(Modifier.height(16.dp))
    Text(
        "On your partner's phone, open Connect Us and tap \"Scan their code\".",
        color = Color.White.copy(alpha = 0.9f), textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(20.dp))
    Surface(color = Color.White, shape = RoundedCornerShape(24.dp)) {
        Image(bitmap, "Pairing QR code", modifier = Modifier
            .padding(18.dp)
            .size(260.dp))
    }
    Spacer(Modifier.height(20.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text("Waiting for your partner…", color = Color.White)
    }
    Spacer(Modifier.height(24.dp))
    Text(
        "Not together? You can send the code instead, but only through a channel you trust. Anyone who gets it before your partner uses it could pair instead.",
        color = Color.White.copy(alpha = 0.75f), fontSize = 12.sp, textAlign = TextAlign.Center, lineHeight = 17.sp,
    )
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = {
            ctx.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("Connect Us code", code))
            ctx.toast("Code copied")
        }) {
            Icon(Icons.Default.ContentCopy, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Copy", color = Color.White)
        }
        OutlinedButton(onClick = {
            ctx.startActivity(
                Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, code), null)
            )
        }) {
            Icon(Icons.Default.Share, null, tint = Color.White, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Share", color = Color.White)
        }
    }
}

@Composable
private fun EnterCode(onBack: () -> Unit, onJoin: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
        Text("Enter pairing code", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    }
    Spacer(Modifier.height(24.dp))
    Text("Paste the code from your partner's phone. It starts with CU1.", color = Color.White.copy(alpha = 0.9f))
    Spacer(Modifier.height(16.dp))
    OutlinedTextField(
        value = code,
        onValueChange = { code = it.trim() },
        label = { Text("Code") },
        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
        colors = whiteFieldColors(),
        modifier = Modifier.fillMaxWidth(),
        minLines = 3,
    )
    Spacer(Modifier.height(16.dp))
    Button(
        onClick = { onJoin(code) },
        enabled = code.startsWith("CU1."),
        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Deep),
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
    ) { Text("Pair", fontWeight = FontWeight.SemiBold) }
}

@Composable
private fun Waiting(text: String, onCancel: (() -> Unit)?) {
    Header(text)
    CircularProgressIndicator(color = Color.White)
    if (onCancel != null) {
        Spacer(Modifier.height(24.dp))
        TextButton(onClick = onCancel) { Text("Cancel", color = Color.White) }
    }
}

@Composable
private fun Failed(message: String, onRetry: () -> Unit) {
    Header(message)
    Button(
        onClick = onRetry,
        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Deep),
    ) { Text("Try again") }
}

@Composable
private fun whiteFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color.White,
    unfocusedTextColor = Color.White,
    focusedBorderColor = Color.White,
    unfocusedBorderColor = Color.White.copy(alpha = 0.6f),
    focusedLabelColor = Color.White,
    unfocusedLabelColor = Color.White.copy(alpha = 0.8f),
    cursorColor = Color.White,
)
