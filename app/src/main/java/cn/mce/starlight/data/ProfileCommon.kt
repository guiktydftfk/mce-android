package cn.mce.starlight.data

import org.jsoup.nodes.Document

/**
 * 个人资料页的公共字段解析（v0.3.3 批 6 收敛）。
 *
 * `ProfileClient`（自己资料页）与 `UserProfileClient`（他人空间）原本各抄了一份
 * 「标题里的昵称 / 用户组 / 统计数字 / 资料字段」解析逻辑，现统一到这里。
 */
object ProfileCommon {
    private val usernameTitleRegex = Regex("""^(.{1,24}?)的个人资料""")
    private val groupRegex = Regex("""用户组[:：]?\s*([^\s|]{1,20})""")
    /** v0.4.1：用户等级（网页端资料页「用户等级 / 等级: Lv.x」）；与用户组分开解析，两者互不覆盖 */
    private val levelRegex = Regex("""(?:用户)?等级[:：]?\s*([^\s|]{1,24})""")
    private val lvRegex = Regex("""Lv\.?\s*\d+""", RegexOption.IGNORE_CASE)
    private val labelNumberCache = mutableMapOf<String, Regex>()
    private val labelTextCache = mutableMapOf<String, Regex>()

    private fun labelNumberRegex(label: String): Regex = synchronized(labelNumberCache) {
        labelNumberCache.getOrPut(label) { Regex("""$label\s*[:：]?\s*(\d+)""") }
    }

    private fun labelTextRegex(label: String): Regex = synchronized(labelTextCache) {
        labelTextCache.getOrPut(label) { Regex("""$label\s*[:：]?\s*([^\s|]{1,24})""") }
    }

    /** 昵称：优先「X的个人资料」标题，其次页面主标题 */
    fun username(doc: Document): String? =
        usernameTitleRegex.find(doc.title())?.groupValues?.get(1)?.trim()
            ?: doc.selectFirst("h1, h2, .user_name, .xs2")?.text()?.trim()
                ?.takeIf { it.length in 1..24 }

    /** 用户组：「用户组：Lv.4」或样式类 */
    fun group(doc: Document, text: String): String? =
        // 实测：资料页头部 <div class="usernames"><i>用户组</i><i>Lv.4</i>，按「非 Lv 的那一个 i」取完整用户组（不再被空格截断）
        doc.select("div.usernames i, .usernames i").map { it.text().trim() }
            .firstOrNull { it.isNotBlank() && !it.matches(lvRegex) }
            ?: doc.selectFirst(".grouptitle, .xw1")?.text()?.trim()
            ?: groupRegex.find(text)?.groupValues?.get(1)

