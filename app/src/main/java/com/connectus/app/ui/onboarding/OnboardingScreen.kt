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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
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
import com.connectus.app.ui.common.AccentButton
import com.connectus.app.ui.common.IconTile
import com.connectus.app.ui.common.toast
import com.connectus.app.ui.theme.LocalChatColors
import com.connectus.app.ui.theme.accentFill
import com.connectus.app.ui.theme.card
import com.connectus.app.ui.theme.page
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

private enum class Step { Welcome, Choose, EnterCode }

private val FieldShape = RoundedCornerShape(14.dp)

@Composable
fun OnboardingScreen() {
    val prefs = Graph.prefs
    val pairing = Graph.pairing
    val status by pairing.status.collectAsStateWithLifecycle()
    var step by remember { mutableStateOf(if (prefs.myName.isBlank()) Step.Welcome else Step.Choose) }
    val ctx = LocalContext.current
    val c = LocalChatColors.current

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
            .page(c)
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
    val c = LocalChatColors.current
    Spacer(Modifier.height(36.dp))
    Box(
        Modifier
            .size(88.dp)
            .accentFill(c, RoundedCornerShape(28.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Default.Favorite, null, tint = c.onAccent, modifier = Modifier.size(44.dp))
    }
    Spacer(Modifier.height(22.dp))
    Text("Connect Us", color = c.text, fontSize = 30.sp, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(8.dp))
    Text(
        subtitle, color = c.textSecondary, fontSize = 15.sp,
        textAlign = TextAlign.Center, lineHeight = 22.sp,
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
        shape = FieldShape,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(22.dp))
    AccentButton(
        "Continue",
        onClick = { onContinue(name.trim()) },
        enabled = name.isNotBlank(),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Feature(icon: ImageVector, title: String, text: String) {
    val c = LocalChatColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, size = 44.dp, shape = RoundedCornerShape(14.dp))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Text(text, color = c.textSecondary, fontSize = 13.5.sp, lineHeight = 19.sp)
        }
    }
}

@Composable
private fun Choose(onShow: () -> Unit, onScan: () -> Unit, onEnter: () -> Unit, onEditName: () -> Unit) {
    val c = LocalChatColors.current
    var advanced by remember { mutableStateOf(false) }
    Header("Hi ${Graph.prefs.myName}! Pair with your partner's phone.\nDo this once, with both phones in front of you.")
    BigChoice(Icons.Default.QrCode2, "Show my code", "Your partner scans it with their phone", onShow)
    Spacer(Modifier.height(14.dp))
    BigChoice(Icons.Default.QrCodeScanner, "Scan their code", "Point your camera at the code on their phone", onScan)
    Spacer(Modifier.height(10.dp))
    TextButton(onClick = onEnter) {
        Icon(Icons.Default.Keyboard, null, tint = c.primary)
        Spacer(Modifier.width(8.dp))
        Text("Enter a code instead", color = c.primary)
    }
    TextButton(onClick = onEditName) { Text("Change my name", color = c.textSecondary) }
    Spacer(Modifier.height(8.dp))
    TextButton(onClick = { advanced = !advanced }) {
        Text(if (advanced) "Hide advanced" else "Advanced: doorbell server", color = c.textSecondary, fontSize = 13.sp)
    }
    if (advanced) BrokerPicker()
}

