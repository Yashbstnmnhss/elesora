package com.agsl.elesora.presentation.text;

import com.agsl.elesora.Elesora;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class TextComponentGameTests {
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void styledFormulaKeepsSymbolsAndClipboardPayload(GameTestHelper helper) {
        Component text = SubstanceText.formula("Q3", List.of(
                new ElementShare("Ab", 2, 0x112233, 2.0 / 3.0, true),
                new ElementShare("Cd", 1, 0x445566, 1.0 / 3.0, true)), 0xFFFFFF);

        helper.assertTrue("Ab₂Cd".equals(text.getString()),
                "formula should use element symbols and unicode subscripts, got " + text.getString());
        ClickEvent click = text.getStyle().getClickEvent();
        helper.assertTrue(click != null, "formula should be clickable");
        helper.assertTrue(click.getAction() == ClickEvent.Action.COPY_TO_CLIPBOARD,
                "click action should copy to clipboard");
        helper.assertTrue("Ab2Cd".equals(click.getValue()),
                "clipboard payload should be plain ascii, got " + click.getValue());
        helper.assertTrue(text.getSiblings().size() == 3,
                "two symbols plus one subscript should be present");
        helper.assertTrue(text.getSiblings().getFirst().getStyle().getHoverEvent() != null,
                "element symbol should carry a hover readout");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void unknownCompositionFallsBackWithoutFakeSymbols(GameTestHelper helper) {
        Component text = SubstanceText.formula("Q3", List.of(
                new ElementShare("?", 3, 0xAAAAAA, 1.0, false)), 0xFFFFFF);

        helper.assertTrue("Q3".equals(text.getString()),
                "unknown elements should keep the server formula, got " + text.getString());
        helper.assertTrue("?".equals(SubstanceText.unknown().getString()),
                "unknown marker should be a question mark");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 20)
    public static void partiallyKnownCompositionShowsUnknownAsOneGreyQuestionMark(
            GameTestHelper helper) {
        Component text = SubstanceText.formula("Ab?2", List.of(
                new ElementShare("Ab", 1, 0x112233, 0.5, true),
                new ElementShare("?", 2, 0xAAAAAA, 0.5, false)), 0xFFFFFF);

        helper.assertTrue("Ab?".equals(text.getString()),
                "unknown element must not be embedded as ?2 in the symbol, got "
                        + text.getString());
        helper.assertTrue(text.getSiblings().size() == 2,
                "one symbol plus one unknown marker should be present");
        helper.succeed();
    }
}
