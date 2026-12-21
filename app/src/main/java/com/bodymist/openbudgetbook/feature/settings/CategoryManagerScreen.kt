package com.bodymist.openbudgetbook.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bodymist.openbudgetbook.data.db.CategoryEntity
import com.bodymist.openbudgetbook.data.db.CategoryType
import com.bodymist.openbudgetbook.ui.common.CategoryIconMapper
import com.bodymist.openbudgetbook.ui.common.LocalAppContainer
import kotlinx.coroutines.launch

private val palette = mapOf(
    "산호색" to 0xFFE5534B, "황토색" to 0xFFB7791F, "파란색" to 0xFF2563EB,
    "초록색" to 0xFF16A34A, "보라색" to 0xFF9333EA, "분홍색" to 0xFFDB2777,
    "청록색" to 0xFF0D9488, "남색" to 0xFF4F46E5, "빨간색" to 0xFFDC2626,
    "하늘색" to 0xFF0284C7, "주황색" to 0xFFEA580C, "회색" to 0xFF64748B,
)

@Composable
fun CategoryManagerScreen(onBack: () -> Unit) {
    val repo = LocalAppContainer.current.budgetRepository
    val categories by remember(repo) { repo.observeCategories() }.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    var type by rememberSaveable { mutableStateOf(CategoryType.EXPENSE) }
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var archiving by remember { mutableStateOf<CategoryEntity?>(null) }
    var deleting by remember { mutableStateOf<CategoryEntity?>(null) }
    val visible = categories.filter { it.type == type }.sortedBy { it.isArchived }
    SettingsPage("카테고리 관리", onBack, actions = {
        IconButton(onClick = {
            editing = CategoryEntity(
                name = "", type = type, iconKey = if (type == CategoryType.EXPENSE) "food" else "salary",
                colorHex = palette.values.first(), sortOrder = (visible.maxOfOrNull { it.sortOrder } ?: -1) + 1,
            )
        }) { Icon(Icons.Rounded.Add, "카테고리 추가") }
    }) {
        item {
            PrimaryTabRow(selectedTabIndex = if (type == CategoryType.EXPENSE) 0 else 1) {
                Tab(type == CategoryType.EXPENSE, { type = CategoryType.EXPENSE }, text = { Text("지출") })
                Tab(type == CategoryType.INCOME, { type = CategoryType.INCOME }, text = { Text("수입") })
            }
        }
        if (visible.isEmpty()) item { Text("오른쪽 위의 + 버튼으로 카테고리를 추가해 주세요.") }
        items(visible, key = { it.id }) { category ->
            Row(
                Modifier.fillMaxWidth().clickable { editing = category }.padding(start = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                CategoryBadge(category)
                Column(Modifier.weight(1f)) {
                    Text(category.name)
                    if (category.isArchived) Text("보관됨", style = MaterialTheme.typography.labelSmall)
                }
                IconButton(onClick = {
                    if (category.isArchived) scope.launch { repo.setCategoryArchived(category.id, false) }
                    else archiving = category
                }) {
                    if (category.isArchived) Icon(Icons.Rounded.Unarchive, "보관 해제")
                    else Icon(Icons.Rounded.Archive, "보관")
                }
                IconButton(onClick = { deleting = category }) { Icon(Icons.Rounded.DeleteOutline, "삭제") }
            }
        }
    }
    editing?.let { category ->
        CategoryEditor(category, { editing = null }) { updated ->
            editing = null
            scope.launch { repo.saveCategory(updated) }
        }
    }
    archiving?.let { category ->
        ConfirmDialog("‘${category.name}’ 보관", "기존 거래를 유지하고 새 거래의 선택 목록에서 숨깁니다.",
            "보관", { archiving = null }) {
            archiving = null
            scope.launch { repo.setCategoryArchived(category.id, true) }
        }
    }
    deleting?.let { category ->
        ConfirmDialog("‘${category.name}’ 삭제", "기존 거래는 미분류로 변경되며 이 카테고리의 예산이 삭제됩니다.",
            "삭제", { deleting = null }) {
            deleting = null
            scope.launch { repo.deleteCategory(category) }
        }
    }
}

@Composable
internal fun CategoryBadge(category: CategoryEntity) {
    val color = Color(category.colorHex)
    Box(Modifier.size(36.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
        Icon(CategoryIconMapper.iconFor(category.iconKey), null, modifier = Modifier.size(20.dp),
            tint = if (color.luminance() > .45f) Color.Black else Color.White)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CategoryEditor(category: CategoryEntity, dismiss: () -> Unit, save: (CategoryEntity) -> Unit) {
    var name by remember { mutableStateOf(category.name) }
    var icon by remember { mutableStateOf(category.iconKey) }
    var color by remember { mutableLongStateOf(category.colorHex) }
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (category.id == 0L) "카테고리 추가" else "카테고리 수정", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(name, { name = it }, label = { Text("이름") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), leadingIcon = { CategoryBadge(category.copy(iconKey = icon, colorHex = color)) })
            Text("아이콘", style = MaterialTheme.typography.labelLarge)
            FlowRow {
                CategoryIconMapper.availableKeys.forEach { key ->
                    IconToggleButton(checked = key == icon, onCheckedChange = { icon = key }) {
                        Icon(CategoryIconMapper.iconFor(key), key)
                    }
                }
            }
            Text("색상", style = MaterialTheme.typography.labelLarge)
            FlowRow {
                palette.forEach { (name, value) ->
                    IconToggleButton(
                        checked = color == value, onCheckedChange = { color = value },
                        modifier = Modifier.semantics { contentDescription = name },
                    ) {
                        Box(Modifier.size(32.dp).background(Color(value), CircleShape), contentAlignment = Alignment.Center) {
                            if (color == value) Icon(Icons.Rounded.Check, null, tint = Color.White)
                        }
                    }
                }
            }
            Button(
                modifier = Modifier.fillMaxWidth(), enabled = name.isNotBlank(),
                onClick = { save(category.copy(name = name.trim(), iconKey = icon, colorHex = color)) },
            ) { Text("저장") }
        }
    }
}