@Composable
private fun BrokerPicker() {
    val c = LocalChatColors.current
    val prefs = Graph.prefs
    var current by remember { mutableStateOf(prefs.brokerUrl) }
    var custom by remember { mutableStateOf(if (current in Prefs.ALT_BROKERS) "" else current) }
    Column(
        Modifier
            .fillMaxWidth()
            .card(c, RoundedCornerShape(20.dp))
            .padding(16.dp)
    ) {
        Text(
            "Phones find each other through a public relay that only passes tiny encrypted \"knock\" messages. It never sees your chats or calls. The person showing the code picks it.",
            color = c.textSecondary, fontSize = 12.5.sp, lineHeight = 18.sp,
        )
        Spacer(Modifier.height(8.dp))
        Prefs.ALT_BROKERS.forEach { b ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { current = b; prefs.brokerUrl = b },
            ) {
                RadioButton(selected = current == b, onClick = { current = b; prefs.brokerUrl = b })
                Text(b.removePrefix("ssl://"), color = c.text, fontSize = 14.sp)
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
            shape = FieldShape,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun BigChoice(icon: ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    val c = LocalChatColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .card(c, RoundedCornerShape(20.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, size = 48.dp, shape = RoundedCornerShape(14.dp))
        Spacer(Modifier.width(16.dp))
        Column {
            Text(title, color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            Text(subtitle, color = c.textSecondary, fontSize = 13.5.sp, lineHeight = 19.sp)
        }
    }
}

@Composable
private fun ShowCode(code: String, onCancel: () -> Unit) {
    val c = LocalChatColors.current
    val ctx = LocalContext.current
    val bitmap = remember(code) { PairingManager.qrBitmap(code).asImageBitmap() }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onCancel) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = c.text) }
        Text("Your pairing code", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    }
    Spacer(Modifier.height(16.dp))
    Text(
        "On your partner's phone, open Connect Us and tap \"Scan their code\".",
        color = c.textSecondary, textAlign = TextAlign.Center, lineHeight = 21.sp,
    )
    Spacer(Modifier.height(20.dp))
    // The code stays black on white so every camera can read it.
    Surface(color = Color.White, shape = RoundedCornerShape(24.dp), shadowElevation = if (c.depth) 12.dp else 0.dp) {
        Image(
            bitmap, "Pairing QR code",
            modifier = Modifier
                .padding(18.dp)
                .size(260.dp),
        )
    }
    Spacer(Modifier.height(20.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(color = c.primary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text("Waiting for your partner…", color = c.text)
    }
    Spacer(Modifier.height(24.dp))
    Text(
        "Not together? You can send the code instead, but only through a channel you trust. Anyone who gets it before your partner uses it could pair instead.",
        color = c.textSecondary, fontSize = 12.5.sp, textAlign = TextAlign.Center, lineHeight = 18.sp,
    )
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = {
            ctx.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("Connect Us code", code))
            ctx.toast("Code copied")
        }) {
            Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Copy")
        }
        OutlinedButton(onClick = {
            ctx.startActivity(
                Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, code), null)
            )
        }) {
            Icon(Icons.Default.Share, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Share")
        }
    }
}

@Composable
private fun EnterCode(onBack: () -> Unit, onJoin: (String) -> Unit) {
    val c = LocalChatColors.current
    var code by remember { mutableStateOf("") }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = c.text) }
        Text("Enter pairing code", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    }
    Spacer(Modifier.height(24.dp))
    Text("Paste the code from your partner's phone. It starts with CU1.", color = c.textSecondary, lineHeight = 21.sp)
    Spacer(Modifier.height(16.dp))
    OutlinedTextField(
        value = code,
        onValueChange = { code = it.trim() },
        label = { Text("Code") },
        textStyle = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp),
        shape = FieldShape,
        modifier = Modifier.fillMaxWidth(),
        minLines = 3,
    )
    Spacer(Modifier.height(18.dp))
    AccentButton("Pair", onClick = { onJoin(code) }, enabled = code.startsWith("CU1."), modifier = Modifier.fillMaxWidth())
}

@Composable
private fun Waiting(text: String, onCancel: (() -> Unit)?) {
    val c = LocalChatColors.current
    Header(text)
    CircularProgressIndicator(color = c.primary)
    if (onCancel != null) {
        Spacer(Modifier.height(24.dp))
        TextButton(onClick = onCancel) { Text("Cancel", color = c.primary) }
    }
}

@Composable
private fun Failed(message: String, onRetry: () -> Unit) {
    Header(message)
    AccentButton("Try again", onClick = onRetry)
}
