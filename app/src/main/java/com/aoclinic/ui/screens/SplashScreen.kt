package com.aoclinic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.ui.components.v2.AoBrandMark
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.AoCaptionStyle
import com.aoclinic.ui.theme.v2.AoDisplayStyle
import com.aoclinic.ui.theme.v2.LocalAppColors
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onNext: () -> Unit) {
    val colors = LocalAppColors.current
    val strings = LocalStrings.current

    LaunchedEffect(Unit) {
        delay(2000)
        onNext()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            AoBrandMark(size = 88.dp)
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = strings.app_name,
                style = AoDisplayStyle,
                color = colors.text
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Smart Dental Workspace",
                style = AoCaptionStyle.copy(fontSize = 14.sp),
                color = colors.textMuted
            )
        }
    }
}
