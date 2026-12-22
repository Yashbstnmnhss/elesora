# 普通模型任务：NEXT/V02 食物/药水/烟花图标改为原版物品渲染（2026-12-22）

状态：已修改，待运行验证（按 `docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 当前暂停测试/游戏，仅运行了允许的编译）。基线 `HEAD fa1ba40` 隔离 worktree。

## 任务来源

`docs/ORDINARY-MODEL-DETAILS.md:5` 明确说明：用户后来要求食物、药水和烟花的图标直接渲染原版物品；旧 `blit` 静态贴图方案仅为历史记录。`docs/ORDINARY-MODEL-NEXT-HANDOFF.md` 的 `NEXT/V02` 要求修一个确定错误的食物/药水/烟花图标接线。

## 发现与实际代码

- `DomainBadge` 已保存每行对应的实际 `ItemStack icon`（`DomainTooltips.of` 对食物、药水、实际烟花行传入 `stack`）。
- `ClientDomainBadge.renderImage` 之前忽略 `badge.icon()`，按 `Kind` 用 `graphics.blit` 绘制三张固定贴图：`textures/gui/tooltip/food.png`、`drink.png`、`firework.png`，属于旧静态贴图方案，且 `MATERIAL` 行没有图标。

## 修改

`src/main/java/com/agsl/elesora/presentation/client/ClientDomainBadge.java`：

- 移除 `Elesora`、`ResourceLocation` 导入及 `FOOD`/`POTION`/`FIREWORK` 固定纹理常量；
- `renderImage` 在 `!badge.icon().isEmpty()` 时改为 `graphics.renderItem(badge.icon(), x, y)`；
- 保留 `getHeight`/`getWidth`/两行截断布局与 `TEXT_OFFSET`；不调用 `renderItemDecorations`，避免把整栈数量/耐久装饰写进图标徽章。
- `DomainBadge.Kind` 仍保留用于数据契约，未删除生产字段或旧资源文件。

## 验证证据（仅静态/编译）

```
.\gradlew.bat compileJava --console=plain
EXIT=0
BUILD SUCCESSFUL in 8s
```

- 静态检索确认 `src/main/java` 不再有 `textures/gui/tooltip` 的运行时引用（仅资源文件留作历史/兼容，未删除）。
- 按新交接要求未运行单元测试、GameTest、smoke 或客户端画面；普通物品/实例物品/窄屏/资源包覆盖及真实渲染效果仍待用户授权后人工观察。

## 未覆盖与风险

- 未进行客户端实机验证，无法断言物品模型渲染在 tooltip 裁剪/缩放/多行情况下完全符合视觉要求。
- 旧 `textures/gui/tooltip/*.png` 资源仍在仓库，未擅自删除以保留兼容；后续可由维护者确认是否清理。
- 食物/药水/烟花行的实例数据仍来自 `DomainTooltips` 当前逻辑；本次只改图标渲染，不经由颜色/图标反推物质身份。
