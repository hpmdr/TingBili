package cn.debubu.tingbili.core.data.model

/** 行内扫光样式：经典=暗底粉扫；亮扫=整行主题色打底、亮/深层揭示。 */
enum class SweepStyle {
    CLASSIC,
    BRIGHT,
    ;

    companion object {
        fun fromKey(key: String?): SweepStyle = entries.firstOrNull { it.name == key } ?: CLASSIC
    }
}
