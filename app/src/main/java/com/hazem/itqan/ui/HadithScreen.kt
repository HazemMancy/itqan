package com.hazem.itqan.ui

import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hazem.itqan.R
import com.hazem.itqan.hadith.Hadith
import com.hazem.itqan.hadith.HadithBook
import com.hazem.itqan.hadith.HadithData
import com.hazem.itqan.hadith.HadithGrades
import com.hazem.itqan.hadith.HadithPrefs
import com.hazem.itqan.hadith.HadithSection
import com.hazem.itqan.hadith.HadithText
import com.hazem.itqan.hadith.LastRead
import com.hazem.itqan.ui.theme.Mushaf
import com.hazem.itqan.ui.theme.Palette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

/*
 * The hadith tab. Its pages are kept on a small stack of strings so that Back walks back through them and they survive
 * rotation: "home", "book:<id>", "section:<book>:<num>:<hadith id to show first, or 0>", "search", "bookmarks",
 * "similar:<hadith id>", one hadith with its sharh, takhrij, ruling, narrators and notes "hadith:<id>" (HadithDetail.kt),
 * and the narrator pages (NarratorScreen.kt) "narrators", "narrator:<id>", "isnad:<hadith id>", and al-Mizzi's entry "kamal:<id>".
 */

/** Where a hadith card's links lead: its page of sharh and takhrij, a narrator, the chain page. */
internal class HadithNav(val details: (Int) -> Unit, val narrator: (Int) -> Unit, val isnad: (Int) -> Unit, val kamal: (Int) -> Unit)

internal val LocalHadithNav = androidx.compose.runtime.staticCompositionLocalOf<HadithNav?> { null }

/** A search to open in the hadith tab (from a link into the app: "hadith-search:<query, URL-encoded>"). */
object HadithOpen {
    val search = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    /** A narrator search ("narrator-search:<name, URL-encoded>"). */
    val narrators = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    /** One hadith by its id (the hadith of the day on Home). */
    val hadith = kotlinx.coroutines.flow.MutableStateFlow<Int?>(null)
}

