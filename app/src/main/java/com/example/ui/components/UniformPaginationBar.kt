package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FirstPage
import androidx.compose.material.icons.filled.LastPage
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.MonoScoreSmall

enum class PageSizeOption(val label: String, val size: Int?) {
    ALL("Semua", null),
    SIZE_5("5", 5),
    SIZE_10("10", 10),
    SIZE_15("15", 15),
    SIZE_20("20", 20),
    SIZE_50("50", 50);

    companion object {
        fun fromOrdinalOrDefault(ordinal: Int): PageSizeOption =
            entries.getOrElse(ordinal) { SIZE_10 }
    }
}

sealed interface PageToken {
    data class Page(val number: Int) : PageToken
    data object Ellipsis : PageToken
}

@Stable
class PaginationState(
    initialPage: Int = 1,
    initialPageSize: PageSizeOption = PageSizeOption.SIZE_10
) {
    var currentPage by mutableIntStateOf(initialPage)
        private set
    var pageSizeOption by mutableStateOf(initialPageSize)
        private set

    fun totalPages(totalItems: Int): Int {
        val pageSize = pageSizeOption.size ?: return 1
        if (totalItems <= 0) return 1
        return ((totalItems + pageSize - 1) / pageSize).coerceAtLeast(1)
    }

    fun safePage(totalItems: Int): Int = currentPage.coerceIn(1, totalPages(totalItems))

    fun startIndex(totalItems: Int): Int {
        if (totalItems <= 0) return 0
        val pageSize = pageSizeOption.size ?: return 0
        return (safePage(totalItems) - 1) * pageSize
    }

    fun endIndexExclusive(totalItems: Int): Int {
        if (totalItems <= 0) return 0
        val pageSize = pageSizeOption.size ?: return totalItems
        return (startIndex(totalItems) + pageSize).coerceAtMost(totalItems)
    }

    fun <T> slice(items: List<T>): List<T> {
        if (items.isEmpty()) return emptyList()
        val start = startIndex(items.size).coerceIn(0, items.size)
        val end = endIndexExclusive(items.size).coerceIn(start, items.size)
        return items.subList(start, end)
    }

    fun goToPage(page: Int, totalItems: Int) {
        currentPage = page.coerceIn(1, totalPages(totalItems))
    }

    fun setPageSize(option: PageSizeOption) {
        pageSizeOption = option
        currentPage = 1
    }

    fun clampToTotal(totalItems: Int) {
        val clamped = safePage(totalItems)
        if (currentPage != clamped) {
            currentPage = clamped
        }
    }

    companion object {
        val Saver: Saver<PaginationState, Any> = listSaver(
            save = { listOf(it.currentPage, it.pageSizeOption.ordinal) },
            restore = { saved ->
                PaginationState(
                    initialPage = (saved[0] as? Int) ?: 1,
                    initialPageSize = PageSizeOption.fromOrdinalOrDefault((saved[1] as? Int) ?: PageSizeOption.SIZE_10.ordinal)
                )
            }
        )
    }
}

@Composable
fun rememberPaginationState(
    totalItems: Int,
    resetKey: Any? = null,
    defaultPageSize: PageSizeOption = PageSizeOption.SIZE_10
): PaginationState {
    val state = rememberSaveable(saver = PaginationState.Saver) {
        PaginationState(initialPage = 1, initialPageSize = defaultPageSize)
    }
    LaunchedEffect(resetKey) {
        if (resetKey != null) {
            state.goToPage(1, totalItems)
        }
    }
    LaunchedEffect(totalItems, state.pageSizeOption) {
        state.clampToTotal(totalItems)
    }
    return state
}

internal fun buildPageTokens(currentPage: Int, totalPages: Int): List<PageToken> {
    if (totalPages <= 1) return listOf(PageToken.Page(1))
    if (totalPages <= 5) {
        return (1..totalPages).map { PageToken.Page(it) }
    }

    val tokens = mutableListOf<PageToken>()
    when {
        currentPage <= 2 -> {
            tokens.add(PageToken.Page(1))
            tokens.add(PageToken.Page(2))
            tokens.add(PageToken.Page(3))
            tokens.add(PageToken.Ellipsis)
            tokens.add(PageToken.Page(totalPages))
        }
        currentPage == 3 -> {
            tokens.add(PageToken.Page(1))
            tokens.add(PageToken.Page(2))
            tokens.add(PageToken.Page(3))
            tokens.add(PageToken.Page(4))
            if (totalPages > 5) tokens.add(PageToken.Ellipsis)
            tokens.add(PageToken.Page(totalPages))
        }
        currentPage >= totalPages - 1 -> {
            tokens.add(PageToken.Page(1))
            tokens.add(PageToken.Ellipsis)
            tokens.add(PageToken.Page(totalPages - 2))
            tokens.add(PageToken.Page(totalPages - 1))
            tokens.add(PageToken.Page(totalPages))
        }
        currentPage == totalPages - 2 -> {
            tokens.add(PageToken.Page(1))
            if (totalPages > 5) tokens.add(PageToken.Ellipsis)
            tokens.add(PageToken.Page(totalPages - 3))
            tokens.add(PageToken.Page(totalPages - 2))
            tokens.add(PageToken.Page(totalPages - 1))
            tokens.add(PageToken.Page(totalPages))
        }
        else -> {
            tokens.add(PageToken.Page(1))
            tokens.add(PageToken.Ellipsis)
            tokens.add(PageToken.Page(currentPage - 1))
            tokens.add(PageToken.Page(currentPage))
            tokens.add(PageToken.Page(currentPage + 1))
            tokens.add(PageToken.Ellipsis)
            tokens.add(PageToken.Page(totalPages))
        }
    }
    return tokens
}

