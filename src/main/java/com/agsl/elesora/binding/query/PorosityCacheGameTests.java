package com.agsl.elesora.binding.query;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.PorosityRules;
import com.agsl.elesora.substance.element.ElementTableHolder;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class PorosityCacheGameTests {
    private PorosityCacheGameTests() {
    }

    @GameTest(template = "empty", timeoutTicks = 80)
    public static void porosityCachePartitionsByInputRevisions(GameTestHelper helper) {
        BlockState state = Blocks.STONE.defaultBlockState();
        Porosity.clear();
        try {
            double first = Porosity.of(state);
            if (Porosity.cachedEntries() != 1) {
                helper.fail("first porosity query did not fill one cache entry");
                return;
            }
            double again = Porosity.of(state);
            if (again != first || Porosity.cachedEntries() != 1) {
                helper.fail("identical input did not hit the porosity cache");
                return;
            }

            ElementTableHolder.set(ElementTableHolder.get());
            Porosity.of(state);
            if (Porosity.cachedEntries() != 2) {
                helper.fail("element table revision did not partition the porosity cache");
                return;
            }

            PorosityRules.Holder.set(PorosityRules.Holder.get());
            Porosity.of(state);
            if (Porosity.cachedEntries() != 3) {
                helper.fail("rules revision did not partition the porosity cache");
                return;
            }

            Porosity.clear();
            if (Porosity.cachedEntries() != 0) {
                helper.fail("porosity cache was not cleared");
                return;
            }
        } finally {
            Porosity.clear();
        }
        helper.succeed();
    }
}