@Composable
fun HadithScreen(onSettings: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        HadithPrefs.load(context)
        // A reader who had an older version of a pack gets the new one without pressing download again.
        HadithData.ensureIfReplaced(context)
        withContext(Dispatchers.IO) {
            com.hazem.itqan.hadith.RijalData.PACK.ensureIfReplaced(context)
            com.hazem.itqan.hadith.IsnadData.PACK.ensureIfReplaced(context)
            HadithData.MORE.ensureIfReplaced(context)
        }
    }
    val state by HadithData.state.collectAsState()
    if (state != com.hazem.itqan.data.SinglePack.State.Ready) {
        HadithDownload(state, onSettings)
        return
    }
    var stack by rememberSaveable { mutableStateOf(listOf("home")) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(0) }
    var narratorQuery by rememberSaveable { mutableStateOf("") }
    // Each page on the stack keeps its own state (its scroll above all) under its own key, so a hadith or narrator opened
    // from a link starts at its top instead of where the page before it was scrolled, and going back finds that page as
    // it was left (1.12.2).
    val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val push: (String) -> Unit = { stack = stack + it }
    val pop: () -> Unit = { pages.removeState("${stack.size}:${stack.last()}"); stack = stack.dropLast(1) }
    BackHandler(enabled = stack.size > 1) { pop() }
    val asked by HadithOpen.search.collectAsState()
    LaunchedEffect(asked) {
        val q = asked ?: return@LaunchedEffect
        HadithOpen.search.value = null
        query = q
        if (stack.last() != "search") stack = stack + "search"
    }
    val askedNarrator by HadithOpen.narrators.collectAsState()
    LaunchedEffect(askedNarrator) {
        val q = askedNarrator ?: return@LaunchedEffect
        HadithOpen.narrators.value = null
        narratorQuery = q
        if (stack.last() != "narrators") stack = stack + "narrators"
    }
    val askedHadith by HadithOpen.hadith.collectAsState()
    LaunchedEffect(askedHadith) {
        val id = askedHadith ?: return@LaunchedEffect
        HadithOpen.hadith.value = null
        if (stack.last() != "hadith:$id") stack = stack + "hadith:$id"
    }
    val page = stack.last()
    val parts = page.split(':')
    val nav = remember { HadithNav(details = { push("hadith:$it") }, narrator = { push("narrator:$it") }, isnad = { push("isnad:$it") }, kamal = { push("kamal:$it") }) }
    androidx.compose.runtime.CompositionLocalProvider(LocalHadithNav provides nav) {
    pages.SaveableStateProvider("${stack.size}:$page") {
    when (parts[0]) {
        "hadith" -> HadithDetailPage(
            parts[1].toInt(), onBack = pop,
            onOpenInBook = { h -> push("section:${h.book}:${h.section}:${h.id}") },
            onSearch = { narratorQuery = it; push("narrators") },
        )
        "book" -> HadithBookPage(parts[1].toInt(), onBack = pop, onSection = { push("section:${parts[1]}:$it:0") })
        "section" -> HadithSectionPage(parts[1].toInt(), parts[2].toInt(), parts[3].toInt(), onBack = pop, onSimilar = { push("similar:$it") }, onIsnad = { push("isnad:$it") })
        "search" -> HadithSearchPage(
            query, { query = it }, filter, { filter = it }, onBack = pop,
            onOpen = { h -> push("section:${h.book}:${h.section}:${h.id}") }, onSimilar = { push("similar:$it") }, onIsnad = { push("isnad:$it") },
        )
        "bookmarks" -> HadithBookmarksPage(
            onBack = pop, onOpen = { h -> push("section:${h.book}:${h.section}:${h.id}") }, onSimilar = { push("similar:$it") }, onIsnad = { push("isnad:$it") },
        )
        "similar" -> HadithSimilarPage(parts[1].toInt(), onBack = pop, onOpen = { h -> push("section:${h.book}:${h.section}:${h.id}") }, onIsnad = { push("isnad:$it") })
        "narrators" -> NarratorSearchPage(narratorQuery, { narratorQuery = it }, onBack = pop, onOpen = { push("narrator:$it") })
        "narrator" -> NarratorPage(parts[1].toInt(), onBack = pop, onSearch = { narratorQuery = it; push("narrators") })
        "isnad" -> IsnadPage(parts[1].toInt(), onBack = pop, onOpen = { link ->
            val n = link.narrator
            if (n != null && com.hazem.itqan.hadith.RijalData.PACK.state.value == com.hazem.itqan.data.SinglePack.State.Ready) push("narrator:$n")
            else push("kamal:${link.kamal}")
        })
        "kamal" -> KamalPage(parts[1].toInt(), onBack = pop, onNarrator = { push("narrator:$it") })
        else -> HadithHome(
            query, { query = it },
            onSearch = { push("search") },
            onBook = { push("book:$it") },
            onBookmarks = { push("bookmarks") },
            onContinue = { push("section:${it.book}:${it.section}:${it.id}") },
            onNarrators = { push("narrators") },
            onSettings = onSettings,
        )
    }
    }
    }
}

/** Before the books are on the phone: what they are, their size and source, and the download. */
@Composable
private fun HadithDownload(state: com.hazem.itqan.data.SinglePack.State, onSettings: () -> Unit) {
    val context = LocalContext.current
    LazyColumn(Modifier.fillMaxSize().background(Palette.Cream), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { HadithTitle(stringResource(R.string.hadith_title), null, null) { SettingsGear(onSettings) } }
        item {
            ItqanCard {
                Text(stringResource(R.string.hadith_intro), style = MaterialTheme.typography.bodyLarge, color = Palette.Ink)
                Spacer(Modifier.height(12.dp))
                listOf(R.string.hadith_books_six, R.string.hadith_books_malik, R.string.hadith_books_forty).forEach {
                    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                        Text("•", color = Palette.GoldText, modifier = Modifier.padding(end = 8.dp))
                        Text(stringResource(it), style = MaterialTheme.typography.bodyMedium, color = Palette.Ink)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.hadith_size, num(HadithData.DOWNLOAD_MB), num(HadithData.DISK_MB)),
                    style = MaterialTheme.typography.bodyMedium, color = Palette.Muted,
                )
                Spacer(Modifier.height(16.dp))
                when (state) {
                    is com.hazem.itqan.data.SinglePack.State.Downloading -> {
                        Text(
                            if (state.unpacking) stringResource(R.string.hadith_unpacking)
                            else stringResource(R.string.hadith_downloading, num((state.fraction * 100).toInt())),
                            style = MaterialTheme.typography.labelLarge, color = Palette.GreenText,
                        )
                        Spacer(Modifier.height(8.dp))
                        if (state.unpacking) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Palette.Green, trackColor = Palette.GreenTint)
                        else LinearProgressIndicator({ state.fraction }, Modifier.fillMaxWidth(), color = Palette.Green, trackColor = Palette.GreenTint)
                    }
                    is com.hazem.itqan.data.SinglePack.State.Failed -> {
                        Text(stringResource(R.string.hadith_failed), style = MaterialTheme.typography.bodyMedium, color = Palette.Red)
                        Spacer(Modifier.height(10.dp))
                        PillButton(stringResource(R.string.hadith_retry), ItqanIcons.Download) { HadithData.ensure(context) }
                    }
                    else -> PillButton(stringResource(R.string.hadith_download), ItqanIcons.Download) { HadithData.ensure(context) }
                }
            }
        }
    }
}

