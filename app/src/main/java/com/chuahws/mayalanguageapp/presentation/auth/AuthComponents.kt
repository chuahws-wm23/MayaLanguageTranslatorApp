package com.chuahws.mayalanguageapp.presentation.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.chuahws.mayalanguageapp.R
import com.chuahws.mayalanguageapp.presentation.components.ScreenIntro

@Composable
fun AuthHeader(title: String, subtitle: String) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(shape = MaterialTheme.shapes.small, color = colors.primaryContainer) {
                Image(painterResource(R.drawable.maya_translate_logo), null, Modifier.padding(6.dp).size(40.dp))
            }
            Text("Maya Translate", style = MaterialTheme.typography.titleLarge, color = colors.primary)
        }
        ScreenIntro(title, subtitle)
    }
}

@Composable
internal fun AuthForm(content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        color = colors.surface, border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}
