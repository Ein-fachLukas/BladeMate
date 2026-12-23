package com.example.stoppel.ui

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.stoppel.app
import com.example.stoppel.data.tr
import com.example.stoppel.data.DiaryPhoto
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MirrorScreen(nav: Nav) {
    val context = LocalContext.current
    val app = context.app
    var allowed by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    LaunchedEffect(Unit) { if (!allowed) ask.launch(Manifest.permission.CAMERA) }

    if (!allowed) {
        Page(tr("Spiegel"), nav::back) {
            item { Note(tr("Für den Spiegel braucht die App die Kamera. Bilder entstehen nur, wenn du selbst auslöst, und bleiben auf dem Handy.")) }
            item { MainButton(tr("Kamera erlauben")) { ask.launch(Manifest.permission.CAMERA) } }
        }
        return
    }

    val owner = LocalLifecycleOwner.current
    val controller = remember {
        LifecycleCameraController(context).apply {
            cameraSelector = CameraSelector.DEFAULT_FRONT_CAMERA
            setEnabledUseCases(androidx.camera.view.CameraController.IMAGE_CAPTURE)
        }
    }
    DisposableEffect(owner) {
        controller.bindToLifecycle(owner)
        onDispose { controller.unbind() }
    }
    var zoom by remember { mutableFloatStateOf(0f) }
    var light by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf<String?>(null) }
    KeepAwake()
    BrightScreen(light)

    Column(Modifier.fillMaxSize().background(if (light) Color(0xFFFFF6EA) else Color.Black).statusBarsPadding().navigationBarsPadding().padding(horizontal = 18.dp)) {
        val ink = if (light) Color.Black else Color.White
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTap(Icons.Back, tr("Zurück"), tint = ink, onClick = nav::back)
            Text(message ?: tr("Spiegel"), Modifier.weight(1f).padding(start = 4.dp), ink, style = Type.Strong)
            IconTap(Icons.Sun, if (light) tr("Licht aus") else tr("Licht an"), tint = ink) { light = !light }
        }
        Box(Modifier.weight(1f).fillMaxWidth().clip(GroupShape).background(Color.Black)) {
            AndroidView({ PreviewView(it).apply { this.controller = controller; scaleType = PreviewView.ScaleType.FILL_CENTER } }, Modifier.fillMaxSize())
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Slider(
                zoom, { zoom = it; controller.setLinearZoom(it * .7f) }, Modifier.weight(1f).semantics { contentDescription = "Zoom" },
                colors = SliderDefaults.colors(thumbColor = ink, activeTrackColor = ink, inactiveTrackColor = ink.copy(alpha = .2f)),
            )
            Box(
                Modifier.padding(start = 18.dp).size(64.dp).press(tr("Foto aufnehmen")) {
                    val file = File(app.store.photoDir, "${System.currentTimeMillis()}.jpg")
                    controller.takePicture(
                        ImageCapture.OutputFileOptions.Builder(file).build(), ContextCompat.getMainExecutor(context),
                        object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(result: ImageCapture.OutputFileResults) {
                                app.store.edit { it.copy(photos = it.photos + DiaryPhoto(file.name, System.currentTimeMillis())) }
                                message = tr("Gespeichert unter Fotos")
                            }

                            override fun onError(e: ImageCaptureException) {
                                Log.w("Mirror", "Foto fehlgeschlagen", e)
                                message = tr("Foto hat nicht geklappt, bitte noch mal")
                            }
                        },
                    )
                }.background(ink, CircleShape).padding(4.dp).background(if (light) Color(0xFFFFF6EA) else Color.Black, CircleShape).padding(4.dp).background(ink, CircleShape),
            )
        }
    }
}

@Composable
private fun BrightScreen(on: Boolean) {
    val activity = LocalContext.current as? android.app.Activity ?: return
    DisposableEffect(on) {
        activity.window.attributes = activity.window.attributes.apply { screenBrightness = if (on) 1f else -1f }
        onDispose { activity.window.attributes = activity.window.attributes.apply { screenBrightness = -1f } }
    }
}

