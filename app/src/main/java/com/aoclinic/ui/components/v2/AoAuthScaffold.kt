package com.aoclinic.ui.components.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.AoCaptionStyle
import com.aoclinic.ui.theme.v2.AoDisplayStyle
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun AoAuthScaffold(
    modifier: Modifier = Modifier,
    footer: @Composable ColumnScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalAppColors.current
    val strings = LocalStrings.current
    val overlap = 56.dp
    SystemBarIcons(barColor = colors.background, navBarColor = colors.background)

    Box(modifier = modifier.fillMaxSize().background(colors.background)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
        ) {
            // HEADER: starts at y = 0 of the screen (behind the status bar)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        colors.brandHeader,
                        RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp)
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 24.dp)
                        .padding(top = 16.dp, bottom = 40.dp + overlap)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        AoLanguageSwitch(inHeader = true)
                    }
                    Spacer(Modifier.height(26.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AoBrandMark(size = 56.dp, variant = AoBrandMarkVariant.Inverted)
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(
                                text = strings.app_name,
                                style = AoDisplayStyle,
                                color = Color.White
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Smart Dental Workspace",
                                style = AoCaptionStyle.copy(fontSize = 14.sp),
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
            // CARD + FOOTER: pulled UP by `overlap` so the card overlaps lower part of header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val pull = overlap.roundToPx()
                        layout(placeable.width, (placeable.height - pull).coerceAtLeast(0)) {
                            placeable.placeRelative(0, -pull)
                        }
                    }
                    .padding(horizontal = 20.dp)
            ) {
                AoCard(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        content = content
                    )
                }
                footer()
                Spacer(Modifier.height(24.dp))
                Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
    }
}
