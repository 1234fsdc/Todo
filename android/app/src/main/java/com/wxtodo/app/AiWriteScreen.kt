package com.wxtodo.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiWriteScreen(vm: AppViewModel, onSaved: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    var confirmClearHistory by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        // ---- 标题栏 ----
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("✎ ", color = colors.primary, fontSize = 20.sp)
                    Text("AI 代写", style = TitleTextStyle, color = colors.onBackground)
                }
                Spacer(Modifier.height(4.dp))
                Text("描述需求，自动生成待办", fontSize = 13.sp, color = colors.onSurfaceVariant)
            }
            Box(
                Modifier.size(40.dp).border(1.dp, colors.outline, CircleShape)
                    .background(colors.surface, CircleShape)
                    .clickable { vm.openHistory() },
                contentAlignment = Alignment.Center
            ) {
                Text("↺", color = colors.primary, fontSize = 18.sp)
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 12.dp), thickness = 2.dp, color = colors.outline)

        // ---- 输入 ----
        Text("描述你的需求", fontSize = 13.sp, color = colors.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = vm.prompt,
            onValueChange = vm::onPromptChange,
            modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp),
            placeholder = {
                Text(
                    "例如：帮我生成本周工作计划，包含会议、代码评审和文档整理...",
                    fontSize = 13.sp
                )
            },
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.outline,
                focusedContainerColor = colors.surface,
                unfocusedContainerColor = colors.surface,
            ),
            shape = RoundedCornerShape(10.dp),
        )

        Spacer(Modifier.height(14.dp))

        // ---- 生成按钮 ----
        val canGenerate = vm.prompt.isNotBlank() && !vm.isGenerating
        Box(
            Modifier.fillMaxWidth()
                .background(
                    if (canGenerate) colors.primary else colors.outline,
                    RoundedCornerShape(10.dp)
                )
                .clickable(enabled = canGenerate) { vm.generate() }
                .padding(vertical = 15.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (vm.isGenerating) {
                    CircularProgressIndicator(
                        Modifier.size(15.dp),
                        strokeWidth = 2.dp,
                        color = colors.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("生成中...", color = colors.onSurfaceVariant, fontSize = 15.sp)
                } else {
                    Text("✎ ", color = if (canGenerate) colors.onPrimary else colors.onSurfaceVariant)
                    Text(
                        "立即生成",
                        color = if (canGenerate) colors.onPrimary else colors.onSurfaceVariant,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // ---- 生成结果 ----
        if (vm.showResult) {
            Spacer(Modifier.height(20.dp))
            Column(
                Modifier.fillMaxWidth()
                    .background(colors.surface, RoundedCornerShape(12.dp))
                    .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
                    .padding(16.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("生成结果", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                    Row {
                        Text(
                            "复制",
                            fontSize = 13.sp,
                            color = colors.primary,
                            modifier = Modifier.clickable {
                                clipboard.setText(AnnotatedString(vm.generatedTitle))
                                vm.notify("已复制到剪贴板")
                            }
                        )
                        Spacer(Modifier.width(14.dp))
                        Text(
                            "重新生成",
                            fontSize = 13.sp,
                            color = colors.primary,
                            modifier = Modifier.clickable { vm.generate() }
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                Text("标题", fontSize = 12.sp, color = colors.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = vm.generatedTitle,
                    onValueChange = vm::onGeneratedTitleChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.outline,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                    ),
                    shape = RoundedCornerShape(8.dp),
                )

                Spacer(Modifier.height(12.dp))
                Text("分类", fontSize = 12.sp, color = colors.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    vm.categories.filter { it != Todo.ALL }.forEach { cat ->
                        CategoryTag(
                            text = cat,
                            selected = vm.generatedCategory == cat,
                            onClick = { vm.selectGeneratedCategory(cat) }
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Box(
                    Modifier.fillMaxWidth()
                        .background(colors.primary, RoundedCornerShape(10.dp))
                        .clickable { if (vm.saveResult()) onSaved() }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("保存待办", color = colors.onPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // ---- 轻重缓急分析 ----
        if (vm.analysisLoading || vm.analysisText.isNotEmpty()) {
            Spacer(Modifier.height(22.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("✦ ", color = colors.primary, fontSize = 14.sp)
                    Text("待办分析", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                }
                if (vm.analysisText.isNotEmpty() && !vm.analysisLoading) {
                    Text(
                        "重新分析",
                        fontSize = 13.sp,
                        color = colors.primary,
                        modifier = Modifier.clickable { vm.reanalyze() }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Column(
                Modifier.fillMaxWidth()
                    .background(colors.surface, RoundedCornerShape(12.dp))
                    .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
                    .padding(16.dp)
            ) {
                if (vm.analysisLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp, color = colors.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("分析中...", fontSize = 13.sp, color = colors.onSurfaceVariant)
                    }
                } else {
                    Text(vm.analysisText, fontSize = 14.sp, color = colors.onSurface, lineHeight = 21.sp)
                }
            }
        }

        Spacer(Modifier.height(28.dp))
    }

    // ---- 历史记录 ----
    if (vm.showHistory) {
        val sheetState = rememberModalBottomSheetState()
        ModalBottomSheet(
            onDismissRequest = { vm.closeHistory() },
            sheetState = sheetState,
            containerColor = colors.surface,
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("历史记录", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = colors.onSurface)
                    Text(
                        "✕",
                        fontSize = 16.sp,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.clickable { vm.closeHistory() }
                    )
                }
                Spacer(Modifier.height(12.dp))

                if (vm.history.isEmpty()) {
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("暂无历史记录", fontSize = 14.sp, color = colors.onSurfaceVariant)
                    }
                } else {
                    vm.history.take(10).forEach { item ->
                        Row(
                            Modifier.fillMaxWidth()
                                .clickable { vm.useHistory(item) }
                                .padding(vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("☰", fontSize = 14.sp, color = colors.onSurfaceVariant)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    item.title,
                                    fontSize = 14.sp,
                                    color = colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(item.time, fontSize = 11.sp, color = colors.onSurfaceVariant)
                            }
                        }
                        HorizontalDivider(color = colors.outline.copy(alpha = 0.5f))
                    }

                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = { confirmClearHistory = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("清空历史", color = colors.error, fontSize = 14.sp)
                    }
                }
            }
        }
    }

    if (confirmClearHistory) {
        ConfirmDialog(
            title = "确认清空",
            text = "确定要清空历史记录吗？",
            onConfirm = { vm.clearHistory() },
            onDismiss = { confirmClearHistory = false },
        )
    }
}

@Composable
private fun CategoryTag(text: String, selected: Boolean, onClick: () -> Unit) {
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