@Composable
fun PhotosScreen(nav: Nav) {
    val context = LocalContext.current
    val app = context.app
    val state by app.store.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val photos = state.photos.sortedByDescending { it.at }
    var picked by remember { mutableStateOf<List<DiaryPhoto>>(emptyList()) }
    var deleting by remember { mutableStateOf<DiaryPhoto?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val now = System.currentTimeMillis()
            val file = File(app.store.photoDir, "$now.jpg")
            if (withContext(Dispatchers.IO) { Photos.copy(context, uri, file) }) app.store.edit { it.copy(photos = it.photos + DiaryPhoto(file.name, now)) }
        }
    }
    val pair = picked.filter { it in photos }.ifEmpty { if (photos.size >= 2) listOf(photos.last(), photos.first()) else emptyList() }.sortedBy { it.at }

    Page(tr("Fotos"), nav::back, action = {
        IconTap(Icons.Image, tr("Bild hinzufügen")) { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    }, footer = { MainButton(tr("Foto aufnehmen"), icon = Icons.Camera) { nav.open(Screen.Mirror) } }) {
        if (photos.isEmpty()) item { Note(tr("Fotografier dich ab und zu im gleichen Licht. Ab zwei Bildern kannst du vergleichen. Alles bleibt auf dem Handy.")) }
        if (pair.size == 2) item("compare") { CompareView(app.store.photoDir, pair[0], pair[1]) }
        items(photos.chunked(3), key = { it.first().file }) { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
                row.forEach { photo ->
                    val on = photo in pair
                    Column(Modifier.weight(1f)) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(.78f).press(tr("Foto von {0} auswählen", dayName(photo.at))) {
                                picked = if (photo in picked) picked - photo else (picked + photo).takeLast(2)
                            }.clip(RoundedCornerShape(18.dp)).background(if (on) C.accent else C.surface).padding(if (on) 3.dp else 0.dp),
                        ) {
                            rememberPhoto(File(app.store.photoDir, photo.file).path, maxSize = 400)?.let {
                                Image(it, null, Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop)
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(dayName(photo.at), Modifier.weight(1f), C.soft, style = Type.Small, maxLines = 1)
                            IconTap(Icons.Trash, tr("Foto löschen"), Modifier.size(40.dp), C.soft) { deleting = photo }
                        }
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    deleting?.let { photo ->
        Confirm(tr("Foto löschen?"), tr("Das lässt sich nicht rückgängig machen."), tr("Löschen"), { deleting = null }) {
            File(app.store.photoDir, photo.file).delete()
            app.store.edit { it.copy(photos = it.photos - photo) }
        }
    }
}

@Composable
private fun CompareView(dir: File, before: DiaryPhoto, after: DiaryPhoto) {
    var split by remember { mutableFloatStateOf(.5f) }
    val a = rememberPhoto(File(dir, before.file).path)
    val b = rememberPhoto(File(dir, after.file).path)
    Box(
        Modifier.fillMaxWidth().aspectRatio(.82f).clip(GroupShape).background(C.surface)
            .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> split = (change.position.x / size.width).coerceIn(.02f, .98f) } },
    ) {
        b?.let { Image(it, tr("Nachher, {0}", dayName(after.at)), Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        a?.let {
            Image(it, tr("Vorher, {0}", dayName(before.at)), Modifier.fillMaxSize().drawWithContent { clipRect(right = size.width * split) { this@drawWithContent.drawContent() } }, contentScale = ContentScale.Crop)
        }
        Canvas(Modifier.fillMaxSize()) {
            val x = size.width * split
            drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), 3.dp.toPx())
            drawCircle(Color.White, 15.dp.toPx(), Offset(x, size.height / 2))
            drawCircle(Color.Black, 4.dp.toPx(), Offset(x, size.height / 2))
        }
        Label(dayName(before.at), Modifier.align(Alignment.BottomStart))
        Label(dayName(after.at), Modifier.align(Alignment.BottomEnd))
    }
}

@Composable
private fun Label(text: String, modifier: Modifier) =
    Text(text, modifier.padding(14.dp).background(Color(0xB3000000), CircleShape).padding(horizontal = 12.dp, vertical = 6.dp), Color.White, style = Type.Small)