@Composable
internal fun HadithTitle(title: String, subtitle: String?, onBack: (() -> Unit)?, trailing: (@Composable () -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Spacer(Modifier.width(4.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = Palette.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
        }
        trailing?.invoke()
    }
}

/** The pages under the tab: a back arrow and a title over a list. */
@Composable
private fun HadithPage(title: String, subtitle: String?, onBack: () -> Unit, content: LazyListScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Box(Modifier.padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)) { HadithTitle(title, subtitle, onBack) }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
internal fun SearchField(query: String, onQuery: (String) -> Unit, onSubmit: (() -> Unit)?, focus: FocusRequester? = null, hint: Int = R.string.hadith_search_hint) {
    val keyboard = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = query,
        onValueChange = onQuery,
        modifier = Modifier.fillMaxWidth().let { m -> focus?.let { m.focusRequester(it) } ?: m },
        singleLine = true,
        textStyle = TextStyle(fontFamily = Mushaf, fontSize = 20.sp, color = Palette.Ink),
        leadingIcon = { Icon(ItqanIcons.Search, contentDescription = null, tint = Palette.Muted) },
        trailingIcon = if (query.isNotEmpty()) {
            { IconButton(onClick = { onQuery("") }) { Icon(ItqanIcons.Close, contentDescription = stringResource(R.string.hadith_clear), tint = Palette.Muted) } }
        } else null,
        placeholder = { Text(stringResource(hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); onSubmit?.invoke() }),
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Palette.Green, unfocusedBorderColor = Palette.Line, cursorColor = Palette.Green,
            focusedContainerColor = Palette.Card, unfocusedContainerColor = Palette.Card,
        ),
    )
}

