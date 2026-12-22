package com.folio.core.network

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Registry mapping Weibo `[emoji]` phrases to HTTPS image URLs, plus categorized emoji catalog
 * synced from `weibo.com/ajax/statuses/config` and cached locally via [WeiboEmojiCacheManager].
 */
object WeiboEmojiRegistry {
    private val imgTagRegex = Regex("""<img\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val altRegex = Regex("""\balt\s*=\s*(?:["'](\[[^"']+\])["']|(\[[^\s"'<>]+\]))""", RegexOption.IGNORE_CASE)
    private val titleRegex = Regex("""\btitle\s*=\s*(?:["'](\[[^"']+\])["']|(\[[^\s"'<>]+\]))""", RegexOption.IGNORE_CASE)
    private val srcRegex = Regex("""\b(?:data-src|src)\s*=\s*(?:["']([^"']+)["']|([^\s"'<>]+))""", RegexOption.IGNORE_CASE)

    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    private const val BASE = "https://face.t.sinajs.cn/t4/appstyle/expression/ext/normal"

    private val map = ConcurrentHashMap<String, String>().apply {
        putAll(
            mapOf(
                "[微笑]" to "$BASE/e3/2018new_weixioa02_org.png",
                "[可爱]" to "$BASE/09/2018new_keai_org.png",
                "[太开心]" to "$BASE/1e/2018new_taikaixin_org.png",
                "[鼓掌]" to "$BASE/6e/2018new_guzhang_org.png",
                "[嘻嘻]" to "$BASE/33/2018new_xixi_org.png",
                "[哈哈]" to "$BASE/8f/2018new_haha_org.png",
                "[笑cry]" to "$BASE/4a/2018new_xiaoku_thumb.png",
                "[允悲]" to "$BASE/83/2018new_kuxiao_org.png",
                "[打脸]" to "$BASE/c6/201810_dalian_mobile.png",
                "[捂嘴哭]" to "$BASE/b4/2025_wuzuiku_mobile.png",
                "[苦涩]" to "$BASE/5f/2021_bitter_mobile.png",
                "[doge]" to "$BASE/a1/2018new_doge02_org.png",
                "[二哈]" to "$BASE/22/2018new_erha_org.png",
                "[喵喵]" to "$BASE/7b/2018new_miaomiao_org.png",
                "[吃瓜]" to "$BASE/01/2018new_chigua_org.png",
                "[跪了]" to "$BASE/75/2018new_gui_org.png",
                "[泪]" to "$BASE/87/201810_lei_mobile.png",
                "[心]" to "$BASE/8a/2018new_xin_org.png",
                "[赞]" to "$BASE/e6/2018new_zan_org.png",
                "[good]" to "$BASE/8a/2018new_good_org.png",
                "[ok]" to "$BASE/45/2018new_ok_org.png",
                "[抱抱]" to "$BASE/42/2018new_baobao_org.png",
                "[爱你]" to "$BASE/f6/2018new_aini_org.png",
                "[思考]" to "$BASE/30/2018new_sikao_org.png",
                "[衰]" to "$BASE/a2/2018new_shuai_org.png",
                "[怒]" to "$BASE/f6/2018new_nu_org.png",
                "[偷笑]" to "$BASE/71/2018new_touxiao_org.png",
                "[鲜花]" to "$BASE/d4/2018new_xianhua_org.png",
                "[蜡烛]" to "$BASE/16/2018new_lazhu_org.png",
                "[并不简单]" to "$BASE/aa/2018new_bingbujiandan_org.png",
                "[费解]" to "$BASE/2a/2018new_wenhao_org.png",
                "[憧憬]" to "$BASE/c9/2018new_chongjing_org.png",
                "[打call]" to "$BASE/2a/moren_dacall_mobile.png",
                "[加油]" to "$BASE/9f/2018new_jiayou_org.png",
                "[666]" to "$BASE/6c/2022_666_org.png",
                "[害羞]" to "$BASE/c1/2018new_haixiu_org.png",
                "[委屈]" to "$BASE/a5/2018new_weiqu_org.png",
                "[汗]" to "$BASE/28/2018new_han_org.png",
                "[黑线]" to "$BASE/a3/2018new_heixian_org.png",
                "[拜拜]" to "$BASE/fd/2018new_baibai_org.png",
                "[摊手]" to "$BASE/62/2018new_tanshou_org.png",
                "[疑问]" to "$BASE/b8/2018new_ningwen_org.png",
                "[嘘]" to "$BASE/b0/2018new_xu_org.png",
                "[坏笑]" to "$BASE/4d/2018new_huaixiao_org.png",
                "[阴险]" to "$BASE/9e/2018new_yinxian_org.png",
                "[可怜]" to "$BASE/96/2018new_kelian_org.png",
                "[酷]" to "$BASE/c4/2018new_ku_org.png",
                "[吐]" to "$BASE/08/2018new_tu_org.png",
                "[怒骂]" to "$BASE/87/2018new_zhouma_org.png",
                "[晕]" to "$BASE/07/2018new_yun_org.png",
                "[失望]" to "$BASE/aa/2018new_shiwang_org.png",
                "[白眼]" to "$BASE/ef/2018new_landelini_org.png",
                "[裂开]" to "$BASE/1b/202011_liekai_org.png",
                "[求饶]" to "$BASE/ec/moren_qiurao_mobile.png",
                "[哇]" to "$BASE/79/2022_wow_mobile.png",
                "[抱一抱]" to "$BASE/af/2020_hug_org.png",
                "[色]" to "$BASE/9d/2018new_huaxin_org.png",
                "[拳头]" to "$BASE/86/2018new_quantou_org.png",
                "[作揖]" to "$BASE/e7/2018new_zuoyi_org.png",
                "[握手]" to "$BASE/e9/2018new_woshou_org.png",
                "[中国赞]" to "$BASE/6d/2018new_zhongguozan_org.png",
                "[给力]" to "$BASE/36/2018new_geili_org.png",
                "[馋嘴]" to "$BASE/fa/2018new_chanzui_org.png",
                "[挤眼]" to "$BASE/43/2018new_jiyan_org.png",
                "[闭嘴]" to "$BASE/62/2018new_bizui_org.png",
                "[鄙视]" to "$BASE/da/2018new_bishi_org.png",
                "[左哼哼]" to "$BASE/43/2018new_zuohengheng_org.png",
                "[右哼哼]" to "$BASE/c1/2018new_youhengheng_org.png",
                "[亲亲]" to "$BASE/2c/2018new_qinqin_org.png",
                "[生病]" to "$BASE/3b/2018new_shengbing_org.png",
                "[抓狂]" to "$BASE/17/2018new_zhuakuang_org.png",
                "[挖鼻]" to "$BASE/9a/2018new_wabi_thumb.png",
                "[酸]" to "$BASE/b3/hot_wosuanle_org.png",
                "[举手]" to "$BASE/3f/2022_raisehand_mobile.png",
                "[心碎]" to "$BASE/6c/2018new_xinsui_org.png",
                "[月亮]" to "$BASE/d5/2018new_yueliang_org.png",
                "[太阳]" to "$BASE/cd/2018new_taiyang_org.png",
                "[微风]" to "$BASE/c7/2018new_weifeng_org.png",
                "[沙尘暴]" to "$BASE/58/201810_shachenbao_mobile.png",
                "[下雨]" to "$BASE/ea/201810_xiayu_mobile.png",
                "[蛋糕]" to "$BASE/f9/2018new_dangao_org.png",
                "[干杯]" to "$BASE/40/2018new_ganbei_org.png",
                "[礼物]" to "$BASE/0e/2018new_liwu_org.png",
                "[雪花]" to "$BASE/62/yunying2020_snowflakes_mobile.png",
                "[锦鲤]" to "$BASE/b9/hbf2019_jinli_mobile.png",
                "[收到]" to "$BASE/19/2022_get_mobile.png",
                "[笑而不语]" to "$BASE/2d/2018new_xiaoerbuyu_org.png",
                "[互粉]" to "$BASE/86/2018new_hufen02_org.png",
                "[草泥马]" to "$BASE/3b/2018new_caonima_org.png",
                "[神马]" to "$BASE/8b/201810_shenma_mobile.png",
                "[浮云]" to "$BASE/89/201810_fuyun_mobile.png",
                "[威武]" to "$BASE/14/2018new_weiwu_org.png",
                "[弱]" to "$BASE/3d/2018new_ruo_org.png",
                "[NO]" to "$BASE/1e/2018new_no_org.png",
                "[耶]" to "$BASE/29/2018new_ye_org.png",
                "[比耶]" to "$BASE/49/2023_yeahyeah_mobile.png",
                "[开学季]" to "$BASE/0a/2021_kaixueji_mobile.png",
                "[鼓掌]" to "$BASE/6e/2018new_guzhang_org.png",
                "[奥特曼]" to "$BASE/c6/2018new_aoteman_org.png",
                "[话筒]" to "$BASE/1d/201810_huatong_mobile.png",
                "[钟]" to "$BASE/8e/2018new_zhong_org.png",
                "[照相机]" to "$BASE/aa/201810_zhaoxiangji_mobile.png",
            ),
        )
    }

    private val defaultOrder: List<String> = listOf(
        "[微笑]", "[可爱]", "[太开心]", "[鼓掌]", "[嘻嘻]", "[哈哈]", "[笑cry]", "[允悲]",
        "[打脸]", "[doge]", "[二哈]", "[喵喵]", "[吃瓜]", "[跪了]", "[泪]", "[心]",
        "[赞]", "[good]", "[ok]", "[抱抱]", "[爱你]", "[思考]", "[衰]", "[怒]",
        "[偷笑]", "[鲜花]", "[蜡烛]", "[并不简单]", "[费解]", "[憧憬]", "[打call]", "[加油]",
        "[666]", "[害羞]", "[委屈]", "[汗]", "[黑线]", "[拜拜]", "[摊手]", "[疑问]",
        "[嘘]", "[坏笑]", "[阴险]", "[可怜]", "[酷]", "[吐]", "[怒骂]", "[晕]",
        "[失望]", "[白眼]", "[裂开]", "[求饶]", "[哇]", "[抱一抱]", "[色]", "[拳头]",
        "[作揖]", "[握手]", "[中国赞]", "[给力]", "[馋嘴]", "[挤眼]", "[闭嘴]", "[鄙视]",
        "[左哼哼]", "[右哼哼]", "[亲亲]", "[生病]", "[抓狂]", "[挖鼻]", "[酸]",
        "[举手]", "[心碎]", "[月亮]", "[太阳]", "[微风]", "[下雨]", "[蛋糕]", "[干杯]",
        "[礼物]", "[锦鲤]", "[收到]", "[笑而不语]", "[互粉]", "[弱]", "[NO]", "[耶]",
        "[比耶]", "[奥特曼]", "[话筒]", "[照相机]",
    )

    @Volatile
    private var syncedCategories: List<WeiboEmojiCategory> = emptyList()

    fun resolve(phrase: String): String? = map[phrase]

    fun registerEmoji(phrase: String, url: String) {
        if (phrase.isNotBlank() && url.startsWith("https://")) {
            val prev = map.put(phrase, url)
            if (prev != url) {
                _revision.update { it + 1 }
            }
        }
    }

    fun registerCategoryEntries(categories: List<WeiboEmojiCategory>) {
        if (categories.isEmpty()) return
        syncedCategories = categories
        var changed = false
        categories.forEach { cat ->
            cat.items.forEach { entry ->
                if (entry.phrase.isNotBlank() && entry.url.startsWith("https://")) {
                    if (map.put(entry.phrase, entry.url) != entry.url) {
                        changed = true
                    }
                }
            }
        }
        if (changed) {
            _revision.update { it + 1 }
        }
    }

    fun hasSyncedCatalog(): Boolean = syncedCategories.isNotEmpty()

    fun categories(): List<WeiboEmojiCategory> {
        val builtIn = WeiboEmojiCategory(
            name = "常用内置",
            items = allEntries().map { (phrase, url) ->
                WeiboEmojiEntry(phrase = phrase, url = url, category = "常用内置")
            },
        )
        return if (syncedCategories.isEmpty()) {
            listOf(builtIn)
        } else {
            val syncedPhrases = syncedCategories.flatMap { it.items }.map { it.phrase }.toHashSet()
            val extraBuiltIn = builtIn.items.filter { it.phrase !in syncedPhrases }
            if (extraBuiltIn.isNotEmpty()) {
                listOf(WeiboEmojiCategory("常用内置", extraBuiltIn)) + syncedCategories
            } else {
                syncedCategories
            }
        }
    }

    fun flattenedEntries(sourceCategories: List<WeiboEmojiCategory> = categories()): List<WeiboEmojiEntry> {
        val seen = linkedMapOf<String, WeiboEmojiEntry>()
        defaultOrder.forEach { phrase ->
            map[phrase]?.let { url ->
                seen[phrase] = WeiboEmojiEntry(phrase = phrase, url = url, category = "全部")
            }
        }
        sourceCategories.forEach { cat ->
            cat.items.forEach { entry ->
                if (!seen.containsKey(entry.phrase)) {
                    seen[entry.phrase] = entry
                }
            }
        }
        map.forEach { (phrase, url) ->
            if (!seen.containsKey(phrase)) {
                seen[phrase] = WeiboEmojiEntry(phrase = phrase, url = url, category = "全部")
            }
        }
        return seen.values.toList()
    }

    fun allEntries(): List<Pair<String, String>> {
        val ordered = defaultOrder.mapNotNull { key -> map[key]?.let { key to it } }
        val extras = map.entries
            .asSequence()
            .filter { it.key !in defaultOrder }
            .map { it.key to it.value }
            .toList()
        return ordered + extras
    }

    fun registerFromHtml(html: String) {
        if (!html.contains("<img", ignoreCase = true)) return
        var changed = false
        imgTagRegex.findAll(html).forEach { tagMatch ->
            val tag = tagMatch.value
            val altMatch = altRegex.find(tag) ?: titleRegex.find(tag) ?: return@forEach
            val alt = altMatch.groupValues[1].ifEmpty { altMatch.groupValues[2] }
            if (alt.isBlank()) return@forEach
            val srcMatch = srcRegex.find(tag) ?: return@forEach
            val rawSrc = srcMatch.groupValues[1].ifEmpty { srcMatch.groupValues[2] }
            val safeSrc = when {
                rawSrc.startsWith("//") -> "https:$rawSrc"
                rawSrc.startsWith("http://") -> "https://${rawSrc.removePrefix("http://")}"
                else -> rawSrc
            }
            if (safeSrc.startsWith("https://") && map.put(alt, safeSrc) != safeSrc) {
                changed = true
            }
        }
        if (changed) {
            _revision.update { it + 1 }
        }
    }
}

/**
 * Persists the full official Weibo emoji catalog (`catalog.json`) and downloads icon files
 * into `filesDir/emoji_cache/` so the emoji picker works offline after first sync.
 */
object WeiboEmojiCacheManager {
    private const val ROOT_DIR = "emoji_cache"
    private const val ICONS_DIR = "icons"
    private const val CATALOG_FILE = "catalog.json"

    private val json = Json { ignoreUnknownKeys = true }

    private fun rootDir(context: Context): File {
        val dir = File(context.filesDir, ROOT_DIR)
        if (!dir.exists()) dir.mkdirs()
        val nomedia = File(dir, ".nomedia")
        if (!nomedia.exists()) runCatching { nomedia.createNewFile() }
        return dir
    }

    private fun iconsDir(context: Context): File {
        val dir = File(rootDir(context), ICONS_DIR)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun iconFileForUrl(context: Context, url: String): File {
        val hash = md5Hex(url)
        val ext = url.substringBefore('?').substringAfterLast('.', "png").take(4).ifBlank { "png" }
        return File(iconsDir(context), "$hash.$ext")
    }

    fun localIconFile(context: Context, url: String): File? {
        val f = iconFileForUrl(context, url)
        return f.takeIf { it.exists() && it.length() > 0L }
    }

    fun loadCachedCatalog(context: Context): List<WeiboEmojiCategory> {
        val file = File(rootDir(context), CATALOG_FILE)
        if (!file.exists()) return emptyList()
        val loaded = runCatching {
            json.decodeFromString<List<WeiboEmojiCategory>>(file.readText())
        }.getOrDefault(emptyList())
        if (loaded.isNotEmpty()) {
            WeiboEmojiRegistry.registerCategoryEntries(loaded)
        }
        return loaded
    }

    fun countCachedIcons(context: Context, entries: List<WeiboEmojiEntry>): Int {
        return entries.count { localIconFile(context, it.url) != null }
    }

    private const val CATALOG_MAX_AGE_MS = 24L * 60L * 60L * 1000L

    suspend fun syncCatalogOnly(
        context: Context,
        networkClient: WeiboNetworkClient,
        forceRefresh: Boolean = false,
    ): Boolean = withContext(Dispatchers.IO) {
        val file = File(rootDir(context), CATALOG_FILE)
        val isFresh = file.exists() &&
            file.length() > 0L &&
            (System.currentTimeMillis() - file.lastModified()) < CATALOG_MAX_AGE_MS
        if (!forceRefresh && isFresh && WeiboEmojiRegistry.hasSyncedCatalog()) {
            return@withContext true
        }
        val remote = networkClient.fetchEmojiCatalog()
        if (remote is NetworkResult.Success && remote.data.isNotEmpty()) {
            WeiboEmojiRegistry.registerCategoryEntries(remote.data)
            runCatching {
                file.writeText(json.encodeToString(remote.data))
            }
            true
        } else {
            false
        }
    }

    suspend fun syncAndDownloadAll(
        context: Context,
        networkClient: WeiboNetworkClient,
        forceRefreshCatalog: Boolean = false,
        onProgress: (cachedCount: Int, totalCount: Int) -> Unit = { _, _ -> },
    ): List<WeiboEmojiCategory> = withContext(Dispatchers.IO) {
        var categories = if (!forceRefreshCatalog && WeiboEmojiRegistry.hasSyncedCatalog()) {
            WeiboEmojiRegistry.categories()
        } else {
            emptyList()
        }
        if (categories.isEmpty() || forceRefreshCatalog) {
            val remote = networkClient.fetchEmojiCatalog()
            if (remote is NetworkResult.Success && remote.data.isNotEmpty()) {
                WeiboEmojiRegistry.registerCategoryEntries(remote.data)
                runCatching {
                    File(rootDir(context), CATALOG_FILE).writeText(json.encodeToString(remote.data))
                }
                categories = WeiboEmojiRegistry.categories()
            } else {
                loadCachedCatalog(context)
                categories = WeiboEmojiRegistry.categories()
            }
        }

        val allEntries = categories.flatMap { it.items }.distinctBy { it.url }
        val total = allEntries.size
        var cachedCount = countCachedIcons(context, allEntries)
        onProgress(cachedCount, total)

        val missing = allEntries.filter { localIconFile(context, it.url) == null }
        if (missing.isEmpty()) return@withContext categories

        val semaphore = Semaphore(4)
        coroutineScope {
            missing.map { entry ->
                async {
                    semaphore.withPermit {
                        val dest = iconFileForUrl(context, entry.url)
                        if (!dest.exists() || dest.length() == 0L) {
                            runCatching {
                                val req = Request.Builder().url(entry.url).get().build()
                                networkClient.imageOkHttpClient.newCall(req).execute().use { resp ->
                                    if (resp.isSuccessful) {
                                        val bytes = resp.body?.bytes()
                                        if (bytes != null && bytes.isNotEmpty()) {
                                            dest.writeBytes(bytes)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }.awaitAll()
        }

        cachedCount = countCachedIcons(context, allEntries)
        onProgress(cachedCount, total)
        categories
    }

    private fun md5Hex(input: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
