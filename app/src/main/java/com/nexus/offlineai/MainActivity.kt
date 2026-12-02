package com.nexus.offlineai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class Msg(val user: Boolean, val text: String, val img: Bitmap? = null)

class MainActivity : ComponentActivity() {
    private val main = Handler(Looper.getMainLooper())
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val engine = Engine(this)
        setContent { App(engine, main) }
    }
}

fun decode(ctx: android.content.Context, uri: Uri): Bitmap? {
    val b = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, b) }
    var s = 1
    while (maxOf(b.outWidth, b.outHeight) / s > 1024) s *= 2
    val o = BitmapFactory.Options().apply { inSampleSize = s }
    return ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o) }
}

@Composable
fun App(engine: Engine, main: Handler) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val dark = isSystemInDarkTheme()
    val bg = if (dark) Color(0xFF262624) else Color(0xFFFAF9F5)
    val fg = if (dark) Color(0xFFF0EEE6) else Color(0xFF29261B)
    val card = if (dark) Color(0xFF30302E) else Color(0xFFFFFFFF)
    val bubble = if (dark) Color(0xFF141413) else Color(0xFFF0EEE6)
    val accent = Color(0xFFD97757)

    val scope = rememberCoroutineScope()
    val msgs = remember { mutableStateListOf<Msg>() }
    var input by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf(if (engine.hasModel()) "Carregando modelo..." else "") }
    val list = rememberLazyListState()

    fun loadModel() {
        status = "Carregando modelo..."
        scope.launch(Dispatchers.Default) {
            try { engine.load(); withContext(Dispatchers.Main) { ready = true; status = "" } }
            catch (e: Throwable) { withContext(Dispatchers.Main) { status = "Erro ao carregar: ${e.message}" } }
        }
    }
    LaunchedEffect(Unit) { if (engine.hasModel()) loadModel() }
    LaunchedEffect(msgs.size, msgs.lastOrNull()?.text) { if (msgs.isNotEmpty()) list.scrollToItem(msgs.lastIndex) }

    val pickModel = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            status = "Copiando modelo (pode demorar)..."
            scope.launch(Dispatchers.IO) {
                try {
                    ctx.contentResolver.openInputStream(uri)!!.use { i -> engine.modelFile.outputStream().use { o -> i.copyTo(o) } }
                    withContext(Dispatchers.Main) { loadModel() }
                } catch (e: Throwable) { withContext(Dispatchers.Main) { status = "Erro: ${e.message}" } }
            }
        }
    }
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch(Dispatchers.IO) { val b = decode(ctx, uri); withContext(Dispatchers.Main) { pending = b } }
    }

    fun send() {
        val t = input.trim(); val bmp = pending
        if ((t.isEmpty() && bmp == null) || busy || !ready) return
        msgs.add(Msg(true, t, bmp)); msgs.add(Msg(false, ""))
        input = ""; pending = null; busy = true
        scope.launch(Dispatchers.Default) {
            try {
                engine.ask(t.ifEmpty { "Descreva esta imagem." }, bmp) { part, done ->
                    main.post {
                        val last = msgs.lastIndex
                        msgs[last] = msgs[last].copy(text = msgs[last].text + part)
                        if (done) busy = false
                    }
                }
            } catch (e: Throwable) {
                main.post { msgs[msgs.lastIndex] = Msg(false, "Erro: ${e.message}"); busy = false }
            }
        }
    }

    Column(Modifier.fillMaxSize().background(bg).systemBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Davi Nunes", color = fg, fontSize = 20.sp, modifier = Modifier.weight(1f))
            Text("Modelo", color = accent, modifier = Modifier.clickable { pickModel.launch(arrayOf("*/*")) }.padding(8.dp))
            Text("Nova", color = accent, modifier = Modifier.clickable {
                if (!busy && ready) { msgs.clear(); engine.newSession() }
            }.padding(8.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (msgs.isEmpty()) {
                Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Olá, eu sou o Davi Nunes", color = fg, fontSize = 26.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (status.isNotEmpty()) status
                        else if (!ready) "Toque em “Modelo” e escolha o arquivo .task do Gemma 3n."
                        else "Tudo roda no seu aparelho, sem internet.",
                        color = fg.copy(alpha = .6f)
                    )
                }
            }
            LazyColumn(state = list, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                itemsIndexed(msgs) { _, m ->
                    if (m.user) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
                            m.img?.let {
                                Image(it.asImageBitmap(), null, Modifier.size(180.dp).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop)
                                Spacer(Modifier.height(6.dp))
                            }
                            if (m.text.isNotEmpty())
                                Text(m.text, color = fg, modifier = Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(18.dp)).background(bubble).padding(14.dp, 10.dp))
                        }
                    } else {
                        Text(if (m.text.isEmpty()) "…" else m.text, color = fg, fontSize = 16.sp, lineHeight = 24.sp)
                    }
                }
            }
        }
        Column(Modifier.padding(12.dp).clip(RoundedCornerShape(26.dp)).background(card).padding(10.dp)) {
            pending?.let {
                Box(Modifier.padding(bottom = 8.dp)) {
                    Image(it.asImageBitmap(), null, Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                    Text("✕", color = Color.White, modifier = Modifier.align(Alignment.TopEnd).clip(CircleShape).background(Color(0xAA000000)).clickable { pending = null }.padding(5.dp, 1.dp))
                }
            }
            TextField(
                value = input, onValueChange = { input = it },
                placeholder = { Text("Pergunte algo…") },
                modifier = Modifier.fillMaxWidth(), maxLines = 5,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = fg, unfocusedTextColor = fg)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(bubble).clickable { pickImage.launch("image/*") }, contentAlignment = Alignment.Center) {
                    Text("+", color = fg, fontSize = 22.sp)
                }
                Spacer(Modifier.weight(1f))
                Box(Modifier.size(38.dp).clip(CircleShape).background(if (ready && !busy) accent else accent.copy(alpha = .4f)).clickable { send() }, contentAlignment = Alignment.Center) {
                    Text("↑", color = Color.White, fontSize = 20.sp)
                }
            }
        }
    }
}