@Composable
private fun HadithHome(
    query: String,
    onQuery: (String) -> Unit,
    onSearch: () -> Unit,
    onBook: (Int) -> Unit,
    onBookmarks: () -> Unit,
    onContinue: (LastRead) -> Unit,
    onNarrators: () -> Unit,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val arabic = isArabic()
    val moreState by HadithData.MORE.state.collectAsState()
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { HadithData.MORE.refresh(context) } }
    val books by produceState<List<HadithBook>>(emptyList(), moreState == com.hazem.itqan.data.SinglePack.State.Ready) {
        value = withContext(Dispatchers.IO) { HadithData.books(context) }
    }
    val bookmarks by HadithPrefs.bookmarks.collectAsState()
    val last by HadithPrefs.lastRead.collectAsState()
    val lastLabel by produceState<String?>(null, last, books) {
        val l = last ?: run { value = null; return@produceState }
        value = withContext(Dispatchers.IO) {
            val b = HadithData.book(context, l.book) ?: return@withContext null
            val s = HadithData.section(context, l.book, l.section)
            val h = HadithData.hadith(context, l.id)
            listOfNotNull(
                if (arabic) b.nameAr else b.nameEn,
                s?.let { if (arabic) it.nameAr else it.nameEn }?.takeIf { it != b.nameAr && it != b.nameEn },
                h?.let { localDigits(HadithText.citedNumber(it, b.key), arabic) },
            ).joinToString(" · ")
        }
    }
    LazyColumn(Modifier.fillMaxSize().background(Palette.Cream), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Box(Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) { HadithTitle(stringResource(R.string.hadith_title), stringResource(R.string.hadith_subtitle), null) { SettingsGear(onSettings) } } }
        item { SearchField(query, onQuery, onSubmit = { if (query.isNotBlank()) onSearch() }) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                HomeTile(
                    Modifier.weight(1f), ItqanIcons.Bookmark, stringResource(R.string.hadith_bookmarks),
                    if (bookmarks.isEmpty()) stringResource(R.string.hadith_none_yet) else hadithCount(bookmarks.size), onBookmarks,
                )
                HomeTile(
                    Modifier.weight(1f), ItqanIcons.History, stringResource(R.string.hadith_continue),
                    lastLabel ?: stringResource(R.string.hadith_none_yet), { last?.let(onContinue) }, enabled = last != null,
                )
            }
        }
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Palette.Card, RoundedCornerShape(18.dp))
                    .clickable(onClick = onNarrators)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(42.dp).background(Palette.NextBg, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    Icon(ItqanIcons.People, contentDescription = null, tint = Palette.GoldText, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.rijal_title), style = MaterialTheme.typography.titleMedium, color = Palette.Ink)
                    Text(stringResource(R.string.rijal_subtitle), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
                Icon(ItqanIcons.ChevronEnd, contentDescription = null, tint = Palette.Muted)
            }
        }
        item { Text(stringResource(R.string.hadith_books), style = MaterialTheme.typography.titleMedium, color = Palette.Ink, modifier = Modifier.padding(top = 6.dp, start = 4.dp)) }
        items(books, key = { it.id }) { b ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Palette.Card, RoundedCornerShape(18.dp))
                    .clickable { onBook(b.id) }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(42.dp).background(Palette.GreenTint, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    Icon(ItqanIcons.Book, contentDescription = null, tint = Palette.Green, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (arabic) b.nameAr else b.nameEn, style = MaterialTheme.typography.titleMedium, color = Palette.Ink)
                    Text(hadithCount(b.count), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
                Icon(ItqanIcons.ChevronEnd, contentDescription = null, tint = Palette.Muted)
            }
        }
        if (moreState != com.hazem.itqan.data.SinglePack.State.Ready) item { MorePackCard() }
    }
}

@Composable
private fun HomeTile(modifier: Modifier, icon: ImageVector, title: String, detail: String, onClick: () -> Unit, enabled: Boolean = true) {
    Column(
        modifier
            .background(Palette.Card, RoundedCornerShape(18.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(14.dp),
    ) {
        Icon(icon, contentDescription = null, tint = Palette.Gold, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, color = Palette.Ink)
        Text(detail, style = MaterialTheme.typography.bodySmall, color = Palette.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun hadithCount(n: Int): String {
    val res = LocalContext.current.resources
    return localDigits(res.getQuantityString(R.plurals.hadith_count, n, n), isArabic())
}

@Composable
private fun HadithBookPage(bookId: Int, onBack: () -> Unit, onSection: (Int) -> Unit) {
    val context = LocalContext.current
    val arabic = isArabic()
    val book by produceState<HadithBook?>(null, bookId) { value = withContext(Dispatchers.IO) { HadithData.book(context, bookId) } }
    val sections by produceState<List<HadithSection>?>(null, bookId) { value = withContext(Dispatchers.IO) { HadithData.sections(context, bookId) } }
    HadithPage(book?.let { if (arabic) it.nameAr else it.nameEn } ?: "", book?.let { hadithCount(it.count) }, onBack) {
        val list = sections
        if (list == null) item { Loading() }
        else items(list, key = { it.num }) { s ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Palette.Card, RoundedCornerShape(16.dp))
                    .clickable { onSection(s.num) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(34.dp).background(Palette.GreenTint, RoundedCornerShape(50)), contentAlignment = Alignment.Center) {
                    Text(num(s.num), style = MaterialTheme.typography.labelLarge, color = Palette.GreenText)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (arabic) s.nameAr else s.nameEn, style = MaterialTheme.typography.titleSmall, color = Palette.Ink)
                    Text(
                        (if (s.firstNum.isEmpty()) "" else localDigits(if (s.firstNum == s.lastNum || s.lastNum.isEmpty()) s.firstNum else "${s.firstNum}–${s.lastNum}", arabic) + " · ") + hadithCount(s.count),
                        style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
                    )
                }
            }
        }
    }
}

@Composable
internal fun Loading() {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Palette.Green) }
}

