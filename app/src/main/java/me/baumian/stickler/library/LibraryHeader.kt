package me.baumian.stickler.library

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.unit.*
import me.baumian.stickler.R
import me.baumian.stickler.design.PaperTab

@Composable
fun RowScope.LibraryTitle(settings: () -> Unit) {
    Image(painterResource(R.drawable.sticker), null, Modifier.size(52.dp))
    Spacer(Modifier.width(6.dp))
    BasicText(
        "Stickler",
        Modifier.weight(1f),
        style =
            MaterialTheme.typography.headlineLarge.copy(
                color = MaterialTheme.colorScheme.primary,
                lineHeight = TextUnit.Unspecified,
                letterSpacing = (-.035).em,
                textGeometricTransform = TextGeometricTransform(scaleX = 1.08f),
            ),
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(16.sp, 46.sp),
    )
    IconButton(settings) { Icon(painterResource(R.drawable.gear), "Settings") }
}

@Composable
fun PackTabs(packs: List<Pack>, current: Pack?, select: (String?) -> Unit, create: () -> Unit) {
    val scroll = rememberLazyListState()
    val active = packs.indexOf(current) + 1
    LaunchedEffect(active) {
        val info = scroll.layoutInfo
        val tab = info.visibleItemsInfo.find { it.index == active }
        if (tab == null || tab.offset < 0 || tab.offset + tab.size > info.viewportEndOffset)
            scroll.scrollToItem(active)
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
        val tabWidth = (maxWidth / 4).coerceIn(72.dp, 112.dp)
        Column {
            LazyRow(state = scroll, verticalAlignment = Alignment.Bottom) {
                item {
                    PaperTab(
                        "All",
                        3,
                        current == null,
                        { select(null) },
                        Modifier.widthIn(min = tabWidth),
                    )
                }
                itemsIndexed(packs, key = { _, pack -> pack.id }) { index, pack ->
                    PaperTab(
                        pack.name,
                        index,
                        current == pack,
                        { select(pack.id) },
                        Modifier.widthIn(tabWidth, 240.dp),
                    )
                }
                item { TextButton(create) { Text("+ New pack") } }
            }
            HorizontalDivider(thickness = 2.dp, color = MaterialTheme.colorScheme.primary)
        }
    }
}