@Composable
fun UniformPaginationBar(
    state: PaginationState,
    totalItems: Int,
    itemLabel: String,
    testTagPrefix: String,
    onPageChanged: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (totalItems <= 0) return

    val totalPages = state.totalPages(totalItems)
    val safePage = state.safePage(totalItems)
    val startIdx = state.startIndex(totalItems)
    val endIdxExclusive = state.endIndexExclusive(totalItems)
    val shownCount = (endIdxExclusive - startIdx).coerceAtLeast(0)
    val startNo = if (shownCount == 0) 0 else startIdx + 1
    val endNo = if (shownCount == 0) 0 else endIdxExclusive

    val pageTokens = remember(safePage, totalPages) {
        buildPageTokens(safePage, totalPages)
    }

    var dropdownExpanded by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTagPrefix}_pagination_bar")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Summary line: "Menampilkan <jumlah> <label> no <awal> - <akhir> dari <total> <label>"
            Text(
                text = "Menampilkan $shownCount $itemLabel no $startNo - $endNo dari $totalItems $itemLabel",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag("${testTagPrefix}_pagination_summary")
            )

            // Single neat row: page size dropdown + first/prev/numbers/next/last controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                // Page size dropdown (Semua, 5, 10, 15, 20, 50 — default 10)
                Box {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(
                                role = Role.DropdownList,
                                onClick = { dropdownExpanded = true }
                            )
                            .testTag("${testTagPrefix}_page_size_dropdown")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = state.pageSizeOption.label,
                                style = MonoScoreSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = Icons.Filled.ArrowDropDown,
                                contentDescription = "Pilih jumlah per halaman",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    DropdownMenu(
                        expanded = dropdownExpanded,
                        onDismissRequest = { dropdownExpanded = false }
                    ) {
                        PageSizeOption.entries.forEach { option ->
                            val selected = state.pageSizeOption == option
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = if (option == PageSizeOption.ALL) "Semua" else "${option.label} / halaman",
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurface
                                    )
                                },
                                trailingIcon = if (selected) {
                                    {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                } else null,
                                onClick = {
                                    dropdownExpanded = false
                                    state.setPageSize(option)
                                    onPageChanged?.invoke()
                                },
                                modifier = Modifier.testTag("${testTagPrefix}_page_size_${option.name.lowercase()}")
                            )
                        }
                    }
                }

                // Visual separator between dropdown and pager buttons
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .width(1.dp)
                        .height(22.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )

                // First page
                PagerIconButton(
                    icon = Icons.Filled.FirstPage,
                    contentDescription = "Halaman awal",
                    enabled = safePage > 1,
                    testTag = "${testTagPrefix}_page_first",
                    onClick = {
                        state.goToPage(1, totalItems)
                        onPageChanged?.invoke()
                    }
                )

                // Previous page
                PagerIconButton(
                    icon = Icons.AutoMirrored.Filled.NavigateBefore,
                    contentDescription = "Halaman sebelumnya",
                    enabled = safePage > 1,
                    testTag = "${testTagPrefix}_page_prev",
                    onClick = {
                        state.goToPage(safePage - 1, totalItems)
                        onPageChanged?.invoke()
                    }
                )

                // Page numbers: 1, 2, 3, ..., 15
                pageTokens.forEach { token ->
                    when (token) {
                        is PageToken.Page -> {
                            val isCurrent = token.number == safePage
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = if (isCurrent) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = if (isCurrent) {
                                    null
                                } else {
                                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .defaultMinSize(minWidth = 34.dp, minHeight = 34.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable(
                                        role = Role.Button,
                                        enabled = !isCurrent,
                                        onClick = {
                                            state.goToPage(token.number, totalItems)
                                            onPageChanged?.invoke()
                                        }
                                    )
                                    .testTag("${testTagPrefix}_page_num_${token.number}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Text(
                                        text = token.number.toString(),
                                        style = MonoScoreSmall,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isCurrent) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                        }

                        PageToken.Ellipsis -> {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                Text(
                                    text = "...",
                                    style = MonoScoreSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Next page
                PagerIconButton(
                    icon = Icons.AutoMirrored.Filled.NavigateNext,
                    contentDescription = "Halaman berikutnya",
                    enabled = safePage < totalPages,
                    testTag = "${testTagPrefix}_page_next",
                    onClick = {
                        state.goToPage(safePage + 1, totalItems)
                        onPageChanged?.invoke()
                    }
                )

                // Last page
                PagerIconButton(
                    icon = Icons.Filled.LastPage,
                    contentDescription = "Halaman akhir",
                    enabled = safePage < totalPages,
                    testTag = "${testTagPrefix}_page_last",
                    onClick = {
                        state.goToPage(totalPages, totalItems)
                        onPageChanged?.invoke()
                    }
                )
            }
        }
    }
}

@Composable
private fun PagerIconButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (enabled) {
            MaterialTheme.colorScheme.surface
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (enabled) {
                MaterialTheme.colorScheme.outlineVariant
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            }
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                },
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