/** What a list of hadith cards needs besides the hadiths: their books, section names and how many similar texts each has. */
internal class CardInfo(val books: Map<Int, HadithBook>, val sections: Map<Pair<Int, Int>, HadithSection>, val similar: Map<Int, Int>)

internal suspend fun cardInfo(context: android.content.Context, hadiths: List<Hadith>): CardInfo = withContext(Dispatchers.IO) {
    val books = HadithData.books(context).associateBy { it.id }
    val sections = hadiths.map { it.book }.distinct().flatMap { HadithData.sections(context, it) }.associateBy { it.book to it.num }
    CardInfo(books, sections, HadithData.similarCounts(context, hadiths.map { it.id }))
}

@Composable
private fun HadithSectionPage(bookId: Int, sectionNum: Int, focusId: Int, onBack: () -> Unit, onSimilar: (Int) -> Unit, onIsnad: (Int) -> Unit) {
    val context = LocalContext.current
    val arabic = isArabic()
    val data by produceState<Pair<List<Hadith>, CardInfo>?>(null, bookId, sectionNum) {
        value = withContext(Dispatchers.IO) {
            val list = HadithData.hadiths(context, bookId, sectionNum)
            list to cardInfo(context, list)
        }
    }
    val book = data?.second?.books?.get(bookId)
    val section = data?.second?.sections?.get(bookId to sectionNum)
    val listState = rememberLazyListState()
    // Opens at the hadith asked for, then keeps note of where the reader is.
    LaunchedEffect(data) {
        val list = data?.first ?: return@LaunchedEffect
        val at = list.indexOfFirst { it.id == focusId }
        if (at > 0) listState.scrollToItem(at)
        snapshotFlow { listState.firstVisibleItemIndex }.distinctUntilChanged().collect { i ->
            list.getOrNull(i)?.let { HadithPrefs.read(context, LastRead(bookId, sectionNum, it.id)) }
        }
    }
    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Box(Modifier.padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)) {
            HadithTitle(
                section?.let { if (arabic) it.nameAr else it.nameEn } ?: "",
                book?.let { if (arabic) it.nameAr else it.nameEn },
                onBack,
            )
        }
        val d = data
        if (d == null) Loading()
        else LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(d.first, key = { it.id }) { h ->
                HadithCard(h, d.second, showBook = false, highlight = null, onSimilar = onSimilar, onOpen = null, focused = h.id == focusId, onIsnad = onIsnad)
            }
        }
    }
}

@Composable
private fun HadithSearchPage(
    query: String,
    onQuery: (String) -> Unit,
    filter: Int,
    onFilter: (Int) -> Unit,
    onBack: () -> Unit,
    onOpen: (Hadith) -> Unit,
    onSimilar: (Int) -> Unit,
    onIsnad: (Int) -> Unit,
) {
    val context = LocalContext.current
    val arabic = isArabic()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (query.isBlank()) runCatching { focus.requestFocus() } }
    val books by produceState<List<HadithBook>>(emptyList()) { value = withContext(Dispatchers.IO) { HadithData.books(context) } }
    // Searches a moment after typing stops; null while it runs.
    val result by produceState<Pair<HadithData.SearchResult, CardInfo>?>(null, query, filter) {
        value = null
        if (query.isBlank()) return@produceState
        delay(250)
        value = withContext(Dispatchers.IO) {
            val r = HadithData.search(context, query, filter.takeIf { it > 0 })
            r to cardInfo(context, r.hadiths)
        }
    }
    Column(Modifier.fillMaxSize().background(Palette.Cream)) {
        Row(Modifier.padding(start = 8.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(ItqanIcons.Back, contentDescription = stringResource(R.string.back), tint = Palette.Ink) }
            Spacer(Modifier.width(4.dp))
            Box(Modifier.weight(1f)) { SearchField(query, onQuery, onSubmit = null, focus = focus) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(stringResource(R.string.hadith_all_books), filter == 0) { onFilter(0) }
            books.forEach { b -> FilterChip(if (arabic) b.nameAr else b.nameEn, filter == b.id) { onFilter(b.id) } }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val r = result
            when {
                query.isBlank() -> item { Note(stringResource(R.string.hadith_search_help)) }
                r == null -> item { Loading() }
                r.first.total == 0 -> item { Note(stringResource(R.string.hadith_no_results)) }
                else -> {
                    item {
                        Text(
                            if (r.first.limited) stringResource(R.string.hadith_results_limited, num(r.first.hadiths.size), num(r.first.total))
                            else stringResource(R.string.hadith_results, hadithCount(r.first.total)),
                            style = MaterialTheme.typography.labelLarge, color = Palette.Muted, modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                    items(r.first.hadiths, key = { it.id }) { h ->
                        HadithCard(h, r.second, showBook = true, highlight = query, onSimilar = onSimilar, onOpen = onOpen, onIsnad = onIsnad)
                    }
                }
            }
        }
    }
}

@Composable
internal fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .background(if (selected) Palette.Green else Palette.Card, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) androidx.compose.ui.graphics.Color.White else Palette.Ink, maxLines = 1)
    }
}

