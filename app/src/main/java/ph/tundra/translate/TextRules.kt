package ph.tundra.translate

import java.math.BigDecimal

/** Plain rectangle, so this file can be unit tested without Android. */
data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val width get() = right - left
    val height get() = bottom - top
    fun union(o: Box) = Box(minOf(left, o.left), minOf(top, o.top), maxOf(right, o.right), maxOf(bottom, o.bottom))
}

data class Line(val text: String, val box: Box)

/** One piece of text to translate. lineHeight is the height of a single line in it. */
data class Piece(val text: String, val box: Box, val lineHeight: Int)

object TextRules {
    private val glossary = mapOf(
        // Buying
        "拼单" to "Group buy", "发起拼单" to "Start group buy", "去拼单" to "Join group",
        "单独购买" to "Buy alone", "立即购买" to "Buy now", "加入购物车" to "Add to cart",
        "购物车" to "Cart", "立即支付" to "Pay now", "确认收货" to "Confirm received",
        "免拼" to "No group needed", "确定" to "OK", "取消" to "Cancel",
        // Price and shipping
        "包邮" to "Free shipping", "退货包运费" to "Free returns", "百亿补贴" to "Big subsidy",
        "优惠券" to "Coupon", "领券" to "Get coupon", "券后" to "After coupon", "秒杀" to "Flash sale",
        "限时秒杀" to "Flash sale", "现货" to "In stock", "补贴" to "Subsidy", "运费" to "Shipping fee",
        "全场包邮" to "All free shipping", "假一赔十" to "10x refund if fake",
        // Product options
        "规格" to "Options", "颜色" to "Color", "尺码" to "Size", "数量" to "Quantity",
        "均码" to "One size", "型号" to "Model", "材质" to "Material", "电压" to "Voltage",
        "红" to "Red", "黑" to "Black", "白" to "White", "蓝" to "Blue", "绿" to "Green",
        "黄" to "Yellow", "灰" to "Gray", "粉" to "Pink", "紫" to "Purple", "棕" to "Brown",
        "大" to "Large", "中" to "Medium", "小" to "Small",
        // Navigation
        "首页" to "Home", "搜索" to "Search", "聊天" to "Chat", "个人中心" to "Me", "客服" to "Support",
        "店铺" to "Shop", "进店" to "Visit shop", "收藏" to "Save", "分享" to "Share",
        "分类" to "Categories", "推荐" to "For you", "全部" to "All", "更多" to "More",
        "评价" to "Reviews", "商品评价" to "Reviews", "商品详情" to "Product details",
        "综合" to "Best match", "销量" to "Sales", "价格" to "Price", "筛选" to "Filter",
        // Orders
        "我的订单" to "My orders", "待付款" to "To pay", "待分享" to "To share", "待发货" to "To ship",
        "待收货" to "To receive", "待评价" to "To review", "退款/售后" to "Refund/Support",
        "查看物流" to "Track", "收货地址" to "Address",
    )

    private val sold = Regex("^([^\u4e00-\u9fff]*)(?:已拼|已售|总售|全店总售)([0-9.]+)(万?)(\\+?)件?$")

    fun isHan(c: Char) = c in '\u4e00'..'\u9fff' || c in '\u3400'..'\u4dbf'

    private fun clean(s: String) = s.replace(Regex("\\s+"), "")

    /** A fixed translation for common shop words, or null when the translator should do it. */
    fun known(raw: String): String? {
        val s = clean(raw)
        glossary[s]?.let { return it }
        val m = sold.find(s) ?: return null
        val price = m.groupValues[1].let { if (it.isEmpty()) "" else "$it  " }
        val number = m.groupValues[2].toBigDecimalOrNull() ?: return null
        val total = if (m.groupValues[3].isEmpty()) number else number * BigDecimal(10000)
        return price + "%,d".format(java.util.Locale.US, total.toBigInteger()) + m.groupValues[4] + " sold"
    }

    /** Single characters are often icons that were misread, so they need a glossary entry. */
    fun worthTranslating(s: String): Boolean {
        val han = s.count(::isHan)
        return han >= 2 || (han == 1 && known(s) != null)
    }

    /**
     * The camera-style reader can mistake one character for another. When the app itself
     * exposes nearly the same text at the same place, that exact text is used instead.
     */
    fun correct(p: Piece, exact: List<Line>): Piece {
        val x = (p.box.left + p.box.right) / 2
        val y = (p.box.top + p.box.bottom) / 2
        val seen = clean(p.text)
        val match = exact.filter { x in it.box.left..it.box.right && y in it.box.top..it.box.bottom }
            .map { clean(it.text) }
            .filter { it.length in (seen.length * 0.75).toInt()..(seen.length * 1.34).toInt() + 1 }
            .map { it to overlap(seen, it) }
            .filter { it.second >= 0.6 }
            .maxByOrNull { it.second } ?: return p
        return p.copy(text = match.first)
    }

    private fun overlap(a: String, b: String): Double {
        val left = b.toMutableList()
        return a.count { left.remove(it) }.toDouble() / maxOf(a.length, b.length, 1)
    }

    /** Joins the lines of a wrapped sentence, but keeps separate labels separate. */
    fun group(lines: List<Line>): List<Piece> {
        if (lines.isEmpty()) return emptyList()
        val blockRight = lines.maxOf { it.box.right }
        val out = mutableListOf<Piece>()
        var last: Box? = null
        for (l in lines) {
            val h = l.box.height.coerceAtLeast(1)
            val p = last
            val wrapped = p != null &&
                h.toFloat() / p.height.coerceAtLeast(1) in 0.75f..1.34f &&
                kotlin.math.abs(l.box.left - p.left) < h &&
                l.box.top - p.bottom < h * 0.9f && l.box.top > p.top + p.height / 2 &&
                p.right >= blockRight - h * 1.5f &&
                p.width > h * 5
            if (wrapped) {
                val prev = out.removeAt(out.lastIndex)
                out += Piece(prev.text + l.text, prev.box.union(l.box), prev.lineHeight)
            } else {
                out += Piece(l.text, l.box, h)
            }
            last = l.box
        }
        return out.filter { worthTranslating(it.text) }
    }
}
