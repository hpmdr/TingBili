package cn.debubu.tingbili.feature.mine

/**
 * 首页推荐词页离开时的丢弃判定（L-06）：纯函数，只消费草稿/已保存/输入框三份状态。
 *
 * dirty 口径：草稿与已保存不同（与顶栏保存按钮 canSave 的 draft≠saved 部分同源），
 * 或输入框有尚未点「添加」的词（keywordInput 非空白）。未保存不落库属预期，
 * dirty 时离开必须先经丢弃确认，确认才退出、取消保留草稿与输入。
 */
internal fun isHomeKeywordsDirty(
    draft: List<String>,
    saved: List<String>,
    keywordInput: String,
): Boolean = draft != saved || keywordInput.isNotBlank()

/** 离开推荐词页的决策：无改动直接退出；有未保存修改先弹丢弃确认。 */
internal enum class HomeKeywordsExitDecision { ExitNow, ConfirmDiscard }

/** 由 dirty 派生退出决策（顶栏箭头 / 系统返回 / 双栏切分类共用同一判定）。 */
internal fun resolveHomeKeywordsExitDecision(dirty: Boolean): HomeKeywordsExitDecision =
    if (dirty) HomeKeywordsExitDecision.ConfirmDiscard else HomeKeywordsExitDecision.ExitNow

/**
 * 丢弃确认待执行的离开目标（L-06 审查 P1 泛化）：页内顶栏/系统返回为 [Back]，
 * 壳层左栏切分类、登录与 B 站目的地为 [LeftDestination]（设置分类亦包在其中，
 * 统一走 [MineLeftDestination] 单一表达，避免 Section 与左栏目的地两套并行类型）；
 * 导航轨/底栏页签为 [Tab]（L-06 剩余绕过：页签 PopToTabs/NavigateTabs 同样销毁本条目，
 * 与左栏同一确认框、同一先丢弃后执行顺序，执行体见 app 壳轨签切换）。
 * 公开可见性供 app 壳层设置同一份 VM 待确认状态（feature 互不依赖、壳层在 app）。
 */
sealed interface HomeKeywordsDiscardTarget {
    /** 普通返回（顶栏箭头 / 系统返回 / 双栏子页头回父级之外的 popBackStack）。 */
    data object Back : HomeKeywordsDiscardTarget

    /** 左栏主级目的地（分类 / 本地缓存 / B 站三列表 / 登录），由常驻壳发出。 */
    data class LeftDestination(val destination: MineLeftDestination) : HomeKeywordsDiscardTarget

    /** 轨/底栏页签（pager 页号）：确认后先 pop 回 MainTabs 再切页（两步语义不可只做一半）。 */
    data class Tab(val page: Int) : HomeKeywordsDiscardTarget
}