@Composable
internal fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Palette.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(24.dp))
}

@Composable
private fun HadithBookmarksPage(onBack: () -> Unit, onOpen: (Hadith) -> Unit, onSimilar: (Int) -> Unit, onIsnad: (Int) -> Unit) {
    val context = LocalContext.current
    val ids by HadithPrefs.bookmarks.collectAsState()
    // Read once when the page opens, so a card taken off the list stays until the page is left (and can be put back).
    val data by produceState<Pair<List<Hadith>, CardInfo>?>(null) {
        value = withContext(Dispatchers.IO) {
            val list = HadithData.hadithsById(context, ids)
            list to cardInfo(context, list)
        }
    }
    HadithPage(stringResource(R.string.hadith_bookmarks), if (ids.isEmpty()) null else hadithCount(ids.size), onBack) {
        val d = data
        when {
            d == null -> item { Loading() }
            d.first.isEmpty() -> item { Note(stringResource(R.string.hadith_bookmarks_empty)) }
            else -> items(d.first, key = { it.id }) { h -> HadithCard(h, d.second, showBook = true, highlight = null, onSimilar = onSimilar, onOpen = onOpen, onIsnad = onIsnad) }
        }
    }
}

@Composable
private fun HadithSimilarPage(id: Int, onBack: () -> Unit, onOpen: (Hadith) -> Unit, onIsnad: (Int) -> Unit) {
    val context = LocalContext.current
    val data by produceState<Triple<Hadith?, List<Pair<Hadith, Int>>, CardInfo>?>(null, id) {
        value = withContext(Dispatchers.IO) {
            val h = HadithData.hadith(context, id)
            val similar = HadithData.similar(context, id).map { it.hadith to it.score }
            Triple(h, similar, cardInfo(context, listOfNotNull(h) + similar.map { it.first }))
        }
    }
    HadithPage(stringResource(R.string.hadith_similar_title), null, onBack) {
        val d = data
        if (d == null) {
            item { Loading() }
            return@HadithPage
        }
        d.first?.let { h -> item { HadithCard(h, d.third, showBook = true, highlight = null, onSimilar = null, onOpen = onOpen, focused = true, onIsnad = onIsnad) } }
        item {
            Row(
                Modifier.fillMaxWidth().background(Palette.NextBg, RoundedCornerShape(14.dp)).padding(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Icon(ItqanIcons.Link, contentDescription = null, tint = Palette.GoldText, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.hadith_similar_note), style = MaterialTheme.typography.bodySmall, color = Palette.Ink)
            }
        }
        if (d.second.isEmpty()) item { Note(stringResource(R.string.hadith_similar_none)) }
        items(d.second, key = { it.first.id }) { (h, _) ->
            HadithCard(h, d.third, showBook = true, highlight = null, onSimilar = null, onOpen = onOpen, onIsnad = onIsnad)
        }
    }
}

