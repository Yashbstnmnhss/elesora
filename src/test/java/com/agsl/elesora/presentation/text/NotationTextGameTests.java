package com.agsl.elesora.presentation.text;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.notation.NotationCanonical;
import com.agsl.elesora.notation.NotationParser;
import com.agsl.elesora.notation.Token;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

@GameTestHolder(Elesora.MODID)
@PrefixGameTestTemplate(false)
public final class NotationTextGameTests {
    @GameTest(template = "empty", timeoutTicks = 20)
    public static void inlineRenderKeepsTokenOrderAndStyles(GameTestHelper helper) {
        String text = "v1=v3 -> v1-v3.> (T:400) (cat)";
        List<Token> tokens = NotationParser.parse(text).tokens();
        Component rendered = NotationText.render(tokens);
        helper.assertTrue(NotationCanonical.of(tokens).equals(rendered.getString()),
                "rendered text must equal canonical text, got " + rendered.getString());
        helper.assertTrue(tokens.size() == rendered.getSiblings().size(),
                "one span per token, got " + rendered.getSiblings().size());
        Component atom = rendered.getSiblings().getFirst();
        helper.assertTrue(atom.getStyle().getHoverEvent() != null, "atom must carry a hover readout");
        ClickEvent click = atom.getStyle().getClickEvent();
        helper.assertTrue(click != null, "atom must be clickable");
        helper.assertTrue(click.getAction() == ClickEvent.Action.COPY_TO_CLIPBOARD,
                "click must copy the canonical text");
        helper.assertTrue(NotationCanonical.of(tokens).equals(click.getValue()),
                "clipboard payload must be canonical ascii");
        helper.assertTrue(rendered.getSiblings().get(1).getStyle().isBold(), "bond must be bold");
        helper.assertTrue(rendered.getSiblings().getLast().getStyle().isItalic(),
                "condition must be italic");
        helper.succeed();
    }
}
