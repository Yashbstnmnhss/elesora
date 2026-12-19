# H09 审计：Form 资源族的完整引用图

状态：已完成（只读交叉审计）。基线 `0a83ca8`。未删除任何资源。
方法：对比 `rules/forms.json` 的 form id、两个生成脚本、`assets/elesora` 的模型/贴图/blockstate、测试列表、运行期动态 ID 与旧档语义。

## 四组对比结果

| 检查 | 结果 |
|---|---|
| forms.json 的 id 总数 | 22（9 个 `placement:item` + 13 个 `placement:block`） |
| 缺 item model | 无 |
| block form 缺 blockstate | 无 |
| 缺独立贴图的 form | 6 个：`fence`/`fence_gate`/`pillar`/`slab`/`stairs`/`wall` |
| forms.json id 不在测试列表 | 无（`FormAssetReferenceTest.ITEM_FORMS/BLOCK_FORMS` 与词表一致） |
| 生成脚本孤儿 form | 无 |

## 解释“缺独立贴图”

这 6 个 block form **按设计复用**其他贴图，不是缺口：
- `generate_form_models.py` 中 `fence`/`fence_gate`/`slab`/`stairs`/`wall` 的 `texture` 映射都指向 `form_block`（`:9,10,15,16,26,35,45`）；`pillar` 指向 `form_pillar_side`/`form_pillar_top`（`:100`）。
- `FormAssetReferenceTest.blockModelsReferenceTexturesAndAreTintable`（`:51-75`）已断言模型内 `elesora:` 贴图引用存在且可 tint；因此复用路径被测试覆盖。

首次脚本报“fence/wall 不在生成器”是正则误报：它们在生成脚本中是字典键（`generate_form_models.py:18,28`），不是 `form_xxx` 字符串。

## 动态 ID 与旧档

- 运行期动态 ID：`FormLabel`/`FormNames` 用 `"elesora.form." + formId.getPath()` 拼语言 key（`:20,25`/`:13,25`）；`BindingTooltip` 用 `"elesora.phase." + phase.name().toLowerCase()`。这些家族的语言 key 已在 H15（`LanguageKeyParityTest`）验证 en/zh 两语齐全。
- 模型路径动态拼接：`FormAssetReferenceTest.collectModels` 与生成脚本共同覆盖 `elesora:block/<name>` 引用。
- 旧档语义：form id 由**注册对象**持有（`FormBlockItem.formId` 是 final 字段，`FormBlockItem.java:12-26`；`FormBlockBehavior.name(formId)`），不是玩家/世界 NBT 里的自由字符串。动态数据组件 `ElesoraComponents.COMPOSITION` 只存 `CompositionData`（元素计数）。因此删除 form 资源会失去该形态的显示，但不改变已存物质的身份与组成；`forms.json` 的 `when` 谓词在 binding 编译期把物品/标签投影到 form。

## 不确定引用（不足以证明可删）

- 外部 datapack 可用 `when` 谓词把新物品投影到已有 form，或覆盖 `forms.json`；文本搜索无法证明某 form 在其他包中未被引用。
- `forms.json` 无 schema/version 字段，旧档不携带 form 版本，删除后无法从存档判断是否曾被使用。

## 结论

Form 资源族在仓库内引用完整：词表 → 生成脚本 → 模型/blockstate → 贴图 → 测试 → 动态语言 key 全部对齐，无孤儿、无缺失。任何删除都仍需确认外部 datapack/玩家资源依赖。
