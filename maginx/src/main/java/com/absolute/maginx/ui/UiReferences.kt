package com.absolute.maginx.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.absolute.maginx.R

private data class UiReference(val title: String, val description: String, val image: Int)

/** Bundled copies of the available conversation references; these are illustrations, not live screens. */
private val uiReferences = listOf(
    UiReference("Chosen Codex chat", "The selected visual direction", R.drawable.mx_ref_codex_chosen),
    UiReference("Codex terminal", "Original terminal inspiration", R.drawable.mx_ref_codex_terminal),
    UiReference("Codex commands", "Original command-screen inspiration", R.drawable.mx_ref_codex_commands),
    UiReference("Emerald workspace", "Earlier MAGIN X layout reference", R.drawable.mx_ref_emerald_workspace),
    UiReference("Emerald concept", "Earlier generated mockup", R.drawable.mx_ref_emerald_mockup),
    UiReference("Smart-camera inspiration", "The earlier visual style reference", R.drawable.mx_ref_smart_camera)
)

@Composable
internal fun UiReferencesScreen(onBack: () -> Unit) {
    var selected by remember { mutableStateOf<UiReference?>(null) }
    Column(Modifier.fillMaxSize().background(Mx.Bg).navigationBarsPadding()) {
        PageBar("UI references", onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item { Text("Saved visual references. These images are not interactive app screens.", color = Mx.Sub, fontSize = 13.sp) }
            items(uiReferences, key = { it.title }) { ref ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Mx.Surface)
                    .clickable { selected = ref }.padding(12.dp)) {
                    Text(ref.title, color = Mx.Text, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Text(ref.description, color = Mx.Sub, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
                    Image(painterResource(ref.image), contentDescription = ref.title,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp), contentScale = ContentScale.Fit)
                }
            }
        }
    }
    selected?.let { ref ->
        Dialog(onDismissRequest = { selected = null }) {
            Box(Modifier.fillMaxSize().background(Color.Black).clickable { selected = null }, contentAlignment = Alignment.Center) {
                Image(painterResource(ref.image), contentDescription = ref.title,
                    modifier = Modifier.fillMaxSize().padding(12.dp), contentScale = ContentScale.Fit)
            }
        }
    }
}
