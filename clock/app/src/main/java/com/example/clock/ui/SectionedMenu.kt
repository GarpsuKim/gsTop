package com.example.clock.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MenuDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight

/**
 * 2단계 메뉴의 영역 하나.
 * [title]: 영역 이름. [icon]: 이름 앞 아이콘. [value]: 첫 팝업에서 이름 오른쪽에 보일 지금 값 (없으면 null).
 * [items]: 영역 팝업에 나올 항목들. [close] 를 부르면 팝업이 닫힘.
 * [action]: 항목이 하나뿐인 영역 (예: [시보 설정], [알람 열기]) — 영역 팝업 없이 누르면 바로 실행.
 *           있으면 [items] 는 쓰지 않음.
 */
class MenuSection(
    @StringRes val title: Int,
    val icon: ImageVector? = null,
    val value: (@Composable () -> String)? = null,
    val action: (() -> Unit)? = null,
    /** 영역 목록에서 이 영역 위에 구분선. */
    val dividerBefore: Boolean = false,
    /** 지금 켜져 있는지 (꺼짐이 아님). true 면 영역 목록에서 바탕색으로 강조. null = 강조 안 함. */
    val active: (@Composable () -> Boolean)? = null,
    val items: @Composable (close: () -> Unit) -> Unit = {},
)

/**
 * 영역이 여러 개인 메뉴 버튼 (2단계):
 *  1. 버튼을 누르면 → 영역 이름만 있는 팝업 (오른쪽에 지금 값과 ›)
 *  2. 영역을 누르면 → 그 영역의 항목만 있는 팝업 (맨 위 [← 영역 이름] = 첫 팝업으로 돌아가기)
 *     (항목이 하나뿐인 영역은 [MenuSection.action] 으로 바로 실행)
 * 한 팝업에 여러 영역의 항목을 한꺼번에 늘어놓지 않음.
 * [뒤로] 버튼·팝업 바깥 누르기 = 열린 팝업 닫기.
 * [button]: 버튼 안 내용 (아이콘 + 글자). 끝에 ▾ 는 자동으로 붙음.
 */
@Composable
fun SectionedMenuButton(
    sections: List<MenuSection>,
    /** 바깥에서 이 영역 팝업을 다시 열어 달라는 요청 (예: 하위 창을 닫고 돌아올 때). null = 없음. */
    openSectionRequest: Int? = null,
    onOpenSectionRequestHandled: () -> Unit = {},
    button: @Composable RowScope.() -> Unit,
) {
    var listOpen by remember { mutableStateOf(false) }
    var openSection by remember { mutableIntStateOf(-1) } // -1 = 영역 팝업 닫힘
    androidx.compose.runtime.LaunchedEffect(openSectionRequest) {
        val i = openSectionRequest ?: return@LaunchedEffect
        listOpen = false
        openSection = i
        onOpenSectionRequestHandled()
    }

    Box {
        TextButton(
            onClick = { listOpen = true },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        ) {
            button()
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp))
        }

        // 1단계: 영역 이름만
        InlineDropdown(expanded = listOpen, onDismissRequest = { listOpen = false }) {
            sections.forEachIndexed { i, s ->
                if (s.dividerBefore && i > 0) HorizontalDivider(Modifier.padding(vertical = 4.dp))
                // 켜져 있는 영역: 진한 파란 바탕 + 흰 굵은 글자 (눈에 잘 띄게)
                val on = s.active?.invoke() == true
                DropdownMenuItem(
                    modifier = if (on) {
                        Modifier
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .background(ActiveBg, RoundedCornerShape(10.dp))
                    } else {
                        Modifier
                    },
                    colors = if (on) {
                        MenuDefaults.itemColors(textColor = Color.White, leadingIconColor = Color.White, trailingIconColor = Color.White)
                    } else {
                        MenuDefaults.itemColors()
                    },
                    text = {
                        Text(
                            stringResource(s.title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (on) FontWeight.Bold else null,
                        )
                    },
                    leadingIcon = s.icon?.let { icon -> { Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp)) } },
                    trailingIcon = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            s.value?.let { value ->
                                Text(
                                    value(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (on) Color.White else MaterialTheme.colorScheme.primary,
                                    fontWeight = if (on) FontWeight.Bold else null,
                                )
                                Spacer(Modifier.width(4.dp))
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                    onClick = {
                        listOpen = false
                        val action = s.action
                        if (action != null) action() else openSection = i
                    },
                )
            }
        }

        // 2단계: 고른 영역의 항목만
        InlineDropdown(expanded = openSection >= 0, onDismissRequest = { openSection = -1 }) {
            val s = sections.getOrNull(openSection) ?: return@InlineDropdown
            // 맨 위: [← 영역 이름] → 영역 목록으로 돌아가기
            DropdownMenuItem(
                text = { Text(stringResource(s.title), style = MaterialTheme.typography.titleSmall) },
                leadingIcon = {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                onClick = {
                    openSection = -1
                    listOpen = true
                },
            )
            HorizontalDivider(Modifier.padding(bottom = 4.dp))
            s.items { openSection = -1 }
        }
    }
}

/** 켜져 있는 영역의 바탕색 (진한 파랑: 어두운 메뉴에서 눈에 잘 띔). */
private val ActiveBg = Color(0xFF1565C0)
