package com.ignis.app.core.designsystem.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import com.ignis.app.ui.theme.EmberBlack
import com.ignis.app.ui.theme.IgnisTheme
import com.ignis.app.ui.theme.LocalIgnisPalette

/** The smoke background of the active palette. IgnisTheme already draws it; this is for stand-alone use. */
@Composable
fun IgnisBackground(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(EmberBlack)) {
        Image(
            painter = painterResource(LocalIgnisPalette.current.bgRes),
            contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        content()
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050505)
@Composable
private fun IgnisBackgroundPreview() {
    IgnisTheme { IgnisBackground {} }
}