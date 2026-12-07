package dev.sylvyespvphud;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.screens.Screen;

/** Survival's item lists use the same selector as other item-based modules. */
final class SurvivalItemEditor extends ItemSelectorScreen {
    SurvivalItemEditor(Screen parent, String title, List<SurvivalItemRule> selected,
                       List<SurvivalItemRule> defaults, Consumer<List<SurvivalItemRule>> apply) {
        super(parent, title, selected, defaults, apply);
    }
}