    /** v0.4.1：用户等级（Lv.x / 星星等级等；与用户组分开解析，两者互不覆盖） */
    fun level(doc: Document, text: String): String? {
        // 实测资料页结构：<div class="usernames"><span>昵称</span><i>用户组</i><i>Lv.4</i></div>
        doc.select("div.usernames i, .usernames i").map { it.text().trim() }
            .firstOrNull { it.matches(lvRegex) || it.startsWith("Lv", ignoreCase = true) }
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }
        levelRegex.find(text)?.groupValues?.get(1)?.trim()
            ?.takeIf { it.isNotBlank() && it.length <= 24 }
            ?.let { return it }
        return doc.selectFirst(".user_level, .level")?.text()?.trim()
            ?.takeIf { it.isNotBlank() && it.length <= 24 }
    }

    /**
     * 管理身份（v0.3.10）：论坛里的「管理员 / 超级版主 / 版主」。
     *
     * 只看用户组字段与身份徽标元素（`.grouptitle/.xw1/.userstatus/i.mod` 等），
     * **不**在整页文本里找关键词 —— 否则帖子里出现「版主」二字就会把人误判成版主。
     * 普通用户返回 null，界面保持原样。
     */
    fun staffTitle(doc: Document, text: String): String? {
        val group = group(doc, text)
        val badges = doc.select("i.mod, em.mod, span.mod, .grouptitle, .xw1, .userstatus, .user_group")
            .map { it.text().trim() }
            .filter { it.isNotBlank() }
        val hay = (listOfNotNull(group) + badges).joinToString(" ")
        // 「超级版主」要在「版主」之前判断，否则会被子串先命中
        return STAFF_TOKENS.firstOrNull { hay.contains(it) }
    }

    private val STAFF_TOKENS = listOf("\u7ba1\u7406\u5458", "\u8d85\u7ea7\u7248\u4e3b", "\u7248\u4e3b")

    /**
     * v0.4.1：从资料页的 `ul.user_box` 结构化字段取值。
     * 实测结构：<li><span>QQ号</span><p>3065537005</p></li>
     * （旧的整页正则按 "QQ" 匹配会截到「号」字，导致 QQ/微信显示成「号」）
     */
    fun boxKv(doc: org.jsoup.nodes.Document): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        doc.select("ul.user_box li, .user_box li").forEach { li ->
            val label = (li.selectFirst("span") ?: li.selectFirst("b") ?: li.selectFirst("em"))
                ?.text()?.trim()
            val value = (li.selectFirst("p") ?: li.selectFirst("a"))?.text()?.trim()
            if (!label.isNullOrBlank() && !value.isNullOrBlank() &&
                label.length <= 10 && value.length <= 64
            ) {
                out.putIfAbsent(label, value)
            }
        }
        return out
    }

    /** v0.4.1：资料字段优先按 `ul.user_box` 结构化解析，取不到再退回整页正则 */
    fun fieldsFromBox(doc: org.jsoup.nodes.Document, text: String, labels: List<String>): Map<String, String> {
        val box = boxKv(doc)
        val fallback = fields(text, labels)
        val out = LinkedHashMap<String, String>()
        labels.forEach { label ->
            val hit = box.entries.firstOrNull { (k, _) ->
                k == label || k == label + "号" || k + "号" == label
            }?.value
            val value = hit ?: fallback[label]
            if (!value.isNullOrBlank()) out[label] = value
        }
        return out
    }

    /** v0.4.1：站点字段「积分」对外显示为「星光值」（解析/提交仍用原字段） */
    fun displayStatName(name: String): String = when (name) {
        "积分" -> "星光值"
        else -> name
    }

    /**
     * v0.4.14：从「积分记录」表汇总某天正数入账。
     * 行结构：[操作, 积分变更(如「社区值 +2」), 详情, 变更时间(2026-12-21 09:09)]。
     * 返回 null 表示页面上没有可识别的记录行（解析失败 → 调用方退回本地快照）；当天没有入账返回 0。
     */
    fun creditTodayGain(doc: Document, today: String): Int? {
        val rows = doc.select("tr").map { tr ->
            tr.select("td").map { cell -> cell.text().trim() }
        }.filter { cells ->
            cells.size >= 4 && Regex("""^\d{4}-\d{2}-\d{2}""").containsMatchIn(cells[3])
        }
        if (rows.isEmpty()) return null
        var gain = 0
        rows.forEach { cells ->
            if (!cells[3].startsWith(today)) return@forEach
            Regex("""([+\-])\s*(\d+)""").find(cells[1])?.let { m ->
                if (m.groupValues[1] == "+") gain += m.groupValues[2].toIntOrNull() ?: 0
            }
        }
        return gain
    }

    /** 统计数字（主题 / 回帖 / 积分…） */
    fun stats(text: String, labels: List<String>): Map<String, String> {
        val result = mutableMapOf<String, String>()
        labels.forEach { label ->
            labelNumberRegex(label).find(text)?.groupValues?.get(1)?.let { result[label] = it }
        }
        return result
    }

    /** 资料字段（姓名 / 学校 / 生日…，值取标签后到下一个分隔符之间的文本） */
    fun fields(text: String, labels: List<String>): Map<String, String> {
        val result = mutableMapOf<String, String>()
        labels.forEach { label ->
            labelTextRegex(label).find(text)?.groupValues?.get(1)?.trim()
                ?.let { if (it.isNotBlank()) result[label] = it }
        }
        return result
    }

    /**
     * v0.4.7：结构化解析统计数字（主题/回帖/积分…）。
     * 旧实现用整页正则找「积分 数字」，页面上任意一处「积分 1」都会被先命中
     * （用户反馈：网页 13661，App 显示 1）。现在只认「元素文本以标签开头」的节点，
     * 并支持 1.3万 / 1,234 这类格式。
     */
    fun statsFromDoc(doc: org.jsoup.nodes.Document, labels: List<String>): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        val els = doc.select("li, span, em, p, b, dd, a, td")
        labels.forEach { label ->
            // 收集所有「标签+数字」候选，取最大（真实统计值通常最大；避免被页面里
            // 其它「积分 1」之类的小数字先命中）
            val values = els.asSequence()
                .map { it.text().trim() }
                .filter { it.startsWith(label) && it.length <= label.length + 24 }
                .mapNotNull { numberAfterLabel(it, label) }
                .toList()
            values.maxByOrNull { it.toLongOrNull() ?: -1L }?.let { out[label] = it }
        }
        return out
    }

    /** 从「积分 13661」这类文本里取数字（支持千分位与 万/千 单位） */
    fun numberAfterLabel(text: String, label: String): String? {
        if (!text.startsWith(label)) return null
        val rest = text.substring(label.length).trim().trimStart(':', '：', ' ')
        if (rest.isEmpty()) return null
        val m = Regex("""^([\d,]+(?:\.\d+)?)\s*([万千wWkK]?)""").find(rest) ?: return null
        val num = m.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
        val mult = when (m.groupValues[2]) {
            "万", "w", "W" -> 10000.0
            "千", "k", "K" -> 1000.0
            else -> 1.0
        }
        return (num * mult).toLong().toString()
    }
}