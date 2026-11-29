package betterquesting.client.gui2;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.Language;

import betterquesting.api.storage.BQ_Settings;
import betterquesting.api2.client.gui.GuiScreenCanvas;
import betterquesting.api2.client.gui.controls.PanelButton;
import betterquesting.api2.client.gui.misc.GuiAlign;
import betterquesting.api2.client.gui.misc.GuiPadding;
import betterquesting.api2.client.gui.misc.GuiRectangle;
import betterquesting.api2.client.gui.misc.GuiTransform;
import betterquesting.api2.client.gui.panels.CanvasTextured;
import betterquesting.api2.client.gui.panels.bars.PanelVScrollBar;
import betterquesting.api2.client.gui.panels.content.PanelTextBox;
import betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import betterquesting.api2.client.gui.themes.presets.PresetColor;
import betterquesting.api2.client.gui.themes.presets.PresetTexture;
import betterquesting.api2.utils.QuestLanguage;
import betterquesting.api2.utils.QuestTranslation;
import betterquesting.handlers.ConfigHandler;

public class GuiQuestLanguage extends GuiScreenCanvas {

    private static final int ROW_HEIGHT = 20;

    public GuiQuestLanguage(GuiScreen parent) {
        super(parent);
    }

    @Override
    public void initPanel() {
        super.initPanel();

        CanvasTextured background = new CanvasTextured(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        addPanel(background);

        background.addPanel(
            new PanelTextBox(
                new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(16, 8, 16, -24), 0),
                QuestTranslation.translate("betterquesting.gui.language")).setAlignment(1)
                    .setColor(PresetColor.TEXT_HEADER.getColor()));

        CanvasScrolling languages = new CanvasScrolling(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(16, 28, 26, 32), 0));
        background.addPanel(languages);
        PanelVScrollBar scroll = new PanelVScrollBar(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(-24, 28, 16, 32), 0));
        background.addPanel(scroll);
        languages.setScrollDriverY(scroll);

        addLanguage(languages, 0, "", QuestTranslation.translate("betterquesting.gui.language.minecraft"));
        int row = 1;
        for (Language language : mc.getLanguageManager()
            .getLanguages()) {
            String code = language.getLanguageCode();
            if (QuestLanguage.hasTranslations(mc.getResourceManager(), code)) {
                addLanguage(languages, row++, code, language.toString());
            }
        }

        background.addPanel(
            new PanelButton(
                new GuiTransform(GuiAlign.BOTTOM_CENTER, -60, -26, 120, 18, 0),
                -1,
                QuestTranslation.translate("gui.back")).setClickAction(button -> displayParent()));
    }

    private void addLanguage(CanvasScrolling languages, int row, String code, String label) {
        PanelButton button = new PanelButton(
            new GuiRectangle(
                0,
                row * ROW_HEIGHT,
                languages.getTransform()
                    .getWidth(),
                ROW_HEIGHT,
                0),
            -1,
            label);
        button.setActive(!BQ_Settings.questLanguage.equals(code));
        button.setClickAction(ignored -> {
            BQ_Settings.questLanguage = code;
            ConfigHandler.config.get(ConfigHandler.CATEGORY_GENERAL, ConfigHandler.QUEST_LANGUAGE, "")
                .set(code);
            ConfigHandler.config.save();
            displayParent();
        });
        languages.addPanel(button);
    }
}