/**
 * One hadith: its number (and book, where the list mixes books), the text with its tashkeel in the Mushaf font, and
 * bookmark, copy, share, the texts in other books with the same wording, and (outside its own section) its place in the book.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun HadithCard(
    h: Hadith,
    info: CardInfo,
    showBook: Boolean,
    highlight: String?,
    onSimilar: ((Int) -> Unit)?,
    onOpen: ((Hadith) -> Unit)?,
    focused: Boolean = false,
    onIsnad: ((Int) -> Unit)? = null,
    /** On the hadith's own page: no button to open that page again. */
    inDetails: Boolean = false,
) {
    val context = LocalContext.current
    val arabic = isArabic()
    val book = info.books[h.book] ?: return
    val section = info.sections[h.book to h.section]
    val bookmarks by HadithPrefs.bookmarks.collectAsState()
    val marked = h.id in bookmarks
    val number = HadithText.citedNumber(h, book.key)
    val other = HadithText.otherNumber(h, book.key)
    val nav = LocalHadithNav.current
    val text: AnnotatedString = rememberHadithText(h, book.key, highlight, nav)
    val share = remember(h.id) { HadithText.shareText(h, book, section?.nameAr) }
    ItqanCard(background = if (focused) Palette.NextBg else Palette.Card, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Chip(localDigits(number, arabic), Palette.GreenText, Palette.GreenTint)
            if (other != null) {
                Spacer(Modifier.width(6.dp))
                Chip(stringResource(R.string.hadith_bashair, localDigits(other, arabic)), Palette.Muted, Palette.Cream)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                if (showBook) listOfNotNull(if (arabic) book.nameAr else book.nameEn, section?.let { if (arabic) it.nameAr else it.nameEn }).distinct().joinToString(" · ")
                else "",
                style = MaterialTheme.typography.labelMedium, color = Palette.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { HadithPrefs.toggle(context, h.id) }) {
                Icon(
                    if (marked) ItqanIcons.Bookmark else ItqanIcons.BookmarkOutline,
                    contentDescription = stringResource(if (marked) R.string.hadith_unbookmark else R.string.hadith_bookmark),
                    tint = if (marked) Palette.Gold else Palette.Muted,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        val grades = remember(h.id) { HadithGrades.of(h.grades) }
        // Holding the hadith opens it whole with its source to copy or share, as holding an ayah does in the Mushaf;
        // a tap on a narrator's name still opens that narrator.
        var hold by remember(h.id) { mutableStateOf(false) }
        Text(
            text, style = TextStyle(fontFamily = Mushaf, fontSize = 21.sp, lineHeight = 42.sp, color = Palette.Ink, textAlign = TextAlign.Start),
            modifier = Modifier.pointerInput(h.id) { detectTapGestures(onLongPress = { hold = true }) },
        )
        if (hold) {
            CopyShareDialog(
                (if (arabic) book.nameAr else book.nameEn) + " · " + localDigits(number, arabic), share, R.string.hadith_copied,
            ) { hold = false }
        }
        val unsettled = remember(h.id) { com.hazem.itqan.hadith.Unsettled.of(context, h.id) }
        if (unsettled.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            UnsettledMark(unsettled, arabic)
        }
        if (grades.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            SelectionContainer { HadithGradeRows(grades, arabic) }
        }
        Spacer(Modifier.height(8.dp))
        androidx.compose.foundation.layout.FlowRow(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.Center,
        ) {
            IconButton(onClick = { copyText(context, share, R.string.hadith_copied) }) { Icon(ItqanIcons.Copy, contentDescription = stringResource(R.string.ayah_copy), tint = Palette.GreenText) }
            IconButton(onClick = { shareText(context, share) }) { Icon(ItqanIcons.Share, contentDescription = stringResource(R.string.ayah_share), tint = Palette.GreenText) }
            if (onIsnad != null && (inDetails || nav == null)) {
                IconButton(onClick = { onIsnad(h.id) }) { Icon(ItqanIcons.People, contentDescription = stringResource(R.string.isnad_title), tint = Palette.GreenText) }
            }
            if (!inDetails && nav != null) {
                TextButton(onClick = { nav.details(h.id) }) {
                    Icon(ItqanIcons.Tafsir, contentDescription = null, tint = Palette.GreenText, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.hadith_details), color = Palette.GreenText, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
            val similar = info.similar[h.id] ?: 0
            if (onSimilar != null && similar > 0) {
                TextButton(onClick = { onSimilar(h.id) }) {
                    Icon(ItqanIcons.Link, contentDescription = null, tint = Palette.GoldText, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.hadith_similar, num(similar)), color = Palette.GoldText, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
            if (onOpen != null) {
                TextButton(onClick = { onOpen(h) }) {
                    Text(stringResource(R.string.hadith_open_in_book), color = Palette.GreenText, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }
            }
        }
    }
}

/** Each scholar's ruling on its own line, named as his: "حكم الألباني: صحيح". */
@Composable
internal fun HadithGradeRows(grades: List<HadithGrades.Grade>, arabic: Boolean) {
    Column(
        Modifier.fillMaxWidth().background(Palette.Cream, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        grades.forEach { g ->
            Row(verticalAlignment = Alignment.Top) {
                val dot = when (g.kind) {
                    HadithGrades.Kind.SOUND -> Palette.Green
                    HadithGrades.Kind.WEAK -> Palette.Red
                    HadithGrades.Kind.OTHER -> Palette.Muted
                }
                Box(Modifier.padding(top = 7.dp).size(7.dp).background(dot, CircleShape))
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.hadith_grade_by, g.name(arabic), g.text(arabic)),
                    style = MaterialTheme.typography.bodyMedium, color = Palette.Ink,
                )
            }
        }
    }
}

/** In the settings: whether the hadith books are on the phone, and deleting them (bookmarks stay). */
@Composable
internal fun HadithDataCard() {
    val context = LocalContext.current
    LaunchedEffect(Unit) { HadithData.refresh(context) }
    val state by HadithData.state.collectAsState()
    var asking by remember { mutableStateOf(false) }
    ItqanCard(padding = 16.dp) {
        Text(stringResource(R.string.hadith_settings_title), style = MaterialTheme.typography.titleSmall)
        Text(
            if (state == com.hazem.itqan.data.SinglePack.State.Ready) stringResource(R.string.hadith_settings_ready, num(HadithData.DISK_MB))
            else stringResource(R.string.hadith_settings_missing),
            style = MaterialTheme.typography.bodySmall, color = Palette.Muted,
        )
        if (state == com.hazem.itqan.data.SinglePack.State.Ready) {
            TextButton(onClick = { asking = true }) { Text(stringResource(R.string.hadith_delete), color = Palette.Muted) }
        }
    }
    if (asking) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.hadith_delete)) },
            text = { Text(stringResource(R.string.hadith_delete_confirm), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { HadithData.delete(context); asking = false }) { Text(stringResource(R.string.hadith_delete_yes), color = Palette.Red) }
            },
            dismissButton = {
                TextButton(onClick = { asking = false }) { Text(stringResource(R.string.hadith_delete_no), color = Palette.GreenText) }
            },
        )
    }
}

/**
 * The mark under a hadith whose wording differs from the printed edition at a place not yet settled: a short line, and
 * on a tap our word and the print's word for each place.
 */
@Composable
private fun UnsettledMark(places: List<com.hazem.itqan.hadith.Unsettled.Place>, arabic: Boolean) {
    var open by remember(places) { mutableStateOf(false) }
    val nothing = stringResource(R.string.hadith_unsettled_nothing)
    Column(
        Modifier.fillMaxWidth().background(Palette.NextBg, RoundedCornerShape(12.dp)).clickable { open = !open }
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(ItqanIcons.Flag, contentDescription = null, tint = Palette.GoldText, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                if (places.size == 1) stringResource(R.string.hadith_unsettled_one)
                else stringResource(R.string.hadith_unsettled_many, localDigits(places.size.toString(), arabic)),
                style = MaterialTheme.typography.labelLarge, color = Palette.GoldText, modifier = Modifier.weight(1f),
            )
            Icon(ItqanIcons.Expand, contentDescription = null, tint = Palette.GoldText, modifier = Modifier.size(18.dp))
        }
        if (open) {
            places.forEach { p ->
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.hadith_unsettled_ours, p.ours.ifEmpty { nothing }),
                    style = TextStyle(fontFamily = Mushaf, fontSize = 17.sp, lineHeight = 30.sp, color = Palette.Ink),
                )
                Text(
                    stringResource(R.string.hadith_unsettled_print, p.print.ifEmpty { nothing }),
                    style = TextStyle(fontFamily = Mushaf, fontSize = 17.sp, lineHeight = 30.sp, color = Palette.Ink),
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.hadith_unsettled_note), style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
    }
}
