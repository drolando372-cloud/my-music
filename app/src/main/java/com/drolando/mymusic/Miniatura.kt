package com.drolando.mymusic

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun Miniatura(biblioteca: Biblioteca, uri: String) {
    val imagen by produceState<android.graphics.Bitmap?>(null, uri, Caratulas.version) {
        value = withContext(Dispatchers.IO) { biblioteca.miniatura(uri) }
    }
    Box(
        Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)).background(Acento.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center
    ) {
        val actual = imagen
        if (actual != null) {
            Image(actual.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Text("♪", color = Principal, fontSize = 22.sp)
        }
    }
}
