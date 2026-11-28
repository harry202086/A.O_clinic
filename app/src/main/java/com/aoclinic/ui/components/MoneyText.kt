package com.aoclinic.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import com.aoclinic.ui.theme.*
import java.text.NumberFormat
import java.util.Locale

@Composable
fun MoneyText(
    amount: Double,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    currency: String = "ج",
    showSign: Boolean = false,
    colorBySign: Boolean = false
) {
    val isArabic = LocalStrings.current == ArabicStrings
    
    val locale = if (isArabic) Locale("ar", "EG") else Locale.US
    val formatter = NumberFormat.getNumberInstance(locale).apply {
        maximumFractionDigits = 0
    }
    
    val formattedAmount = formatter.format(Math.abs(amount))
    val sign = if (showSign && amount > 0) "+" else if (amount < 0) "-" else ""
    
    val textColor = if (colorBySign) {
        if (amount >= 0) Green else Red
    } else {
        style.color
    }

    Text(
        text = "$sign$formattedAmount $currency",
        style = style.merge(MonoStyle).copy(color = textColor),
        modifier = modifier
    )
}
