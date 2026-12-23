package ph.tundra.demoshop

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** A made-up Chinese shop page. Used only to test the translator on an emulator. */
class ShopActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val d = resources.displayMetrics.density
        val page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.WHITE) }
        fun row(s: String, size: Float, fg: Int = Color.BLACK, bg: Int = Color.WHITE) = page.addView(TextView(this).apply {
            text = s; textSize = size; setTextColor(fg); setBackgroundColor(bg)
            val p = (14 * d).toInt(); setPadding(p, p, p, p)
        })
        row("春季大促销 全场包邮", 24f, Color.WHITE, Color.rgb(200, 40, 40))
        repeat(4) {
            row("夏季新款纯棉短袖男士宽松圆领上衣透气吸汗运动休闲", 19f)
            row("¥25.80   已拼10万+件", 17f, Color.rgb(200, 40, 40))
            row("退货包运费", 14f, Color.DKGRAY, Color.rgb(240, 240, 240))
            row("不锈钢保温杯大容量便携水杯", 19f)
            row("颜色", 16f)
            row("请选择尺码和数量", 16f)
            row("发起拼单", 20f, Color.WHITE, Color.rgb(190, 30, 60))
        }
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(page) })
    }
}
