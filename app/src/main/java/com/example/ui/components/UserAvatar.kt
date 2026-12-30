package com.example.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.UserEntity
import java.io.File

/** Photos de profil, stockées sur ce téléphone uniquement. */
object ProfilePhotos {
    var version by mutableIntStateOf(0)
        private set

    // createdAt évite qu'un nouveau compte hérite de la photo d'un ancien après réinitialisation.
    private fun file(context: Context, user: UserEntity) =
        File(context.filesDir, "avatars/${user.id}_${user.createdAt}.jpg")

    fun load(context: Context, user: UserEntity): Bitmap? =
        file(context, user).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath) }

    fun save(context: Context, user: UserEntity, uri: Uri): Boolean = runCatching {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1280) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: return false
        // Les photos d'appareil sont souvent enregistrées couchées.
        val orientation = runCatching {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        }.getOrNull()
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        val bitmap = if (degrees == 0f) decoded else Bitmap.createBitmap(
            decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(degrees) }, true
        )
        val target = file(context, user)
        target.parentFile?.mkdirs()
        target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        version++
        true
    }.getOrDefault(false)

    fun remove(context: Context, user: UserEntity) {
        file(context, user).delete()
        version++
    }
}

/** Pastille ronde : un appui ouvre la photo en grand. */
@Composable
fun UserAvatar(
    user: UserEntity,
    editable: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    onChangePassword: (() -> Unit)? = null
) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    val version = ProfilePhotos.version
    val photo = remember(version, user.id, user.createdAt) { ProfilePhotos.load(context, user)?.asImageBitmap() }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .clickable(onClickLabel = "Voir la photo de ${user.fullName}") { open = true },
        contentAlignment = Alignment.Center
    ) {
        if (photo != null) {
            Image(photo, contentDescription = "Photo de ${user.fullName}", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(user.fullName.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
        }
    }

    if (!open) return

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null && !ProfilePhotos.save(context, user, uri)) {
            Toast.makeText(context, "Image illisible", Toast.LENGTH_LONG).show()
        }
    }
    var zoom by remember(version) { mutableFloatStateOf(1f) }
    var offset by remember(version) { mutableStateOf(Offset.Zero) }

    Dialog(onDismissRequest = { open = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier.fillMaxSize().background(Color.Black).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("${user.fullName} · ${user.roleCode}", color = Color.White, style = MaterialTheme.typography.titleMedium)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .pointerInput(version) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            zoom = (zoom * gestureZoom).coerceIn(1f, 5f)
                            offset = if (zoom == 1f) Offset.Zero else offset + pan
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (photo != null) {
                    Image(
                        photo,
                        contentDescription = "Photo de ${user.fullName}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().graphicsLayer(
                            scaleX = zoom, scaleY = zoom, translationX = offset.x, translationY = offset.y
                        )
                    )
                } else {
                    Text("Aucune photo", color = Color.White)
                }
            }
            if (editable) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { picker.launch("image/*") }) { Text("Importer une photo") }
                    if (photo != null) {
                        OutlinedButton(onClick = { ProfilePhotos.remove(context, user) }) { Text("Retirer") }
                    }
                }
            }
            if (onChangePassword != null) {
                OutlinedButton(onClick = { open = false; onChangePassword() }) { Text("Changer mon mot de passe") }
            }
            TextButton(onClick = { open = false }) { Text("Fermer") }
        }
    }
}
