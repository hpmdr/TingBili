# 一期验收：横竖屏自适应（2026-12-23）

## 改了什么

| 文件 | 改动 |
|---|---|
| `app/src/main/AndroidManifest.xml` | 删除 `screenOrientation="portrait"` 方向锁 |
| `app/.../navigation/WindowLayout.kt`（新） | 尺寸类单点决策：<600dp 底栏，≥600dp 收起导航轨 80dp |
| `app/.../MainActivity.kt`、`navigation/MainTabsScaffold.kt` | 改用上述单点结果，删除两处重复计算 |
| `core/ui/.../component/AdaptiveContentWidth.kt`（新） | `centeredContentWidth()`：居中限宽 840dp |
| `feature/favorites/FavoritesScreen.kt` | 收藏列表限宽 840dp |
| `feature/history/HistoryScreen.kt` | 历史列表限宽 840dp |
| `feature/home/HomeScreen.kt` | 搜索框、搜索建议区限宽 840dp（网格 Adaptive 未动） |
| `docs/CONVENTIONS.md` | 同步约定 |

未改：播放页、二级页（设置/B站收藏/详情等）、手机竖屏布局。

## 验收方法

两台设备各测一遍（平板装 vc36 包、手机装 vc1 包，当前已装好）：打开 App → 逐项核对下表 → 旋转设备重复。

## 验收清单

### 手机

- [ ] 竖屏：底部导航栏，与改动前一致；首页 2 列网格
- [ ] 横屏：左侧收起轨 80dp（图标上、文字下）；首页变 4 列；搜索框不拉满（随可用宽）
- [ ] 横屏进收藏/历史：导航轨形态不变，列表占满内容区

### 平板

- [ ] 竖屏：左侧收起轨；首页 4 列；收藏/历史列表全宽
- [ ] 横屏：左侧仍为收起轨 80dp（不是 220dp 宽轨）；首页 6 列；搜索框居中、不拉满
- [ ] 横屏收藏/历史：列表居中限宽 840dp，两侧留白；迷你条在右下角
- [ ] 横竖屏切换：当前 Tab、滚动位置不丢；播放中切换不中断

### 通过标准

以上全勾 = 通过。任一设备横屏出现黑边、拉伸变形、Tab 丢失、滚动复位 = 不通过，记录设备+页面+方向后反馈。

## 已知未覆盖（二期）

播放页双窗格、二级页横屏限宽、折叠屏铰链避让——不在本期验收内。
