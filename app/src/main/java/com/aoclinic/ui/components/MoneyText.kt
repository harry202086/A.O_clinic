package com.aoclinic.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import com.aoclinic.domain.MoneyFormat
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.util.Locale

@Composable
fun MoneyText(
    amount: Double,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    currency: String = LocalStrings.current.currency,
    showSign: Boolean = false,
    colorBySign: Boolean = false
) {
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isArabic = com.aoclinic.ui.theme.v2.resolveIsArabic(com.aoclinic.LocalAppLanguage.current, configuration.locales[0].language)
    val locale = if (isArabic) Locale("ar", "EG") else Locale.US
    val formattedAmount = MoneyFormat.formatPounds(Math.abs(amount), locale)
    val sign = if (showSign && amount > 0) "+" else if (amount < 0) "-" else ""
    
    val textColor = if (colorBySign) {
        if (amount >= 0) LocalAppColors.current.success else LocalAppColors.current.danger
    } else {
        style.color
    }

    Text(
        text = "$sign$formattedAmount $currency",
        style = style.merge(MonoStyle).copy(color = textColor),
        modifier = modifier
    )
}
