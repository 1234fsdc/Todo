package com.wxtodo.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 分类标签按钮。
 * 待办页的分类筛选/快捷分类、AI 页的结果分类，外观完全一致，共用这一个。
 */
@Composable
fun CategoryChip(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .background(if (selected) colors.primary else colors.surface, RoundedCornerShape(50))
            .border(1.dp, if (selected) colors.primary else colors.outline, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            text,
            fontSize = 13.sp,
            color = if (selected) colors.onPrimary else colors.onSurfaceVariant
        )
    }
}
