package com.wxtodo.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun TodosScreen(vm: AppViewModel) {
    val colors = MaterialTheme.colorScheme
    var input by remember { mutableStateOf("") }
    var inputCategory by remember { mutableStateOf(Todo.ALL) }
    var pendingDelete by remember { mutableStateOf<Todo?>(null) }
    var confirmDeleteCompleted by remember { mutableStateOf(false) }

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
                Text("待办事项", style = TitleTextStyle, color = colors.onBackground)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${vm.stats.pending} 待完成",
                    fontSize = 13.sp,
                    color = colors.onSurfaceVariant
                )
            }
            Box(
                Modifier.size(40.dp).border(1.dp, colors.outline, CircleShape)
                    .background(colors.surface, CircleShape)
                    .clickable { vm.toggleDarkMode() }
                    .semantics { contentDescription = if (vm.darkMode) "切换到浅色模式" else "切换到深色模式" },
                contentAlignment = Alignment.Center
            ) {
                Text(if (vm.darkMode) "☀" else "☾", color = colors.primary, fontSize = 15.sp)
            }
        }

        HorizontalDivider(Modifier.padding(vertical = 12.dp), thickness = 2.dp, color = colors.outline)

        // ---- 统计栏 ----
        Row(
            Modifier.fillMaxWidth()
                .background(colors.surface, RoundedCornerShape(12.dp))
                .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
                .padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            StatItem("${vm.stats.pending}", "待办", colors.primary)
            StatItem("${vm.stats.completed}", "已完成", colors.tertiary)
            StatItem("${vm.stats.total}", "总计", colors.onSurfaceVariant)
        }

        Spacer(Modifier.height(20.dp))

        // ---- 快速添加 ----
        Column(
            Modifier.fillMaxWidth()
                .padding(top = 8.dp)
                .background(colors.surface, RoundedCornerShape(12.dp))
                .border(1.dp, colors.outline, RoundedCornerShape(12.dp))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("快速添加待办...", fontSize = 14.sp) },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        vm.addTodo(input, inputCategory)
                        input = ""
                    }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.primary,
                        unfocusedBorderColor = colors.outline,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                    ),
                    shape = RoundedCornerShape(8.dp),
                )
                Spacer(Modifier.width(8.dp))
                val enabled = input.isNotBlank()
                Box(
                    Modifier
                        .background(
                            if (enabled) colors.primary else colors.outline,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable(enabled) {
                            vm.addTodo(input, inputCategory)
                            input = ""
                        }
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Text(
                        "添加",
                        color = if (enabled) colors.onPrimary else colors.onSurfaceVariant,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                vm.categories.filter { it != Todo.ALL }.forEach { cat ->
                    Chip(
                        text = cat,
                        selected = inputCategory == cat,
                        onClick = { inputCategory = cat }
                    )
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        // ---- 分类筛选 ----
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                vm.categories.forEach { cat ->
                    Chip(
                        text = cat,
                        selected = vm.currentCategory == cat,
                        onClick = { vm.selectCategory(cat) }
                    )
                }
            }
            if (vm.stats.completed > 0) {
                Spacer(Modifier.width(8.dp))
                Row(
                    Modifier
                        .clickable { confirmDeleteCompleted = true }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("✕", color = colors.error, fontSize = 13.sp)
                    Spacer(Modifier.width(4.dp))
                    Text("删除", color = colors.error, fontSize = 13.sp)
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // ---- 列表 ----
        val visible = vm.visibleTodos()
        if (visible.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 56.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("❋", fontSize = 40.sp, color = colors.outline)
                Spacer(Modifier.height(12.dp))
                Text("暂无待办", fontSize = 15.sp, color = colors.onSurfaceVariant)
            }
        } else {
            visible.forEach { todo ->
                TodoRow(
                    todo = todo,
                    onToggle = { vm.toggleComplete(todo.id) },
                    onPin = { vm.togglePin(todo.id) },
                    onDelete = { pendingDelete = todo }
                )
                Spacer(Modifier.height(8.dp))
            }
        }

        Spacer(Modifier.height(24.dp))

        pendingDelete?.let { todo ->
            ConfirmDialog(
                title = "确认删除",
                text = "确定要删除这个待办事项吗？",
                onConfirm = { vm.deleteTodo(todo.id) },
                onDismiss = { pendingDelete = null },
            )
        }

        if (confirmDeleteCompleted) {
            ConfirmDialog(
                title = "清除已完成",
                text = "确定要删除 ${vm.stats.completed} 个已完成的待办吗？",
                onConfirm = { vm.deleteCompleted() },
                onDismiss = { confirmDeleteCompleted = false },
            )
        }
    }
}

@Composable
private fun StatItem(number: String, label: String, tint: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(number, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = tint)
        Spacer(Modifier.height(4.dp))
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .background(
                if (selected) colors.primary else colors.surface,
                RoundedCornerShape(50)
            )
            .border(
                1.dp,
                if (selected) colors.primary else colors.outline,
                RoundedCornerShape(50)
            )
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

@Composable
private fun TodoRow(
    todo: Todo,
    onToggle: () -> Unit,
    onPin: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .background(colors.surface, RoundedCornerShape(10.dp))
            .border(
                1.dp,
                if (todo.isPinned) colors.primary.copy(alpha = 0.5f) else colors.outline,
                RoundedCornerShape(10.dp)
            )
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 勾选圈
        Box(
            Modifier.size(22.dp)
                .background(
                    if (todo.completed) colors.tertiary else Color.Transparent,
                    CircleShape
                )
                .border(
                    1.5.dp,
                    if (todo.completed) colors.tertiary else colors.outline,
                    CircleShape
                )
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center
        ) {
            if (todo.completed) Text("✓", color = colors.surface, fontSize = 13.sp)
        }

        Spacer(Modifier.width(12.dp))

        Column(Modifier.weight(1f).clickable(onClick = onToggle)) {
            Text(
                todo.title,
                fontSize = 15.sp,
                color = if (todo.completed) colors.onSurfaceVariant else colors.onSurface,
                textDecoration = if (todo.completed) TextDecoration.LineThrough else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (todo.category.isNotEmpty() && todo.category != Todo.ALL) {
                Spacer(Modifier.height(3.dp))
                Text(todo.category, fontSize = 11.sp, color = colors.primary)
            }
        }

        Box(
            Modifier.size(48.dp)
                .clickable(onClick = onPin)
                .semantics { contentDescription = if (todo.isPinned) "取消置顶" else "置顶" },
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (todo.isPinned) "★" else "☆",
                fontSize = 16.sp,
                color = if (todo.isPinned) colors.primary else colors.onSurfaceVariant
            )
        }
        Box(
            Modifier.size(48.dp)
                .clickable(onClick = onDelete)
                .semantics { contentDescription = "删除" },
            contentAlignment = Alignment.Center
        ) {
            Text("✕", fontSize = 14.sp, color = colors.error)
        }
    }
}
